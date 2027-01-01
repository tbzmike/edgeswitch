export const MAX_BODY = 3 * 1024 * 1024;
export const TEXT_LIMIT = 32768;
export const MAX_OUTPUT = 12288;
const enc = new TextEncoder();
export const bytes = value => enc.encode(value).length;
export const plain = v => !!v && typeof v === 'object' && !Array.isArray(v) && Object.getPrototypeOf(v) === Object.prototype;
export class Fault extends Error {
  constructor(status, code, message) {
    super(message); this.status=status; this.code=code;
  }
}
const invalid = () => new Fault(400,'INVALID_REQUEST','Check the requested action and selected content.');
const modes = new Set(['summary','writer','grammar','reply','post','translate','chat','extract','flashcards','custom','visual','transcribe']);
const keys = (v,allowed) => plain(v) && Object.keys(v).every(k=>allowed.includes(k));
export function uuid(value) {
  if (typeof value !== 'string' || !/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(value)) throw invalid();
  return value.toLowerCase();
}
export function string(v, max, optional=false) {
  if (v === undefined && optional) return '';
  if (typeof v !== 'string' || bytes(v)>max || /[\u0000\u0001-\u0008\u000b\u000c\u000e-\u001f\u007f]/u.test(v)) throw invalid();
  return v;
}
export async function readJson(request,limit=MAX_BODY) {
  if (!/^application\/json(?:\s*;[^\r\n]*)?$/i.test(request.headers.get('content-type')||'')) throw new Fault(415,'UNSUPPORTED_TYPE','Use application/json.');
  const len=request.headers.get('content-length');
  if (len!==null && (!/^\d+$/.test(len)||Number(len)>limit)) throw new Fault(413,'TOO_LARGE','Selected content is too large.');
  if (!request.body) throw invalid();
  const reader=request.body.getReader();
  let chunks=[], total=0;
  try {
    while (true) {
      const {value,done}=await reader.read(); if(done)break;
      total+=value.byteLength;
      if(total>limit) { await reader.cancel(); throw new Fault(413,'TOO_LARGE','Selected content is too large.'); }
      chunks.push(value);
    }
    const raw=new Uint8Array(total);
    let off=0;for(const chunk of chunks){raw.set(chunk,off);off+=chunk.byteLength;}
    let output;
    try {output=JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(raw));}
    catch {throw invalid();}
    if(!plain(output))throw invalid();
    return output;
  } finally {reader.releaseLock();}
}
export function decode64(value,limit){
  if(typeof value!=='string'||value.length>Math.ceil(limit/3)*4||value.length%4!==0||
      !/^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==|[A-Za-z0-9+/]{3}=)?$/.test(value))throw invalid();
  let raw;
  try {raw=atob(value);} catch {throw invalid();}
  if(raw.length>limit||btoa(raw)!==value)throw invalid();
  const data=Uint8Array.from(raw,x=>x.charCodeAt(0));
  return data;
}
const ascii=(a,i,n)=>String.fromCharCode(...a.subarray(i,i+n));
function dimensions(a,mime) {
  if (mime==='image/png'){
    if(a.length<33||[137,80,78,71,13,10,26,10].some((v,i)=>a[i]!==v) || ascii(a,12,4)!=='IHDR')throw invalid();
    const d=new DataView(a.buffer,a.byteOffset,a.byteLength);
    if(d.getUint32(8)!==13)throw invalid();
    return [d.getUint32(16),d.getUint32(20)];
  }
  if(a.length<12||a[0]!==255||a[1]!==216||a[a.length-2]!==255||a[a.length-1]!==217)throw invalid();
  const d=new DataView(a.buffer,a.byteOffset,a.byteLength);
  let i=2;
  while(i+4<a.length){
    if(a[i++]!==255)throw invalid();
    while(i<a.length&&a[i]===255)i++;
    const marker=a[i++];
    if(marker===0xd9||marker===0xda||i+2>a.length)break;
    const n=d.getUint16(i);
    if(n<2||i+n>a.length)throw invalid();
    if(marker===0xc0||marker===0xc1||marker===0xc2){
      if(n<8)throw invalid();return [d.getUint16(i+5),d.getUint16(i+3)];
    }
    i+=n;
  }
  throw invalid();
}
function wavSeconds(a){
  // A canonical PCM16 mono, 16 kHz WAV; declared and actual lengths must agree,
  // so a tiny compressed payload cannot falsely claim a low billing duration.
  if(a.length<46||ascii(a,0,4)!=='RIFF'||ascii(a,8,4)!=='WAVE'||ascii(a,12,4)!=='fmt '||ascii(a,36,4)!=='data')throw invalid();
  const d=new DataView(a.buffer,a.byteOffset,a.byteLength);
  if(d.getUint32(4,true)!==a.length-8||d.getUint32(16,true)!==16||d.getUint16(20,true)!==1||
     d.getUint16(22,true)!==1||d.getUint32(24,true)!==16000||d.getUint32(28,true)!==32000||
     d.getUint16(32,true)!==2||d.getUint16(34,true)!==16||d.getUint32(40,true)!==a.length-44||
     (a.length-44)%2!==0)throw invalid();
  const seconds=(a.length-44)/32000;if(seconds<=0||seconds>60)throw invalid();
  return seconds;
}
export function assist(body,features) {
  if(!keys(body,['requestId','mode','text','prompt','language','history','media','consent'])||body.consent!==true||!modes.has(body.mode))throw invalid();
  const requestId=uuid(body.requestId);
  const text=string(body.text,TEXT_LIMIT), prompt=string(body.prompt,2048,true), language=string(body.language,64,true);
  if(language&&!/^[A-Za-z0-9 _-]{2,64}$/.test(language))throw invalid();
  if(body.mode==='translate'&&!language)throw invalid();
  if(body.mode==='custom'&&!prompt.trim())throw invalid();
  if(body.mode!=='visual'&&body.mode!=='transcribe'&&!text.trim()&&!prompt.trim())throw invalid();
  const history=body.history===undefined?[]:body.history;
  if(!Array.isArray(history)||history.length>6||(history.length&&body.mode!=='chat'))throw invalid();
  const cleanHistory=history.map(v=>{
    if(!keys(v,['role','text'])||!['user','assistant'].includes(v.role))throw invalid();
    return {role:v.role,text:string(v.text,4096)};
  });
  if(bytes(text)+bytes(prompt)+bytes(language)+cleanHistory.reduce((n,m)=>n+bytes(m.text),0)>TEXT_LIMIT)throw invalid();
  let media;
  if(body.media!==undefined){
    const m=body.media;
    if(!keys(m,['kind','mimeType','base64','consent'])||m.consent!==true)throw invalid();
    if(body.mode==='visual'&&m.kind==='image'&&['image/png','image/jpeg'].includes(m.mimeType)){
      if(!features.vision)throw new Fault(503,'FEATURE_UNAVAILABLE','Visual assistance is not enabled.');
      const a=decode64(m.base64,768*1024),[w,h]=dimensions(a,m.mimeType);
      if(w<1||h<1||w>1536||h>1536||w*h>2000000)throw invalid();
      media={kind:'image',mimeType:m.mimeType,base64:m.base64,width:w,height:h};
    }else if(body.mode==='transcribe'&&m.kind==='audio'&&m.mimeType==='audio/wav'){
      if(!features.audio)throw new Fault(503,'FEATURE_UNAVAILABLE','Audio transcription is not enabled.');
      if(text||prompt||history.length||(language&&!/^[a-z]{2,3}$/.test(language)))throw invalid();
      const a=decode64(m.base64,1920044);
      media={kind:'audio',mimeType:m.mimeType,base64:m.base64,seconds:wavSeconds(a)};
    }else throw invalid();
  }
  if(['visual','transcribe'].includes(body.mode)&&!media)throw invalid();
  return {requestId,mode:body.mode,text,prompt,language,history:cleanHistory,media};
}
export function parseCancel(body){if(!keys(body,['requestId']))throw invalid();return uuid(body.requestId);}
export function parseInvite(body){
  if(!keys(body,['inviteCode'])||typeof body.inviteCode!=='string'||!/^[A-Za-z0-9_-]{24,128}$/.test(body.inviteCode))throw invalid();
  return body.inviteCode;
}
const badOutput = () => new Fault(502,'INVALID_MODEL_OUTPUT','The assistant did not return a usable result. No action was taken.');
function outputString(v,max=MAX_OUTPUT) {
  if(typeof v!=='string'||!v.trim()||bytes(v)>max||/[\u0000\u0001-\u0008\u000b\u000c\u000e-\u001f\u007f]/u.test(v))throw badOutput();
  return v;
}
export const extractSchema={type:'object',additionalProperties:false,properties:{fields:{type:'array',maxItems:25,items:{type:'object',additionalProperties:false,properties:{label:{type:'string'},value:{type:'string'}},required:['label','value']}}},required:['fields']};
export const flashcardsSchema={type:'object',additionalProperties:false,properties:{cards:{type:'array',maxItems:20,items:{type:'object',additionalProperties:false,properties:{front:{type:'string'},back:{type:'string'}},required:['front','back']}}},required:['cards']};
export function validateResult(mode,raw) {
  if(!['extract','flashcards'].includes(mode))return {kind:'text',result:outputString(raw)};
  let v=raw;
  if(typeof v==='string'){
    outputString(v);
    try{v=JSON.parse(v);}catch{throw badOutput();}
  }
  const field=mode==='extract'?'fields':'cards';
  const maximum=mode==='extract'?25:20;
  const pair=mode==='extract'?['label','value']:['front','back'];
  if(!keys(v,[field])||!Array.isArray(v[field])||v[field].length>maximum)throw badOutput();
  const list=v[field].map(row=>{
    if(!keys(row,pair)||!pair.every(k=>Object.hasOwn(row,k)))throw badOutput();
    return Object.fromEntries(pair.map(k=>[k,outputString(row[k],k==='label'?128:1024)]));
  });
  const result={[field]:list};if(bytes(JSON.stringify(result))>MAX_OUTPUT)throw badOutput();
  return {kind:mode,result};
}

