import {makeHandler} from './handler.mjs';
import {groqBinding} from './provider.mjs';
import {quotaRpc} from './quota.mjs';
const handler=makeHandler();
Deno.serve(async(request)=>{
  // Never log or persist payload, token, key, result, stack trace or provider error.
  const env:Record<string,any>=Object.fromEntries(['SCREEN_AI_ENABLED','PUBLIC_AI_ENABLED','SCREEN_AI_PUBLIC_KEY','GROQ_ZDR_CONFIRMED','FREE_PLANS_CONFIRMED','SIGNING_SECRET','INVITES_JSON'].map(k=>[k,Deno.env.get(k)]));
  try{
    env.AI=groqBinding(Deno.env.get('GROQ_API_KEY'));
    env.QUOTA=quotaRpc(Deno.env.get('SUPABASE_URL'),Deno.env.get('SUPABASE_SERVICE_ROLE_KEY'));
  }catch{/* Fail closed in handler. */}
  return handler(request,env);
});

