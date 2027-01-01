import {decode64,Fault,plain} from './protocol.mjs';
const enc=new TextEncoder(),dec=new TextDecoder('utf-8',{fatal:true});
const unauthed=()=>new Fault(401,'AUTH_REQUIRED','A valid pilot session is required.');
const unavailable=()=>new Fault(503,'SERVICE_DISABLED','Screen AI is not configured.');
const b64url=bytes=>btoa(String.fromCharCode(...bytes)).replaceAll('+','-').replaceAll('/','_').replace(/=+$/,'');
function unb64url(s,limit=2048){
  if(typeof s!=='string'||s.length>limit||!s||!/^[A-Za-z0-9_-]+$/.test(s)||s.length%4===1)throw unauthed();
  const padded=s.replaceAll('-','+').replaceAll('_','/')+'='.repeat((4-s.length%4)%4);
  let raw;try {raw=Uint8Array.from(atob(padded),x=>x.charCodeAt(0));}catch{throw unauthed();}
  if(b64url(raw)!==s)throw unauthed();return raw;
}
const header=b64url(enc.encode(JSON.stringify({alg:'HS256',typ:'JWT'})));
export const PUBLIC_UID='u_public_edgeswitch_free';
const uidRegex=/^u_[A-Za-z0-9_-]{12,64}$/;
export async function loadAuth(env) {
  let signing,roster;
  try {
    const key=decode64(env.SIGNING_SECRET,64);if(key.byteLength<32)throw unavailable();
    signing=await crypto.subtle.importKey('raw',key,{name:'HMAC',hash:'SHA-256'},false,['sign','verify']);
    const data=JSON.parse(env.INVITES_JSON);
    if(!Array.isArray(data)||!data.length||data.length>500)throw unavailable();
    roster=new Map();const uids=new Set();
    for(const row of data){
      if(!plain(row)||Object.keys(row).sort().join(',')!=='digest,id'||!uidRegex.test(row.id)||row.id===PUBLIC_UID||!/^([a-f0-9]{64})$/.test(row.digest)||roster.has(row.digest)||uids.has(row.id))throw unavailable();
      roster.set(row.digest,row.id);uids.add(row.id);
    }
    return {signing,roster,uids,publicEnabled:env.PUBLIC_AI_ENABLED==='1'};
  }catch{throw unavailable();}
}
const hmac=async(key,s)=>new Uint8Array(await crypto.subtle.sign('HMAC',key,enc.encode(s)));
export async function rateIdentity(auth,ip){
  return b64url(await hmac(auth.signing,'screen-ai-rate\0'+(ip||'unknown').slice(0,128)));
}
export async function issue(auth,inviteCode,now=Date.now()){
  const digest=[...new Uint8Array(await crypto.subtle.digest('SHA-256',enc.encode(inviteCode)))].map(v=>v.toString(16).padStart(2,'0')).join('');
  let uid;
  // High entropy invite hashes, constant-time equal per candidate.
  for(const [candidate,id] of auth.roster){
    let difference=0;for(let i=0;i<64;i++)difference|=candidate.charCodeAt(i)^digest.charCodeAt(i);
    if(difference===0)uid=id;
  }
  if(!uid)throw unauthed();
  return mint(auth,uid,'screen-ai-pilot',now);
}
export async function issuePublic(auth,now=Date.now()){
  if(!auth.publicEnabled)throw unavailable();
  return mint(auth,PUBLIC_UID,'screen-ai-public',now);
}
async function mint(auth,uid,aud,now){
  const iat=Math.floor(now/1000),exp=iat+900;
  const payload=b64url(enc.encode(JSON.stringify({iss:'edgeswitch-screen-ai',aud,sub:uid,iat,exp,jti:crypto.randomUUID()})));
  const message=header+'.'+payload;
  return {accessToken:message+'.'+b64url(await hmac(auth.signing,message)),expiresIn:900};
}
export async function authenticate(auth,authorization,now=Date.now()){
  try {
    if(typeof authorization!=='string'||!authorization.startsWith('Bearer ')||authorization.length>4096)throw unauthed();
    const parts=authorization.slice(7).split('.');
    if(parts.length!==3||parts[0]!==header)throw unauthed();
    const verified=await crypto.subtle.verify('HMAC',auth.signing,unb64url(parts[2],128),enc.encode(parts[0]+'.'+parts[1]));
    if(!verified)throw unauthed();
    const p=JSON.parse(dec.decode(unb64url(parts[1])));
    const seconds=Math.floor(now/1000);
    if(!plain(p)||Object.keys(p).sort().join(',')!=='aud,exp,iat,iss,jti,sub'||
       p.iss!=='edgeswitch-screen-ai'||
       !(p.aud==='screen-ai-pilot'&&auth.uids.has(p.sub)||p.aud==='screen-ai-public'&&auth.publicEnabled&&p.sub===PUBLIC_UID)||
       !Number.isInteger(p.iat)||!Number.isInteger(p.exp)||p.iat>seconds+5||
       p.exp!==p.iat+900||p.exp<=seconds||typeof p.jti!=='string'||!/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/.test(p.jti))throw unauthed();
    return {uid:p.sub,public:p.aud==='screen-ai-public',jti:p.jti};
  }catch{throw unauthed();}
}


// Public viewers share ONE server-enforced quota identity: generating more
// sessions cannot increase the allowance. Scope request IDs to each signed
// session so unrelated public sessions cannot cancel or duplicate each other's work.
export async function scopedRequestId(auth,session,id){
  if(!session.public)return id;
  const v=(await hmac(auth.signing,'screen-ai-public-request\0'+session.jti+'\0'+id.toLowerCase())).slice(0,16);
  v[6]=(v[6]&15)|64;v[8]=(v[8]&63)|128;
  const h=[...v].map(x=>x.toString(16).padStart(2,'0')).join('');
  return h.slice(0,8)+'-'+h.slice(8,12)+'-'+h.slice(12,16)+'-'+h.slice(16,20)+'-'+h.slice(20);
}
