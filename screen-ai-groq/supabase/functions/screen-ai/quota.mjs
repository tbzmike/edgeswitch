// Dedicated Supabase project. All critical settings live server-side in SQL.
export function limits(env){
  if(env.SCREEN_AI_ENABLED!=='1'||env.GROQ_ZDR_CONFIRMED!=='1'||env.FREE_PLANS_CONFIRMED!=='1')throw Error('disabled');
}
export function quotaRpc(url,key,fetcher=fetch){
  if(!/^https:\/\/[a-z0-9]{20}\.supabase\.co$/.test(url)||typeof key!=='string'||key.length<32||/\s/.test(key))throw Error('Invalid database configuration');
  return (command,signal)=>fetcher(url+'/rest/v1/rpc/screen_ai_quota_v1',{method:'POST',redirect:'error',headers:{apikey:key,authorization:'Bearer '+key,'content-type':'application/json'},body:JSON.stringify({command}),signal});
}

