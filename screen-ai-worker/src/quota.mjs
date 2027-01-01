// This ledger stores numeric accounting, pseudonymous IDs, random request IDs and
// status only. It is run synchronously in one global SQLite Durable Object transaction.
const MIN=60000,DAY=86400000;
const bad=(code,status=429)=>({ok:false,code,status});
const good=extra=>({ok:true,...extra});
export function limits(env={}){
  function n(name, fallback, min,max){
    const raw=env[name]===undefined?String(fallback):env[name];
    if(typeof raw!=='string'||!/^\d+$/.test(raw)||Number(raw)<min||Number(raw)>max||!Number.isSafeInteger(Number(raw)))throw Error('invalid quota configuration');
    return Number(raw);
  }
  // This pilot never permits paid overage; changing business model requires
  // deliberate code/config review. 1000 neurons of provider headroom.
  return {
    globalDay:n('DAILY_NEURONS',9000,1,9000),
    globalMonth:n('MONTHLY_NEURONS',270000,1,279000),
    userDay:n('USER_DAILY_NEURONS',1000,1,9000),
    globalDayCalls:n('GLOBAL_DAILY_CALLS',2000,1,5000),
    userDayCalls:n('USER_DAILY_CALLS',40,1,500),
    globalMinute:n('GLOBAL_MINUTE_CALLS',40,1,120),
    userMinute:n('USER_MINUTE_CALLS',3,1,20),
  };
}
export class Ledger {
  constructor(store,config,now=Date.now()){
    this.s=store;this.cap=config;this.now=now;
    let d=new Date(now);
    this.day=d.toISOString().slice(0,10);
    this.month=this.day.slice(0,7);
    this.minute=Math.floor(now/MIN);
    this.dayEnd=(Math.floor(now/DAY)+1)*DAY;
    this.monthEnd=Date.UTC(d.getUTCFullYear(),d.getUTCMonth()+1,1);
  }
  get(k){return this.s.get(k,this.now);}
  put(k,value,expires){this.s.put(k,value,expires);}
  readCount(k){return this.get(k)||0;}
  count(k,n,expires){
    const next=this.readCount(k)+n;
    if(!Number.isSafeInteger(next)||next<0)throw Error('quota counter corrupted');
    this.put(k,next,expires);return next;
  }
  key(uid,id){return 'request:'+uid+':'+id;}
  account(row,n,call){
    const globalD='cost:d:'+row.day, globalM='cost:m:'+row.month, userD=globalD+':'+row.uid;
    this.count(globalD,n,row.dayEnd+2*DAY);this.count(globalM,n,row.monthEnd+2*DAY);
    this.count(userD,n,row.dayEnd+2*DAY);
    if(call){this.count('call:'+globalD,1,row.dayEnd+2*DAY);this.count('call:'+userD,1,row.dayEnd+2*DAY);}
  }
  gate(which,id,siteCap,userCap){
    const expiry=(this.minute+2)*MIN, prefix='rate:'+which+':'+this.minute;
    const g=prefix+':all',u=prefix+':'+id;
    // Always count attempts up to a saturated cap; no attacker-controlled
    // unbounded rows after the global rate is exhausted.
    if(this.readCount(g)>=siteCap)return bad('RATE_LIMIT');
    this.count(g,1,expiry);
    if(this.readCount(u)>=userCap)return bad('RATE_LIMIT');
    this.count(u,1,expiry);return good({});
  }
  reserve(uid,id,held){
    if(!Number.isSafeInteger(held)||held<=0||held>9000)return bad('BAD_RESERVATION',503);
    const rejected=this.gate('inference',uid,this.cap.globalMinute,this.cap.userMinute);
    if(!rejected.ok)return rejected;
    const k=this.key(uid,id);
    if(this.get(k))return bad('DUPLICATE_REQUEST',409);
    if(this.get('billing-stop:'+this.day))return bad('BILLING_UNCERTAIN',503);
    // Don't admit work just before provider UTC rollover. Unknown dispatched
    // charges stay reserved; the provider's Free-plan hard limit is the final cap.
    if(this.dayEnd-this.now<120000)return bad('QUOTA_RESET_SOON');
    const g='cost:d:'+this.day,m='cost:m:'+this.month,u=g+':'+uid;
    if(this.readCount(g)+held>this.cap.globalDay||this.readCount(m)+held>this.cap.globalMonth||
       this.readCount(u)+held>this.cap.userDay||this.readCount('call:'+g)>=this.cap.globalDayCalls||
       this.readCount('call:'+u)>=this.cap.userDayCalls)return bad('QUOTA_EXHAUSTED');
    const row={uid,held,charge:held,status:'reserved',day:this.day,month:this.month,dayEnd:this.dayEnd,monthEnd:this.monthEnd,expires:this.now+2*DAY};
    this.account(row,held,true);this.put(k,row,row.expires);
    return good({held});
  }
  dispatch(uid,id){
    const k=this.key(uid,id),row=this.get(k);
    if(!row||row.status!=='reserved')return bad('CANCELLED',409);
    row.status='running';this.put(k,row,row.expires);return good({});
  }
  settle(uid,id,outcome,charge){
    const k=this.key(uid,id),row=this.get(k);
    if(!row)return bad('QUOTA_UNAVAILABLE',503);
    const inconsistent=outcome==='uncertain'||(charge!==null&&(!Number.isSafeInteger(charge)||charge<0||charge>row.held));
    if(row.status==='cancelled'){
      // Even a late, discarded result revealing contradictory usage must
      // stop new admissions rather than refunding the cancellation.
      if(row.held>0&&inconsistent)this.put('billing-stop:'+row.day,1,row.dayEnd+2*DAY);
      return bad('CANCELLED',409);
    }
    if(row.status!=='running')return bad('DUPLICATE_REQUEST',409);
    if(inconsistent){
      // Do not refund or admit additional calls after an unexpected provider usage result.
      this.put('billing-stop:'+row.day,1,row.dayEnd+2*DAY);
      row.status='failed';this.put(k,row,row.expires);
      return bad('BILLING_UNCERTAIN',503);
    }
    const actual=charge===null?row.held:charge;
    this.account(row,actual-row.held,false);
    row.status=outcome==='success'?'complete':'failed';row.charge=actual;
    this.put(k,row,row.expires);return good({chargedNeurons:actual,estimated:charge===null});
  }
  cancel(uid,id){
    const gate=this.gate('control',uid,120,12);if(!gate.ok)return gate;
    const k=this.key(uid,id),row=this.get(k);
    if(!row){
      // Tombstone a cancel that arrives before the request reserves budget.
      // Control gate bounds creation; no user content or charge saved.
      this.put(k,{uid,status:'cancelled',held:0,charge:0,expires:this.now+2*DAY},this.now+2*DAY);
      return good({state:'cancelled',chargedNeurons:0});
    }
    if(row.status==='cancelled')return good({state:'cancelled',chargedNeurons:row.charge});
    if(row.status==='complete'||row.status==='failed')return bad('ALREADY_FINISHED',409);
    if(row.status==='reserved'){this.account(row,-row.held,false);row.charge=0;}
    row.status='cancelled';this.put(k,row,row.expires);
    return good({state:'cancelled',chargedNeurons:row.charge});
  }
  internalCancel(uid,id){
    // The Worker can abandon its own one admitted request without consuming
    // a public control rate, even if a client has disconnected.
    const k=this.key(uid,id),row=this.get(k);
    if(!row||!['reserved','running'].includes(row.status))return good({});
    if(row.status==='reserved'){this.account(row,-row.held,false);row.charge=0;}
    row.status='cancelled';this.put(k,row,row.expires);return good({});
  }
  handle(command){
    this.s.purge(this.now);
    const {action,uid,id,held,outcome,charge,rateKey}=command;
    switch(action){
      case 'login':return this.gate('login',rateKey,60,5);
      case 'admit':return this.gate('payload',uid,120,30);
      case 'reserve':return this.reserve(uid,id,held);
      case 'dispatch':return this.dispatch(uid,id);
      case 'settle':return this.settle(uid,id,outcome,charge);
      case 'cancel':return this.cancel(uid,id);
      case 'abandon':return this.internalCancel(uid,id);
      default:return bad('QUOTA_UNAVAILABLE',503);
    }
  }
}
export class SqlStore {
  constructor(sql){this.sql=sql;}
  init(){
    this.sql.exec('CREATE TABLE IF NOT EXISTS ledger (k TEXT PRIMARY KEY, v TEXT NOT NULL, expires INTEGER NOT NULL)');
    this.sql.exec('CREATE INDEX IF NOT EXISTS ledger_expiry ON ledger(expires)');
  }
  get(key,now){
    const row=this.sql.exec('SELECT v FROM ledger WHERE k=? AND expires>?',key,now).toArray()[0];
    return row===undefined?null:JSON.parse(row.v);
  }
  put(key,value,expires){
    this.sql.exec('INSERT INTO ledger(k,v,expires) VALUES(?,?,?) ON CONFLICT(k) DO UPDATE SET v=excluded.v,expires=excluded.expires',key,JSON.stringify(value),expires);
  }
  purge(now){this.sql.exec('DELETE FROM ledger WHERE expires<=?',now);}
}
