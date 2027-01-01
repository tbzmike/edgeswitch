import {Fault,readJson,assist,parseCancel,parseInvite,MAX_BODY} from './protocol.mjs';
import {loadAuth,authenticate,issue,issuePublic,rateIdentity,scopedRequestId} from './auth.mjs';
import {limits, quotaRpc} from './quota.mjs';
import {plan,callProvider,checkedOutput} from './provider.mjs';

const headers={'content-type':'application/json; charset=utf-8','cache-control':'no-store, private','pragma':'no-cache','x-content-type-options':'nosniff','referrer-policy':'no-referrer'};
const json=(data,status=200)=>new Response(JSON.stringify(data),{status,headers});
const disabled=()=>new Fault(503,'SERVICE_DISABLED','Screen AI is not configured.');
const publicKeyPattern=/^sb_publishable_[A-Za-z0-9_-]{16,128}$/;
const gatewayGate=(request,env)=>{
  // Supabase verify_jwt remains enabled. This compare is supplementary: a
  // publishable key identifies the app, not an authorized pilot user.
  const expected=env.SCREEN_AI_PUBLIC_KEY;
  if(typeof expected!=='string'||!publicKeyPattern.test(expected))throw disabled();
  const supplied=request.headers.get('apikey');
  if(supplied!==expected)throw new Fault(401,'AUTH_REQUIRED','A valid pilot session is required.');
};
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
    const rpc=env.QUOTA;
    const controller=new AbortController();
    const deadline=new Promise((_,reject)=>{timer=setTimeout(()=>{controller.abort();reject(quotaDown());},5000);});
    const pending=rpc(command,controller.signal);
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
    // Provider cancellation is best effort; an already-started call may be billed.
    // Detach this request on timeout/cancel and never schedule another call.
    // Keep the entire reservation when the provider outcome is unknown.
    return await Promise.race([stopped,callProvider(binding,input,spec,signal)]);
  }finally{clearTimeout(timer);signal?.removeEventListener('abort',onAbort);}
}
async function execute(request,env,uid,input,timeoutMs,id=input.requestId){
  const {spec,held}=plan(input);
  if(request.signal?.aborted)throw cancelled();
  await quota(env,{action:'reserve',uid,id,held});
  if(request.signal?.aborted){
    await quota(env,{action:'abandon',uid,id});throw cancelled();
  }
  // If SQL denies or admission is ambiguous, never invoke Groq.
  try{
    const started=performance.now();
    const admission=await quota(env,{action:'dispatch',uid,id});
    if(!Number.isSafeInteger(admission.dispatchBeforeMs)||Date.now()>admission.dispatchBeforeMs||performance.now()-started>5000)
      throw new Fault(503,'QUOTA_UNAVAILABLE','The usage guard admission expired. No inference started.');
  }catch(e){
    try{await quota(env,{action:'abandon',uid,id});}catch{/* Keep the reservation, fail closed. */}
    throw e;
  }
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
  return {requestId:input.requestId,...output,usage:{chargedNeurons:0,estimated:true}};
}
export function makeHandler({timeoutMs=55000,now=()=>Date.now()}={}){
  return async function handle(request,env){
    let requestId;
    try {
      const url=new URL(request.url);
      const path=url.pathname.replace(/^\/functions\/v1\/screen-ai(?=\/)/,'').replace(/^\/screen-ai(?=\/)/,'');
      if(url.search||url.hash||!['/v1/session','/v1/public-session','/v1/assist','/v1/cancel'].includes(path))throw new Fault(404,'NOT_FOUND','Unknown Screen AI endpoint.');
      if(request.method!=='POST')throw new Fault(405,'METHOD_NOT_ALLOWED','Use POST.');
      if(env.SCREEN_AI_ENABLED!=='1'||env.GROQ_ZDR_CONFIRMED!=='1'||env.FREE_PLANS_CONFIRMED!=='1'||typeof env.AI?.run!=='function'||!env.QUOTA)throw disabled();
      limits(env);
      gatewayGate(request,env);
      const auth=await loadAuth(env);
      if(path==='/v1/session'){
        // No raw IP is saved; hash only for the short rate-limit window.
        const ip='shared-login-gate'; // Do not trust caller-supplied forwarding headers.
        await quota(env,{action:'login',rateKey:await rateIdentity(auth,ip)});
        const code=parseInvite(await readJson(request,2048));
        return json(await issue(auth,code,now()));
      }
      if(path==='/v1/public-session'){
        if(!auth.publicEnabled)throw disabled();
        // No account, device identifier or raw IP is collected. Shared gate and
        // fixed quota subject prevent minting sessions from multiplying allowance.
        await quota(env,{action:'login',rateKey:await rateIdentity(auth,'public-login-gate')});
        const body=await readJson(request,1024);
        if(!body||typeof body!=='object'||Array.isArray(body)||Object.keys(body).length!==1||body.consent!==true)
          throw new Fault(400,'INVALID_REQUEST','Confirm a cloud request first.');
        return json(await issuePublic(auth,now()));
      }
      // The public gateway credential is not the user token. Never accept the
      // Authorization header as a substitute, even if it contains a pilot token.
      const session=request.headers.get('X-EdgeSwitch-Session');
      const identity=await authenticate(auth,session===null?null:'Bearer '+session,now());
      const uid=identity.uid;
      if(path==='/v1/cancel'){
        requestId=parseCancel(await readJson(request,1024));
        const response=await quota(env,{action:'cancel',uid,id:await scopedRequestId(auth,identity,requestId)});
        return json({requestId,state:response.state,chargedNeurons:0});
      }
      // Authenticate, then bound the expensive body parsing even on malformed
      // requests. Provider-call limits are independently enforced on reserve.
      await quota(env,{action:'admit',uid});
      const bodyLimit=65536;
      const input=assist(await readJson(request,bodyLimit),{vision:false,audio:false});
      requestId=input.requestId;
      return json(await execute(request,env,uid,input,timeoutMs,await scopedRequestId(auth,identity,requestId)));
    }catch(e){
      // Never expose upstream exception text, selected content, tokens or invite codes.
      const fault=e instanceof Fault?e:disabled();
      return json({...(requestId?{requestId}:{}),error:{code:fault.code,message:fault.message}},fault.status);
    }
  };
}
export default {fetch:makeHandler()};
