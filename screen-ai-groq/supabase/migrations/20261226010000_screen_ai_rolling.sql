-- Upgrade only AFTER v1 and while SQL admission is disabled. Preserve data and ACLs.
begin;
select pg_advisory_xact_lock(381772110::bigint);
do $$ begin
  if (select enabled from screen_ai_private.config where singleton) then
    raise exception 'Disable pilot SQL admission before upgrading quotas';
  end if;
end $$;
alter table screen_ai_private.config add column if not exists minute_calls integer not null default 8;
alter table screen_ai_private.config drop constraint if exists config_minute_tokens_check;
alter table screen_ai_private.config drop constraint if exists config_daily_calls_check;
alter table screen_ai_private.config drop constraint if exists config_monthly_calls_check;
alter table screen_ai_private.config drop constraint if exists config_minute_calls_check;
-- Never raise more restrictive existing limits.
update screen_ai_private.config set minute_tokens=least(minute_tokens,6500),daily_calls=least(daily_calls,80),
  monthly_calls=least(monthly_calls,2240),minute_calls=least(minute_calls,8) where singleton;
alter table screen_ai_private.config alter column minute_tokens set default 6500,
  alter column daily_calls set default 80,alter column monthly_calls set default 2240,
  alter column minute_calls set default 8;
alter table screen_ai_private.config add constraint config_minute_tokens_check check(minute_tokens between 1 and 6500),
  add constraint config_daily_calls_check check(daily_calls between 1 and 80),
  add constraint config_monthly_calls_check check(monthly_calls between 1 and 2240),
  add constraint config_minute_calls_check check(minute_calls between 1 and 8);
create table if not exists screen_ai_private.dispatches(
  uid text not null,id uuid not null,held integer not null check(held between 1 and 6000),
  dispatched_at timestamptz not null,closed_at timestamptz,primary key(uid,id));
create index if not exists screen_ai_dispatch_closed on screen_ai_private.dispatches(closed_at);
alter table screen_ai_private.dispatches enable row level security;
revoke all on table screen_ai_private.dispatches from public,anon,authenticated,service_role;
-- Conservatively retain older charged/uncertain requests; do not discard ledger.
insert into screen_ai_private.dispatches(uid,id,held,dispatched_at,closed_at)
select uid,id,held,clock_timestamp(),case when status='running' then null else clock_timestamp()+interval '45 seconds' end
from screen_ai_private.requests where held>0 and (status='running' or (status in ('complete','failed','cancelled') and charge>0))
on conflict(uid,id) do nothing;
create or replace function public.screen_ai_quota_v1(command jsonb) returns jsonb
language plpgsql security definer set search_path=pg_catalog as $$
declare
  a text:=command->>'action'; uid_arg text:=command->>'uid'; id_arg uuid;
  t timestamptz; d text; m text; min_key text; d_exp timestamptz; m_exp timestamptz; min_exp timestamptz;
  cfg screen_ai_private.config%rowtype; r screen_ai_private.requests%rowtype;
  has_row boolean; held_arg integer; charge_arg integer; outcome text:=command->>'outcome';
  gd text; gm text; ud text; adjustment integer; recent_calls bigint; recent_tokens bigint;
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
  -- Active calls never expire without a terminal state. Unknown dispatches
  -- intentionally fail closed pending operator review.
  delete from screen_ai_private.dispatches where closed_at is not null and closed_at <= t-interval '70 seconds';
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
    if not screen_ai_private.gate('reserve-attempt',uid_arg,min_key,min_exp,8,3) then return screen_ai_private.bad('RATE_LIMIT');end if;
    gd:='day:'||d;gm:='month:'||m;ud:=gd||':'||uid_arg;
    if screen_ai_private.count_key(gd)+held_arg>cfg.global_day or screen_ai_private.count_key(gm)+held_arg>cfg.global_month or
       screen_ai_private.count_key(ud)+held_arg>cfg.user_day or
       screen_ai_private.count_key('calls:'||gd)>=cfg.daily_calls or screen_ai_private.count_key('calls:'||gm)>=cfg.monthly_calls or
       screen_ai_private.count_key('calls:'||ud)>=40 then return screen_ai_private.bad('QUOTA_EXHAUSTED');end if;
    perform screen_ai_private.add_key(gd,held_arg,d_exp);perform screen_ai_private.add_key(gm,held_arg,m_exp);perform screen_ai_private.add_key(ud,held_arg,d_exp);
    perform screen_ai_private.add_key('calls:'||gd,1,d_exp);perform screen_ai_private.add_key('calls:'||gm,1,m_exp);perform screen_ai_private.add_key('calls:'||ud,1,d_exp);
    insert into screen_ai_private.requests values(uid_arg,id_arg,'reserved',held_arg,held_arg,d,m,t+interval '2 days');
    return ok||jsonb_build_object('held',held_arg);
  elsif a='dispatch' then
    if not has_row or r.status<>'reserved' then return screen_ai_private.bad('CANCELLED',409);end if;
    if cfg.billing_stop then return screen_ai_private.bad('BILLING_UNCERTAIN',503);end if;
    -- Atomic rolling dispatch guard, not a fixed reserve-time minute.
    if t > r.expires - interval '2 days' + interval '10 seconds' or r.day<>d then return screen_ai_private.bad('QUOTA_RESET_SOON');end if;
    select count(*),coalesce(sum(held),0) into recent_calls,recent_tokens from screen_ai_private.dispatches;
    if recent_calls>=cfg.minute_calls or recent_tokens+r.held>cfg.minute_tokens then return screen_ai_private.bad('RATE_LIMIT');end if;
    insert into screen_ai_private.dispatches(uid,id,held,dispatched_at,closed_at) values(uid_arg,id_arg,r.held,t,null);
    update screen_ai_private.requests set status='running' where uid=uid_arg and id=id_arg;
    return ok||jsonb_build_object('dispatchBeforeMs',floor(extract(epoch from t+interval '5 seconds')*1000)::bigint);
  elsif a in ('abandon','cancel') then
    if a='cancel' and not screen_ai_private.gate('control',uid_arg,min_key,min_exp,60,12) then return screen_ai_private.bad('RATE_LIMIT');end if;
    if not has_row then
      if a='abandon' then return ok;end if;
      insert into screen_ai_private.requests values(uid_arg,id_arg,'cancelled',0,0,d,m,t+interval '2 days');
      return ok||jsonb_build_object('state','cancelled','chargedTokens',0);
    end if;
    if r.status in ('complete','failed') then return screen_ai_private.bad('ALREADY_FINISHED',409);end if;
    if r.status='running' then
      -- Cancel does not prove provider ceased: hold additional timeout headroom.
      update screen_ai_private.dispatches set closed_at=t+interval '45 seconds' where uid=uid_arg and id=id_arg and closed_at is null;
    end if;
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
    -- Rolling charge never refunds. Unknown or cancelled charge holds more time.
    update screen_ai_private.dispatches set closed_at=greatest(coalesce(closed_at,t),
      case when charge_arg is null or charge_arg<0 or charge_arg>r.held or r.status='cancelled' then t+interval '45 seconds' else t end)
      where uid=uid_arg and id=id_arg;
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
