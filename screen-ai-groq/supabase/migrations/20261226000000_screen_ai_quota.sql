-- Dedicated project only. No content or provider tokens stored. All quota
-- operations serialize on a single transaction advisory lock. Server clock.
begin;
create schema if not exists screen_ai_private;
revoke all on schema screen_ai_private from public, anon, authenticated;
create table if not exists screen_ai_private.counters(
  k text primary key, n bigint not null check(n >= 0), expires timestamptz not null);
create index if not exists screen_ai_counter_expiry on screen_ai_private.counters(expires);
create table if not exists screen_ai_private.requests(
  uid text not null, id uuid not null, status text not null check(status in ('reserved','running','cancelled','complete','failed')),
  held integer not null check(held>=0), charge integer not null check(charge>=0),
  day text not null, month text not null, expires timestamptz not null, primary key(uid,id));
create index if not exists screen_ai_request_expiry on screen_ai_private.requests(expires);
-- Default OFF: operator must configure *after* inspecting actual account limits.
create table if not exists screen_ai_private.config(
  singleton boolean primary key default true check(singleton),
  enabled boolean not null default false, billing_stop boolean not null default false,
  global_day integer not null default 100000 check(global_day between 1 and 100000),
  global_month integer not null default 2800000 check(global_month between 1 and 2800000),
  user_day integer not null default 20000 check(user_day between 1 and 100000),
  minute_tokens integer not null default 6000 check(minute_tokens between 1 and 6000),
  daily_calls integer not null default 300 check(daily_calls between 1 and 300),
  monthly_calls integer not null default 8000 check(monthly_calls between 1 and 8000));
insert into screen_ai_private.config(singleton) values(true) on conflict do nothing;
alter table screen_ai_private.counters enable row level security;
alter table screen_ai_private.requests enable row level security;
alter table screen_ai_private.config enable row level security;
revoke all on all tables in schema screen_ai_private from public, anon, authenticated, service_role;

create or replace function screen_ai_private.count_key(p_key text) returns bigint
language sql security invoker set search_path=pg_catalog as $$
  select coalesce((select n from screen_ai_private.counters where k=p_key),0)
$$;
create or replace function screen_ai_private.add_key(p_key text,p_delta integer,p_expires timestamptz) returns void
language plpgsql security invoker set search_path=pg_catalog as $$
begin
  -- Negative deltas cannot create new counters; corruption aborts transaction.
  if p_delta<0 then
    update screen_ai_private.counters set n=n+p_delta where k=p_key;
    if not found then raise exception 'counter unavailable'; end if;
  else
    insert into screen_ai_private.counters(k,n,expires) values(p_key,p_delta,p_expires)
      on conflict(k) do update set n=screen_ai_private.counters.n+excluded.n;
  end if;
end
$$;
create or replace function screen_ai_private.bad(p_code text,p_status integer default 429) returns jsonb
language sql immutable security invoker set search_path=pg_catalog as $$
  select jsonb_build_object('ok',false,'code',p_code,'status',p_status)
$$;
create or replace function screen_ai_private.gate(p_which text,p_uid text,p_min text,p_exp timestamptz,p_global integer,p_user integer) returns boolean
language plpgsql security invoker set search_path=pg_catalog as $$
declare g text:='gate:'||p_which||':'||p_min||':*'; u text:='gate:'||p_which||':'||p_min||':'||p_uid;
begin
  if screen_ai_private.count_key(g)>=p_global then return false; end if;
  perform screen_ai_private.add_key(g,1,p_exp);
  if screen_ai_private.count_key(u)>=p_user then return false; end if;
  perform screen_ai_private.add_key(u,1,p_exp);return true;
end
$$;
create or replace function public.screen_ai_quota_v1(command jsonb) returns jsonb
language plpgsql security definer set search_path=pg_catalog as $$
declare
  a text:=command->>'action'; uid_arg text:=command->>'uid'; id_arg uuid;
  t timestamptz; d text; m text; min_key text; d_exp timestamptz; m_exp timestamptz; min_exp timestamptz;
  cfg screen_ai_private.config%rowtype; r screen_ai_private.requests%rowtype;
  has_row boolean; held_arg integer; charge_arg integer; outcome text:=command->>'outcome';
  gd text; gm text; ud text; gmin text; adjustment integer;
  ok jsonb:='{"ok":true}'::jsonb;
begin
  -- Fail closed on unknown action or bad internal request. No user-supplied configuration.
  if a is null or a not in ('login','admit','reserve','dispatch','settle','cancel','abandon') then return screen_ai_private.bad('QUOTA_UNAVAILABLE',503);end if;
  if a='login' then
    uid_arg:=command->>'rateKey';
    if uid_arg is null or uid_arg !~ '^[A-Za-z0-9_-]{43}$' then return screen_ai_private.bad('QUOTA_UNAVAILABLE',503);end if;
  else
    if uid_arg is null or uid_arg !~ '^u_[A-Za-z0-9_-]{12,64}$' then return screen_ai_private.bad('QUOTA_UNAVAILABLE',503);end if;
    if a<>'admit' then
      if command->>'id' is null or command->>'id' !~ '^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$' then return screen_ai_private.bad('QUOTA_UNAVAILABLE',503);end if;
      id_arg:=(command->>'id')::uuid;
    end if;
  end if;
  -- One shared serial transaction; never hold during provider calls.
  perform pg_advisory_xact_lock(381772110::bigint);
  t:=clock_timestamp();d:=to_char(t at time zone 'UTC','YYYY-MM-DD');m:=left(d,7);
  min_key:=to_char(t at time zone 'UTC','YYYY-MM-DD-HH24-MI');
  d_exp:=((date_trunc('day',t at time zone 'UTC')+interval '3 days') at time zone 'UTC');
  m_exp:=((date_trunc('month',t at time zone 'UTC')+interval '1 month 3 days') at time zone 'UTC');
  min_exp:=t+interval '2 minutes';
  select * into strict cfg from screen_ai_private.config where singleton;
  if not cfg.enabled then return screen_ai_private.bad('QUOTA_UNAVAILABLE',503);end if;
  delete from screen_ai_private.counters where expires<=t;
  delete from screen_ai_private.requests where expires<=t;
  if a='login' then
    if not screen_ai_private.gate('login',uid_arg,min_key,min_exp,30,10) then return screen_ai_private.bad('RATE_LIMIT');end if;return ok;
  elsif a='admit' then
    if not screen_ai_private.gate('payload',uid_arg,min_key,min_exp,60,10) then return screen_ai_private.bad('RATE_LIMIT');end if;return ok;
  end if;
  select * into r from screen_ai_private.requests where uid=uid_arg and id=id_arg;
  has_row:=found;
  if a='reserve' then
    if jsonb_typeof(command->'held')<>'number' or command->>'held' is null or command->>'held' !~ '^\d{1,4}$' then return screen_ai_private.bad('QUOTA_UNAVAILABLE',503);end if;
    held_arg:=(command->>'held')::integer;
    if held_arg<1 or held_arg>6000 then return screen_ai_private.bad('QUOTA_UNAVAILABLE',503);end if;
    if has_row then return screen_ai_private.bad(case when r.status='cancelled' then 'CANCELLED' else 'DUPLICATE_REQUEST' end,409);end if;
    if cfg.billing_stop then return screen_ai_private.bad('BILLING_UNCERTAIN',503);end if;
    -- UTC day boundary margin and a one-minute reservation window prevent burst overdraft.
    if d_exp-t < interval '2 days 2 minutes' then return screen_ai_private.bad('QUOTA_RESET_SOON');end if;
    if not screen_ai_private.gate('inference',uid_arg,min_key,min_exp,15,3) then return screen_ai_private.bad('RATE_LIMIT');end if;
    gd:='day:'||d;gm:='month:'||m;ud:=gd||':'||uid_arg;gmin:='tokens:minute:'||min_key;
    if screen_ai_private.count_key(gd)+held_arg>cfg.global_day or screen_ai_private.count_key(gm)+held_arg>cfg.global_month or
       screen_ai_private.count_key(ud)+held_arg>cfg.user_day or screen_ai_private.count_key(gmin)+held_arg>cfg.minute_tokens or
       screen_ai_private.count_key('calls:'||gd)>=cfg.daily_calls or screen_ai_private.count_key('calls:'||gm)>=cfg.monthly_calls or
       screen_ai_private.count_key('calls:'||ud)>=40 then return screen_ai_private.bad('QUOTA_EXHAUSTED');end if;
    perform screen_ai_private.add_key(gd,held_arg,d_exp);perform screen_ai_private.add_key(gm,held_arg,m_exp);perform screen_ai_private.add_key(ud,held_arg,d_exp);
    perform screen_ai_private.add_key(gmin,held_arg,min_exp);perform screen_ai_private.add_key('calls:'||gd,1,d_exp);perform screen_ai_private.add_key('calls:'||gm,1,m_exp);perform screen_ai_private.add_key('calls:'||ud,1,d_exp);
    insert into screen_ai_private.requests values(uid_arg,id_arg,'reserved',held_arg,held_arg,d,m,t+interval '2 days');
    return ok||jsonb_build_object('held',held_arg);
  elsif a='dispatch' then
    if not has_row or r.status<>'reserved' then return screen_ai_private.bad('CANCELLED',409);end if;
    if cfg.billing_stop then return screen_ai_private.bad('BILLING_UNCERTAIN',503);end if;
    update screen_ai_private.requests set status='running' where uid=uid_arg and id=id_arg;return ok;
  elsif a in ('abandon','cancel') then
    if a='cancel' and not screen_ai_private.gate('control',uid_arg,min_key,min_exp,60,12) then return screen_ai_private.bad('RATE_LIMIT');end if;
    if not has_row then
      if a='abandon' then return ok;end if;
      insert into screen_ai_private.requests values(uid_arg,id_arg,'cancelled',0,0,d,m,t+interval '2 days');
      return ok||jsonb_build_object('state','cancelled','chargedTokens',0);
    end if;
    if r.status in ('complete','failed') then return screen_ai_private.bad('ALREADY_FINISHED',409);end if;
    if r.status='reserved' then
      gd:='day:'||r.day;gm:='month:'||r.month;ud:=gd||':'||uid_arg;
      perform screen_ai_private.add_key(gd,-r.held,d_exp);perform screen_ai_private.add_key(gm,-r.held,m_exp);perform screen_ai_private.add_key(ud,-r.held,d_exp);
      r.charge:=0;
    end if;
    update screen_ai_private.requests set status='cancelled',charge=r.charge where uid=uid_arg and id=id_arg;
    return ok||jsonb_build_object('state','cancelled','chargedTokens',r.charge);
  elsif a='settle' then
    if not has_row then return screen_ai_private.bad('QUOTA_UNAVAILABLE',503);end if;
    if outcome not in ('success','failed') or outcome is null then return screen_ai_private.bad('QUOTA_UNAVAILABLE',503);end if;
    if command->>'charge' is not null then
      if command->>'charge' !~ '^(-?[0-9]{1,8})$' then charge_arg:=-1;else charge_arg:=(command->>'charge')::integer;end if;
    end if;
    if r.status not in ('running','cancelled') then return screen_ai_private.bad('DUPLICATE_REQUEST',409);end if;
    if charge_arg is not null and (charge_arg<0 or charge_arg>r.held) then
      update screen_ai_private.config set billing_stop=true where singleton;
      if r.status='running' then update screen_ai_private.requests set status='failed' where uid=uid_arg and id=id_arg;end if;
      return screen_ai_private.bad('BILLING_UNCERTAIN',503);
    end if;
    if r.status='cancelled' then return screen_ai_private.bad('CANCELLED',409);end if;
    adjustment:=coalesce(charge_arg,r.held)-r.held;
    gd:='day:'||r.day;gm:='month:'||r.month;ud:=gd||':'||uid_arg;
    perform screen_ai_private.add_key(gd,adjustment,d_exp);perform screen_ai_private.add_key(gm,adjustment,m_exp);perform screen_ai_private.add_key(ud,adjustment,d_exp);
    update screen_ai_private.requests set status=case when outcome='success' then 'complete' else 'failed' end,charge=coalesce(charge_arg,r.held) where uid=uid_arg and id=id_arg;
    return ok||jsonb_build_object('chargedTokens',coalesce(charge_arg,r.held),'estimated',charge_arg is null);
  end if;
  return screen_ai_private.bad('QUOTA_UNAVAILABLE',503);
end
$$;
revoke all on all functions in schema screen_ai_private from public, anon, authenticated, service_role;
revoke all on function public.screen_ai_quota_v1(jsonb) from public, anon, authenticated;
grant execute on function public.screen_ai_quota_v1(jsonb) to service_role;
commit;

