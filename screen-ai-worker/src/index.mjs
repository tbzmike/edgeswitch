import {Fault,readJson,assist,parseCancel,parseInvite,MAX_BODY} from './protocol.mjs';
import {loadAuth,authenticate,issue,rateIdentity} from './auth.mjs';
import {Ledger,SqlStore,limits} from './quota.mjs';
import {plan,callProvider,checkedOutput} from './provider.mjs';

const headers={'content-type':'application/json; charset=utf-8','cache-control':'no-store, private','pragma':'no-cache','x-content-type-options':'nosniff','referrer-policy':'no-referrer'};
const json=(data,status=200)=>new Response(JSON.stringify(data),{status,headers});
const disabled=()=>new Fault(503,'SERVICE_DISABLED','Screen AI is not configured.');
const cancelled=()=>new Fault(409,'CANCELLED','The request was cancelled. Inference already started may still count against the quota.');
const quotaDown=()=>new Fault(503,'QUOTA_UNAVAILABLE','The usage guard is unavailable. No new inference can start.');
const providerDown=()=>new Fault(503,'PROVIDER_UNAVAILABLE','The AI service could not complete this request. No automatic retry was made.');
const texts={
  RATE_LIMIT:'Too many requests. Wait before explicitly trying again.',
  QUOTA_EXHAUSTED:'The shared or personal AI allowance is exhausted.',
  QUOTA_RESET_SOON:'The daily AI allowance is about to reset.',
  DUPLICATE_REQUEST:'This request ID was already used. A new request will not be sent automatically.',
  CANCELLED:'The request was cancelled. Inference already started may still count against the quota.',
  ALREADY_FINISHED:'The request was already finished.',
  BILLING_UNCERTAIN:'The usage guard detected an uncertain provider charge. AI requests have paused.',
  QUOTA_UNAVAILABLE:'The usage guard is unavailable. No new inference can start.',
};
async function quota(env,command){
  let timer;
  try{
    const stub=env.QUOTA.get(env.QUOTA.idFromName('screen-ai-global-pilot-v1'));
    const controller=new AbortController();
    const deadline=new Promise((_,reject)=>{timer=setTimeout(()=>{controller.abort();reject(quotaDown());},5000);});
    const pending=stub.fetch('https://quota.internal/command',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify(command),signal:controller.signal});
    const response=await Promise.race([deadline,pending]);
    if(!response.ok)throw quotaDown();
    const result=await response.json();
    if(result?.ok===true)return result;
    if(result?.ok===false&&Object.hasOwn(texts,result.code)&&[409,429,503].includes(result.status))
      throw new Fault(result.status,result.code,texts[result.code]);
    throw quotaDown();
  }catch(e){if(e instanceof Fault)throw e;throw quotaDown();}
  finally{clearTimeout(timer);}
}
async function boundedProvider(binding,input,spec,signal,timeoutMs){
  if(signal?.aborted)throw cancelled();
  let timer,onAbort;
  const stopped=new Promise((_,reject)=>{
    timer=setTimeout(()=>reject(new Fault(504,'TIMEOUT','AI response timed out. There is no automatic retry; the inference may already count against the quota.')),timeoutMs);
    onAbort=()=>reject(cancelled());
    signal?.addEventListener('abort',onAbort,{once:true});
    if(signal?.aborted)onAbort();
  });
  try{
    // AI.run's documented binding does not promise an AbortSignal option.
    // Detach this request on timeout/cancel and never schedule another call.
    // Keep the entire reservation when the provider outcome is unknown.
    return await Promise.race([stopped,callProvider(binding,input,spec,signal)]);
  }finally{clearTimeout(timer);signal?.removeEventListener('abort',onAbort);}
}
async function execute(request,env,uid,input,timeoutMs){
  const id=input.requestId,{spec,held}=plan(input);
  if(request.signal?.aborted)throw cancelled();
  await quota(env,{action:'reserve',uid,id,held});
  if(request.signal?.aborted){
    await quota(env,{action:'abandon',uid,id});throw cancelled();
  }
  await quota(env,{action:'dispatch',uid,id});
  // Between dispatch and actual call this final cancellation check is best effort.
  // A cancellation arriving from another Worker can race with a started AI.run.
  if(request.signal?.aborted){await quota(env,{action:'abandon',uid,id});throw cancelled();}
  let provider;
  try{provider=await boundedProvider(env.AI,input,spec,request.signal,timeoutMs);}
  catch(e){
    // Do not release an already-dispatched reservation on provider errors.
    if(e instanceof Fault&&e.code==='CANCELLED'){
      await quota(env,{action:'abandon',uid,id});throw cancelled();
    }
    await quota(env,{action:'settle',uid,id,outcome:'failed',charge:null});
    if(e instanceof Fault&&e.code==='TIMEOUT')throw e;
    throw providerDown();
  }
  if(request.signal?.aborted){await quota(env,{action:'abandon',uid,id});throw cancelled();}
  // Quota must see the provider usage *before* any result is delivered.
  // Invalid output still consumes billed tokens.
  let output;
  try{output=checkedOutput(input,provider);}
  catch(e){
    await quota(env,{action:'settle',uid,id,outcome:'failed',charge:provider.charge});
    if(e instanceof Fault)throw e;
    throw providerDown();
  }
  const charged=await quota(env,{action:'settle',uid,id,outcome:'success',charge:provider.charge});
  if(request.signal?.aborted)throw cancelled();
  return {requestId:id,...output,usage:{chargedNeurons:charged.chargedNeurons,estimated:charged.estimated}};
}
export function makeHandler({timeoutMs=55000,now=()=>Date.now()}={}){
  return async function handle(request,env){
    let requestId;
    try {
      const url=new URL(request.url);
      if(url.search||url.hash||!['/v1/session','/v1/assist','/v1/cancel'].includes(url.pathname))throw new Fault(404,'NOT_FOUND','Unknown Screen AI endpoint.');
      if(request.method!=='POST')throw new Fault(405,'METHOD_NOT_ALLOWED','Use POST.');
      if(env.SCREEN_AI_ENABLED!=='1'||typeof env.AI?.run!=='function'||!env.QUOTA)throw disabled();
      limits(env);
      const auth=await loadAuth(env);
      if(url.pathname==='/v1/session'){
        // No raw IP is saved; hash only for the short rate-limit window.
        const ip=request.headers.get('CF-Connecting-IP')||'unknown';
        await quota(env,{action:'login',rateKey:await rateIdentity(auth,ip)});
        const code=parseInvite(await readJson(request,2048));
        return json(await issue(auth,code,now()));
      }
      const uid=await authenticate(auth,request.headers.get('authorization'),now());
      if(url.pathname==='/v1/cancel'){
        requestId=parseCancel(await readJson(request,1024));
        const response=await quota(env,{action:'cancel',uid,id:requestId});
        return json({requestId,state:response.state,chargedNeurons:response.chargedNeurons});
      }
      // Authenticate, then bound the expensive body parsing even on malformed
      // requests. Provider-call limits are independently enforced on reserve.
      await quota(env,{action:'admit',uid});
      const bodyLimit=env.AUDIO_ENABLED==='1'?MAX_BODY:env.VISION_ENABLED==='1'?1200*1024:256*1024;
      const input=assist(await readJson(request,bodyLimit),{vision:env.VISION_ENABLED==='1',audio:env.AUDIO_ENABLED==='1'});
      requestId=input.requestId;
      return json(await execute(request,env,uid,input,timeoutMs));
    }catch(e){
      // Never expose upstream exception text, selected content, tokens or invite codes.
      const fault=e instanceof Fault?e:disabled();
      return json({...(requestId?{requestId}:{}),error:{code:fault.code,message:fault.message}},fault.status);
    }
  };
}
export default {fetch:makeHandler()};

/** Only the Worker binding can reach this private object. All users and the
 * shared allowance use one object, one transaction, no eventual-consistency race. */
export class QuotaObject {
  constructor(state,env){
    this.state=state;this.env=env;this.store=new SqlStore(state.storage.sql);
    this.store.init();
  }
  async fetch(request){
    try {
      if(request.method!=='POST'||new URL(request.url).pathname!=='/command')return json({ok:false},404);
      const command=await readJson(request,2048);
      const allowed=['login','admit','reserve','dispatch','settle','cancel','abandon'];
      if(!allowed.includes(command.action))return json({ok:false},400);
      if(command.action==='login'){
        if(typeof command.rateKey!=='string'||!/^[A-Za-z0-9_-]{43}$/.test(command.rateKey))return json({ok:false},400);
      }else{
        if(typeof command.uid!=='string'||!/^u_[A-Za-z0-9_-]{12,64}$/.test(command.uid)||
           (command.action!=='admit'&&(typeof command.id!=='string'||!/^[0-9a-f-]{36}$/.test(command.id))))return json({ok:false},400);
        if(command.action==='settle'&&!['success','failed','uncertain'].includes(command.outcome))return json({ok:false},400);
      }
      const cap=limits(this.env);
      const reply=this.state.storage.transactionSync(()=>new Ledger(this.store,cap,Date.now()).handle(command));
      return json(reply);
    }catch{return json({ok:false,code:'QUOTA_UNAVAILABLE',status:503},503);}
  }
}
