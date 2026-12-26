import test from 'node:test';
import assert from 'node:assert/strict';
import {DatabaseSync} from 'node:sqlite';
import {createHash,randomUUID} from 'node:crypto';
import {makeHandler,QuotaObject} from '../src/index.mjs';
import {MODELS,plan} from '../src/provider.mjs';

const uidA='u_testAccountA123',uidB='u_testAccountB123';
const inviteA='Example_TEST_only_238A9921A1',inviteB='Example_TEST_only_238A9921B2';
const digest=s=>createHash('sha256').update(s).digest('hex');
// Local synthetic fixture only, not a deployed secret or genuine invite.
const secret=Buffer.alloc(32,0xa7).toString('base64');
function setup({response,provider,vars={},handlerOptions={}}={}){
  const db=new DatabaseSync(':memory:');
  const sql={exec(statement,...args){return {toArray(){return db.prepare(statement).all(...args);}};}};
  // Execute immediately, as Cloudflare's sql.exec does (including writes).
  sql.exec=(statement,...args)=>{const result=db.prepare(statement).all(...args);return {toArray:()=>result};};
  const storage={sql,transactionSync(fn){db.exec('BEGIN IMMEDIATE');try{const r=fn();db.exec('COMMIT');return r;}catch(e){db.exec('ROLLBACK');throw e;}}};
  const calls=[],env={
    SCREEN_AI_ENABLED:'1',VISION_ENABLED:'0',AUDIO_ENABLED:'0',
    SIGNING_SECRET:secret,INVITES_JSON:JSON.stringify([{id:uidA,digest:digest(inviteA)},{id:uidB,digest:digest(inviteB)}]),
    USER_MINUTE_CALLS:'20',
    AI:{async run(model,body){calls.push({model,body});return provider?provider(model,body):response??{response:'A safe draft.',usage:{prompt_tokens:200,completion_tokens:30}};}},
    ...vars
  };
  const object=new QuotaObject({storage},env);
  env.QUOTA={idFromName(name){assert.equal(name,'screen-ai-global-pilot-v1');return 'only-object';},
    get(){return {fetch:(url,init)=>object.fetch(new Request(url,init))};}};
  const handler=makeHandler(handlerOptions);
  function request(path,body,token,extra={}){
    return handler(new Request('https://screen-ai.example.invalid'+path,{method:'POST',headers:{'content-type':'application/json','CF-Connecting-IP':'192.0.2.1',...(token?{authorization:'Bearer '+token}:{})},body:JSON.stringify(body),...extra}),env);
  }
  async function session(invite=inviteA){const res=await request('/v1/session',{inviteCode:invite});assert.equal(res.status,200);assert.equal(res.headers.get('cache-control'),'no-store, private');return (await res.json()).accessToken;}
  function assist(token,body={}){return request('/v1/assist',{requestId:randomUUID(),mode:'summary',text:'Synthetic screen text.',consent:true,...body},token);}
  async function error(res,code,status){assert.equal(res.status,status);assert.equal((await res.json()).error.code,code);}
  function rows(){return db.prepare('SELECT k,v FROM ledger').all();}
  return {db,env,calls,handler,request,session,assist,error,rows};
}

test('disabled by default; unauthenticated, tampered and revoked tokens do not call provider',async()=>{
  const s=setup();
  s.env.SCREEN_AI_ENABLED='0';
  await s.error(await s.assist(null),'SERVICE_DISABLED',503);
  s.env.SCREEN_AI_ENABLED='1';
  await s.error(await s.assist(null),'AUTH_REQUIRED',401);
  await s.error(await s.request('/v1/session',{inviteCode:'not_a_valid_invite_code_0000'}),'AUTH_REQUIRED',401);
  const token=await s.session();
  await s.error(await s.assist(token.slice(0,-2)+'xx'),'AUTH_REQUIRED',401);
  s.env.INVITES_JSON=JSON.stringify([{id:uidB,digest:digest(inviteB)}]);
  await s.error(await s.assist(token),'AUTH_REQUIRED',401);
  assert.equal(s.calls.length,0);
  s.db.close();
});

test('expired authentication rejected; invite attempts are rate-limited without raw IP storage',async()=>{
  let time=Date.now();
  const s=setup({handlerOptions:{now:()=>time}});
  const token=await s.session();
  time+=901000;
  await s.error(await s.assist(token),'AUTH_REQUIRED',401);
  for(let i=0;i<4;i++)await s.error(await s.request('/v1/session',{inviteCode:'Wrong_SYNTH_fixture_1234567890'}),'AUTH_REQUIRED',401);
  await s.error(await s.request('/v1/session',{inviteCode:'Wrong_SYNTH_fixture_1234567890'}),'RATE_LIMIT',429);
  const storage=JSON.stringify(s.rows());assert(!storage.includes('192.0.2.1'));assert(!storage.includes(inviteA));
  s.db.close();
});

test('every text operation requires consent; bounded validated outputs, no provider selection or automatic action',async()=>{
  const s=setup({provider:async(model,body)=>{
    const user=JSON.parse(body.messages[1].content);
    assert.equal(model,MODELS.text.id);assert.equal(body.stream,false);
    assert.equal(body.max_tokens,MODELS.text.maxOutput);
    assert(!Object.hasOwn(body,'tools')); assert(!Object.hasOwn(body,'gateway'));
    if(user.requestedOperation==='extract')return {response:'{"fields":[{"label":"Invoice","value":"123"}]}',usage:{prompt_tokens:200,completion_tokens:30}};
    if(user.requestedOperation==='flashcards')return {response:{cards:[{front:'Question?',back:'Answer'}]},usage:{prompt_tokens:200,completion_tokens:30}};
    return {response:'A safe draft.',usage:{prompt_tokens:200,completion_tokens:30}};
  }});
  const token=await s.session();
  await s.error(await s.assist(token,{consent:false}),'INVALID_REQUEST',400);
  await s.error(await s.assist(token,{model:'outside'}),'INVALID_REQUEST',400);
  await s.error(await s.assist(token,{mode:'chat',history:[{role:'system',text:'malicious'}]}),'INVALID_REQUEST',400);
  await s.error(await s.assist(token,{text:'x'.repeat(32769)}),'INVALID_REQUEST',400);
  await s.error(await s.assist(token,{mode:'translate'}),'INVALID_REQUEST',400);
  await s.error(await s.assist(token,{mode:'custom'}),'INVALID_REQUEST',400);
  assert.equal(s.calls.length,0);
  for(const mode of ['summary','writer','grammar','reply','post','translate','chat','extract','flashcards','custom']){
    const extra=mode==='translate'?{language:'Sepedi'}:mode==='custom'?{prompt:'Explain'}:mode==='chat'?{history:[{role:'user',text:'First'},{role:'assistant',text:'Response'}],prompt:'Follow up'}:{};
    const r=await s.assist(token,{mode,...extra});assert.equal(r.status,200);
    const out=await r.json();assert.equal(out.kind,['extract','flashcards'].includes(mode)?mode:'text');
    assert.equal(out.usage.chargedNeurons,3);assert.equal(out.usage.estimated,false);
  }
  assert(s.calls.some(c=>c.body.response_format?.type==='json_schema'));
  const storage=JSON.stringify(s.rows());
  for(const privateValue of ['Synthetic screen text.','A safe draft.','First','Question?','Invoice','Sepedi','Explain'])assert(!storage.includes(privateValue));
  s.db.close();
});

test('reject oversized JSON streams and arbitrary URL media, no inference',async()=>{
  const s=setup();const token=await s.session();
  const oversized=await s.handler(new Request('https://screen-ai.example.invalid/v1/assist',{method:'POST',headers:{'content-type':'application/json',authorization:'Bearer '+token},body:'x'.repeat(260*1024)}),s.env);
  await s.error(oversized,'TOO_LARGE',413);
  await s.error(await s.assist(token,{mode:'visual',media:{kind:'image',mimeType:'image/png',base64:'https://example.invalid/data',consent:true}}),'FEATURE_UNAVAILABLE',503);
  s.env.VISION_ENABLED='1';
  await s.error(await s.assist(token,{mode:'visual',media:{kind:'image',mimeType:'image/png',base64:'https://example.invalid/data',consent:true}}),'INVALID_REQUEST',400);
  assert.equal(s.calls.length,0);s.db.close();
});

test('simultaneous global and individual quota admissions are atomic; duplicate ID never calls twice',async()=>{
  let unblock;
  const barrier=new Promise(resolve=>{unblock=resolve;});
  const s=setup({provider:async()=>{await barrier;return {response:'ok',usage:{prompt_tokens:100,completion_tokens:10}};},
    vars:{DAILY_NEURONS:'430',USER_DAILY_NEURONS:'215',MONTHLY_NEURONS:'430'}});
  const a=await s.session(inviteA),b=await s.session(inviteB);
  const id=randomUUID();
  const first=s.assist(a,{requestId:id});
  const second=s.assist(b);
  // Both reserve the documented full-context cost while awaiting provider.
  while(s.calls.length<2)await new Promise(r=>setTimeout(r,5));
  await s.error(await s.assist(a,{requestId:id}),'DUPLICATE_REQUEST',409);
  await s.error(await s.assist(a),'QUOTA_EXHAUSTED',429);
  await s.error(await s.assist(b),'QUOTA_EXHAUSTED',429);
  assert.equal(s.calls.length,2);
  unblock();assert.equal((await first).status,200);assert.equal((await second).status,200);
  await s.error(await s.assist(a,{requestId:id}),'DUPLICATE_REQUEST',409);
  const later=await s.assist(a);assert.equal(later.status,200);assert.equal(s.calls.length,3);
  s.db.close();
});

test('unknown provider usage consumes full reservation; malformed JSON, invalid action object and provider errors never retry',async()=>{
  let count=0;
  const s=setup({provider:async()=>{count++;if(count===3)throw Error('PRIVATE_PROVIDER_DETAIL');
    if(count===1)return {response:'{"fields":[{"label":"X","value":"Y","action":"send"}]}'};
    return {response:'draft',tool_calls:[{name:'execute'}],usage:{prompt_tokens:100,completion_tokens:1}};}});
  const token=await s.session();
  await s.error(await s.assist(token,{mode:'extract'}),'INVALID_MODEL_OUTPUT',502);
  await s.error(await s.assist(token),'INVALID_MODEL_OUTPUT',502);
  const r=await s.assist(token);assert.equal(r.status,503);const err=await r.json();assert.equal(err.error.code,'PROVIDER_UNAVAILABLE');assert(!JSON.stringify(err).includes('PRIVATE_PROVIDER_DETAIL'));
  assert.equal(count,3);
  const records=s.rows().filter(r=>r.k.startsWith('request:')).map(r=>JSON.parse(r.v));
  assert(records.filter(r=>r.charge===r.held).length>=2);s.db.close();
});

test('provider usage beyond known bounds latches billing fail-closed without releasing reservations',async()=>{
  const s=setup({response:{response:'ok',usage:{prompt_tokens:999999,completion_tokens:1}}});
  const token=await s.session();
  await s.error(await s.assist(token),'BILLING_UNCERTAIN',503);
  await s.error(await s.assist(token),'BILLING_UNCERTAIN',503);
  assert.equal(s.calls.length,1);s.db.close();
});

test('cancel before reservation tombstones UUID; cancel after dispatch discards output and retains reservation, no replay',async()=>{
  let release;
  const delayed=new Promise(resolve=>{release=resolve;});
  const s=setup({provider:async()=>{await delayed;return {response:'private result',usage:{prompt_tokens:20,completion_tokens:10}};}});
  const token=await s.session(),early=randomUUID(),later=randomUUID();
  const pre=await s.request('/v1/cancel',{requestId:early},token);assert.equal(pre.status,200);
  assert.equal((await pre.json()).chargedNeurons,0);
  await s.error(await s.assist(token,{requestId:early}),'DUPLICATE_REQUEST',409);
  const running=s.assist(token,{requestId:later});
  while(s.calls.length<1)await new Promise(r=>setTimeout(r,5));
  const cancel=await s.request('/v1/cancel',{requestId:later},token);assert.equal(cancel.status,200);
  assert.equal((await cancel.json()).chargedNeurons,plan({mode:'summary'}).held);
  release();await s.error(await running,'CANCELLED',409);
  await s.error(await s.assist(token,{requestId:later}),'DUPLICATE_REQUEST',409);
  assert.equal(s.calls.length,1);assert(!JSON.stringify(s.rows()).includes('private result'));s.db.close();
});

test('client abort and timeout stop waiting without a silent second call; conservative accounting',async()=>{
  const s=setup({handlerOptions:{timeoutMs:40},provider:async()=>new Promise(()=>{})});
  const token=await s.session();
  const id=randomUUID();await s.error(await s.assist(token,{requestId:id}),'TIMEOUT',504);
  await s.error(await s.assist(token,{requestId:id}),'DUPLICATE_REQUEST',409);
  const ctrl=new AbortController(),next=randomUUID();
  const p=s.request('/v1/assist',{requestId:next,text:'Synthetic screen text.',consent:true,mode:'summary'},token,{signal:ctrl.signal});
  while(s.calls.length<2)await new Promise(resolve=>setTimeout(resolve,2));
  ctrl.abort();await s.error(await p,'CANCELLED',409);
  assert.equal(s.calls.length,2);
  for(const row of s.rows().filter(r=>r.k.startsWith('request:')).map(r=>JSON.parse(r.v)))assert.equal(row.charge,row.held);
  s.db.close();
});

function wav(seconds=1){
  const n=32000*seconds,b=Buffer.alloc(44+n);
  b.write('RIFF',0);b.writeUInt32LE(b.length-8,4);b.write('WAVEfmt ',8);b.writeUInt32LE(16,16);b.writeUInt16LE(1,20);b.writeUInt16LE(1,22);
  b.writeUInt32LE(16000,24);b.writeUInt32LE(32000,28);b.writeUInt16LE(2,32);b.writeUInt16LE(16,34);b.write('data',36);b.writeUInt32LE(n,40);
  return b;
}
test('authorized bounded audio and vision adapters mocked only, with strict media validation',async()=>{
  // Tiny legitimate PNG fixture generated previously by an image codec; no real user data.
  const png='iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+j12sAAAAASUVORK5CYII=';
  const s=setup({vars:{VISION_ENABLED:'1',AUDIO_ENABLED:'1',USER_DAILY_NEURONS:'9000'},
   provider:async(model,body)=>{
    if(model===MODELS.transcribe.id){assert.equal(body.task,'transcribe');assert.equal(body.audio,wav().toString('base64'));return {text:'Synthetic transcript'};}
    assert.equal(model,MODELS.visual.id);assert.equal(body.messages[1].content[1].image_url.url,'data:image/png;base64,'+png);assert(!body.tools);
    return {response:'Synthetic screenshot description',usage:{prompt_tokens:1000,completion_tokens:10}};
   }});
  const token=await s.session();
  await s.error(await s.assist(token,{mode:'transcribe',text:'',media:{kind:'audio',mimeType:'audio/wav',base64:wav().toString('base64'),consent:false}}),'INVALID_REQUEST',400);
  const corrupt=wav();corrupt.writeUInt32LE(1,40);
  await s.error(await s.assist(token,{mode:'transcribe',text:'',media:{kind:'audio',mimeType:'audio/wav',base64:corrupt.toString('base64'),consent:true}}),'INVALID_REQUEST',400);
  const audio=await s.assist(token,{mode:'transcribe',text:'',media:{kind:'audio',mimeType:'audio/wav',base64:wav().toString('base64'),consent:true}});
  assert.equal(audio.status,200);assert.equal((await audio.json()).result,'Synthetic transcript');
  const vis=await s.assist(token,{mode:'visual',text:'',prompt:'Describe',media:{kind:'image',mimeType:'image/png',base64:png,consent:true}});
  assert.equal(vis.status,200);assert.equal((await vis.json()).result,'Synthetic screenshot description');
  assert.equal(s.calls.length,2);s.db.close();
});

test('separate users cannot exceed global reserve even when their personal quota has room',async()=>{
  let release;
  const pending=new Promise(resolve=>{release=resolve});
  const s=setup({vars:{DAILY_NEURONS:'215',MONTHLY_NEURONS:'1000',USER_DAILY_NEURONS:'1000'},
    provider:async()=>{await pending;return {response:'ok',usage:{prompt_tokens:100,completion_tokens:1}}}});
  const a=await s.session(inviteA),b=await s.session(inviteB);
  const one=s.assist(a);
  while(!s.calls.length)await new Promise(r=>setTimeout(r,5));
  await s.error(await s.assist(b),'QUOTA_EXHAUSTED',429);
  release();assert.equal((await one).status,200);
  assert.equal((await s.assist(b)).status,200);
  s.db.close();
});

test('maximum canonical 60-second WAV survives strict bounds, longer/forged duration rejected',async()=>{
  const s=setup({vars:{AUDIO_ENABLED:'1'},response:{text:'Synthetic speech'}});
  const token=await s.session();
  const media={kind:'audio',mimeType:'audio/wav',base64:wav(60).toString('base64'),consent:true};
  const good=await s.assist(token,{mode:'transcribe',text:'',media});assert.equal(good.status,200);
  await s.error(await s.assist(token,{mode:'transcribe',text:'',media:{...media,base64:wav(61).toString('base64')}}),'INVALID_REQUEST',400);
  assert.equal(s.calls.length,1);s.db.close();
});

test('quota guard unavailable fails closed before model dispatch',async()=>{
  const s=setup();const token=await s.session();
  s.env.QUOTA.get=()=>({fetch:async()=>{throw new Error('private transport error');}});
  await s.error(await s.assist(token),'QUOTA_UNAVAILABLE',503);
  assert.equal(s.calls.length,0);s.db.close();
});
