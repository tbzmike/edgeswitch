package za.co.edgeswitch.sidebar;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import za.co.edgeswitch.sidebar.FreezeRunReport.Decision;

/** An explicit, local session. Package operations happen only on its two user actions. */
final class UseOnceSession {
    private static final String PREFS="use_once_session";
    private static final int LIMIT=32;
    private static final AtomicBoolean BUSY=new AtomicBoolean();
    private static long revision;
    private UseOnceSession(){}

    interface Result { void finished(Outcome outcome); }
    static final class Outcome {
        final int changed,deferred,failed;
        final String message;
        Outcome(int changed,int deferred,int failed,String message){
            this.changed=changed;this.deferred=deferred;this.failed=failed;this.message=message;
        }
    }
    enum ReviewState { ELIGIBLE, PROTECTED, STALE }
    static final class Row {
        final String pkg,label,reason;
        final ReviewState state;
        private Row(String pkg,String label,ReviewState state,String reason) {
            this.pkg=pkg;this.label=label;this.state=state;this.reason=reason;
        }
    }
    static final class Preview {
        final List<Row> rows;
        final int eligible,deferred,stale;
        final String message;
        private final UseOnceReviewGate gate;

        private Preview(List<Row> rows,String message,UseOnceReviewGate gate) {
            List<Row> sorted=new ArrayList<>(rows);
            sorted.sort(Comparator.comparing((Row r)->r.state)
                    .thenComparing(r->r.label,String.CASE_INSENSITIVE_ORDER).thenComparing(r->r.pkg));
            this.rows=Collections.unmodifiableList(sorted);
            this.message=message;
            this.gate=gate;
            int e=0,d=0,s=0;
            for(Row row:rows) {
                if(row.state==ReviewState.ELIGIBLE)e++;
                else if(row.state==ReviewState.PROTECTED)d++;
                else s++;
            }
            eligible=e;deferred=d;stale=s;
        }
        private static Preview unavailable(String message) {
            return new Preview(Collections.emptyList(),message,
                    new UseOnceReviewGate(-1,Collections.emptyMap(),Collections.emptyMap()));
        }
    }
    private static final class Snapshot {
        final long revision;
        final Map<String,?> ownership;
        Snapshot(long revision,Map<String,?> ownership){
            this.revision=revision;this.ownership=ownership;
        }
    }
    private static synchronized Snapshot snapshot(Context c){
        return new Snapshot(revision,new HashMap<>(prefs(c).getAll()));
    }
    private static final class State {
        final PackageInfo info;
        final int enabled;
        final boolean hidden;
        State(PackageInfo info,int enabled,boolean hidden){this.info=info;this.enabled=enabled;this.hidden=hidden;}
        boolean frozen(){return hidden||!info.applicationInfo.enabled
                ||enabled>=PackageManager.COMPONENT_ENABLED_STATE_DISABLED;}
        boolean restorableFrozen(){return hidden
                ||enabled==PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER;}
        UseOnceRecord record(boolean wasHidden){
            return new UseOnceRecord(info.applicationInfo.uid,info.firstInstallTime,info.lastUpdateTime,enabled,wasHidden);
        }
        boolean sameInstall(State other){
            return info.applicationInfo.uid==other.info.applicationInfo.uid
                    &&info.firstInstallTime==other.info.firstInstallTime
                    &&info.lastUpdateTime==other.info.lastUpdateTime;
        }
        boolean matches(UseOnceRecord record){
            return record.canRestore(info.applicationInfo.uid,info.firstInstallTime,info.lastUpdateTime,enabled,frozen());
        }
    }

    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    static boolean hasActive(Context c){return !prefs(c).getAll().isEmpty();}
    static boolean owns(Context c,String pkg){
        if(pkg==null)return false;
        try{return UseOnceRecord.decode(prefs(c).getString(pkg,null))!=null;}
        catch(ClassCastException invalid){return false;}
    }
    static synchronized void changedElsewhere(Context c,String pkg){
        if(pkg!=null&&prefs(c).contains(pkg)){
            prefs(c).edit().remove(pkg).commit();
            revision++;
        }
    }
    static synchronized void observePackageChange(Context c,String pkg){
        if(pkg==null)return;
        UseOnceRecord record=UseOnceRecord.decode(prefs(c).getAll().get(pkg));
        if(record==null)return;
        State current=state(c,pkg);
        if(current==null||!current.matches(record))dropIfOwned(c,pkg,record);
    }
    private static synchronized boolean remember(Context c,String pkg,UseOnceRecord record){
        if(UseOnceRecord.decode(record.encode())==null)return false;
        boolean saved=prefs(c).edit().putString(pkg,record.encode()).commit();
        revision++;
        return saved;
    }
    private static void dropIfOwned(Context c,String pkg,UseOnceRecord record){
        dropIfUnchanged(c,pkg,record.encode());
    }
    private static synchronized void dropIfUnchanged(Context c,String pkg,Object record){
        if(record!=null&&record.equals(prefs(c).getAll().get(pkg))){
            prefs(c).edit().remove(pkg).commit();
            revision++;
        }
    }

    static boolean begin(Context c,String owner,BooleanSupplier active,Result done) {
        if(!FreezeControls.useOnceEnabled(c)||!EnableRules.valid(c,owner))return false;
        return start(c,active,done,(app,current)->prepare(app,owner,current));
    }
    static boolean end(Context c,BooleanSupplier active,Result done) {
        return start(c,active,done,(app,current)->restore(app,current,null));
    }
    static boolean end(Context c,BooleanSupplier active,Preview preview,Result done) {
        return preview!=null&&start(c,active,done,(app,current)->restore(app,current,preview));
    }
    static boolean preview(Context c,BooleanSupplier active,Consumer<Preview> done){
        if(!BUSY.compareAndSet(false,true))return false;
        Context app=c.getApplicationContext();
        Handler main=new Handler(Looper.getMainLooper());
        long deadline=SystemClock.elapsedRealtime()+45_000L;
        new Thread(()->{
            Preview result;
            try{
                result=review(app,()->active.getAsBoolean()&&!Thread.currentThread().isInterrupted()
                        &&SystemClock.elapsedRealtime()<deadline&&ManualData.interactive(app)&&unlocked(app));
            }catch(InterruptedException stopped){
                Thread.currentThread().interrupt();
                result=Preview.unavailable("Review interrupted. Open End session again to retry.");
            }catch(RuntimeException unavailable){
                result=Preview.unavailable("Couldn’t check this session. No apps were refrozen.");
            }finally{BUSY.set(false);}
            Preview completed=result;
            main.post(()->done.accept(completed));
        },"EdgeSwitch Review End session").start();
        return true;
    }
    private interface Operation {Outcome run(Context c,BooleanSupplier current) throws InterruptedException;}
    private static boolean start(Context c,BooleanSupplier active,Result done,Operation operation){
        if(!BUSY.compareAndSet(false,true))return false;
        Context app=c.getApplicationContext();
        Handler main=new Handler(Looper.getMainLooper());
        long deadline=SystemClock.elapsedRealtime()+100_000L;
        new Thread(()->{
            Outcome result;
            try{
                result=operation.run(app,()->SystemClock.elapsedRealtime()<deadline&&active.getAsBoolean()&&!Thread.currentThread().isInterrupted()
                        &&ManualData.interactive(app)&&unlocked(app));
            }catch(InterruptedException stopped){
                Thread.currentThread().interrupt();
                result=new Outcome(0,0,1,"Session interrupted. Any successfully opened apps are still listed for End session.");
            }catch(RuntimeException unavailable){
                result=new Outcome(0,0,1,"Could not finish the operation. Check Freezer access and try again.");
            }finally{BUSY.set(false);}
            Outcome completed=result;
            main.post(()->done.finished(completed));
        },"EdgeSwitch Use once").start();
        return true;
    }

    private static boolean unlocked(Context c){
        KeyguardManager k=c.getSystemService(KeyguardManager.class);
        return k!=null&&!k.isKeyguardLocked();
    }
    private static State state(Context c,String pkg) {
        try{
            PackageManager pm=c.getPackageManager();
            PackageInfo info=pm.getPackageInfo(pkg,AppLaunch.MATCH_INACTIVE);
            if(info.applicationInfo==null||(info.applicationInfo.flags&ApplicationInfo.FLAG_INSTALLED)==0
                    ||info.firstInstallTime<=0||info.lastUpdateTime<info.firstInstallTime)return null;
            return new State(info,pm.getApplicationEnabledSetting(pkg),DhizukuFreezer.owns(c,pkg));
        }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){return null;}
    }

    private static boolean manageable(Context c,String pkg,State state,Set<String> protectedApps){
        ApplicationInfo app=state.info.applicationInfo;
        if(DhizukuFreezer.MANAGER.equals(pkg)||!AutoFreeze.manageable(c,app)
                ||FreezerSystemTargets.protectedPackage(app,FreezerSystemTargets.apex(state.info),protectedApps))return false;
        return !AutoFreeze.system(app)||FreezerSystemTargets.canChange(c,pkg,true);
    }

    private static Outcome prepare(Context c,String owner,BooleanSupplier current) throws InterruptedException{
        if(!FreezeControls.useOnceEnabled(c))return new Outcome(0,0,1,"Use once is off in Settings.");
        if(hasActive(c))return new Outcome(0,0,1,"End the current Use once session first.");
        if(!current.getAsBoolean())return new Outcome(0,0,1,"Open Use once from the visible panel.");
        Set<String> targets=new LinkedHashSet<>();
        targets.add(owner);
        targets.addAll(EnableRules.helpers(c,owner));
        if(EnableRules.allGames(c,owner))targets.addAll(EnableRules.disabledGames(c,owner));
        if(targets.size()>LIMIT)return new Outcome(0,0,1,"This rule selects too many apps for a Use once session.");
        Map<String,State> before=new LinkedHashMap<>();
        Set<String> protectedApps=FreezerSystemTargets.active(c);
        for(String pkg:targets){
            State existing=state(c,pkg);
            if(existing!=null&&!existing.frozen())continue;
            if(existing==null||!existing.restorableFrozen()||!manageable(c,pkg,existing,protectedApps)
                    ||existing.hidden&&AutoFreeze.system(existing.info.applicationInfo)){
                return new Outcome(0,0,1,"A frozen app is unavailable, protected, or not safely restorable. Nothing changed.");
            }
            before.put(pkg,existing);
        }
        if(before.isEmpty())return new Outcome(0,0,0,"No frozen apps needed waking.");
        int changed=0, failed=0;
        try(ShizukuRecents access=bind(c)){
            for(Map.Entry<String,State> entry:before.entrySet()){
                String pkg=entry.getKey();
                State initial=entry.getValue(), latest=state(c,pkg);
                if(!current.getAsBoolean()){failed++;break;}
                if(latest!=null&&initial.sameInstall(latest)&&!latest.frozen())continue;
                if(latest==null||!initial.sameInstall(latest)||latest.enabled!=initial.enabled||latest.hidden!=initial.hidden
                        ||!change(c,access,pkg,false,latest.hidden,current)){failed++;break;}
                State after=state(c,pkg);
                if(after==null||!initial.sameInstall(after)||after.frozen()){
                    failed++;break;
                }
                AutoFreeze.rememberChanged(c,pkg);
                if(!remember(c,pkg,after.record(initial.hidden))){failed++;break;}
                changed++;
            }
        }
        return new Outcome(changed,0,failed,failed>0
                ?"Could not wake every app. Use End session for apps that were woken."
                :changed==0?"No frozen apps needed waking.":changed+" app(s) woken temporarily.");
    }

    private static Preview review(Context c,BooleanSupplier current) throws InterruptedException{
        Snapshot snapshot=snapshot(c);
        List<Row> rows=new ArrayList<>();
        Map<String,Object> eligible=new HashMap<>(), stale=new HashMap<>();
        Map<String,State> candidates=new LinkedHashMap<>();
        Set<String> protectedApps=FreezerSystemTargets.active(c);
        for(Map.Entry<String,?> entry:snapshot.ownership.entrySet()){
            String pkg=entry.getKey();
            UseOnceRecord record=UseOnceRecord.decode(entry.getValue());
            State state=EnableRules.valid(c,pkg)?state(c,pkg):null;
            if(record==null||state==null||!state.matches(record)){
                stale.put(pkg,entry.getValue());
                rows.add(new Row(pkg,label(c,pkg,state),ReviewState.STALE,
                        "App unavailable or state changed since it was woken."));
            }else if(!manageable(c,pkg,state,protectedApps)){
                rows.add(new Row(pkg,label(c,pkg,state),ReviewState.PROTECTED,
                        "Protected app, or the phone lock must be unlocked."));
            }else candidates.put(pkg,state);
        }
        String blocked=null;
        if(!candidates.isEmpty()){
            Decision reason=AutoFreeze.safetyBlock(c);
            if(!current.getAsBoolean())blocked="This review is no longer active.";
            else if(reason!=null)blocked=reason.text;
            if(blocked!=null){
                for(Map.Entry<String,State> entry:candidates.entrySet()){
                    String pkg=entry.getKey();
                    rows.add(new Row(pkg,label(c,pkg,entry.getValue()),ReviewState.PROTECTED,blocked));
                }
            }else try(ShizukuRecents access=bind(c)){
                AutoFreeze.ExceptionSnapshot exceptions=AutoFreeze.sessionExceptions(
                        c,candidates.keySet(),foreground(c,access),access,SystemClock.elapsedRealtime()+12000L,current);
                for(Map.Entry<String,State> entry:candidates.entrySet()){
                    String pkg=entry.getKey();
                    String detail=exceptions.error;
                    ReviewState classification=ReviewState.PROTECTED;
                    State now=state(c,pkg);
                    Object raw=snapshot.ownership.get(pkg);
                    UseOnceRecord record=UseOnceRecord.decode(raw);
                    if(now==null||!now.matches(record)||!raw.equals(prefs(c).getAll().get(pkg))){
                        classification=ReviewState.STALE;
                        detail="App unavailable or state changed during review.";
                        stale.put(pkg,raw);
                    }else if(detail==null){
                        if(!current.getAsBoolean())detail="This review is no longer active.";
                        else if(BluetoothRuleReceiver.protects(c,pkg))detail=Decision.BLUETOOTH.text;
                        else if(exceptions.foreground.contains(pkg))detail=Decision.FOREGROUND.text;
                        else if(exceptions.notifications.contains(pkg))detail=Decision.NOTIFICATION.text;
                        else if(!manageable(c,pkg,now,FreezerSystemTargets.active(c)))
                            detail="Protected app, or the phone lock must be unlocked.";
                        else if(!backendAvailable(c,access,record.wasHidden))
                            detail="Couldn’t verify Freezer access for this app.";
                        else {
                            classification=ReviewState.ELIGIBLE;
                            detail="Ready to refreeze if still eligible at confirmation.";
                            eligible.put(pkg,raw);
                        }
                    }
                    rows.add(new Row(pkg,label(c,pkg,now),classification,detail));
                }
            }
        }
        String message=rows.isEmpty()?"No apps are waiting to be refrozen."
                :blocked!=null?blocked:"No apps were changed by this review.";
        return new Preview(rows,message,new UseOnceReviewGate(snapshot.revision,eligible,stale));
    }

    private static String label(Context c,String pkg,State state){
        if(state!=null)try {
            CharSequence label=state.info.applicationInfo.loadLabel(c.getPackageManager());
            if(label!=null&&label.length()!=0)return label.toString();
        }catch(RuntimeException unavailable){/* Package may have changed. */}
        return EnableRules.valid(c,pkg)?pkg:"Unavailable app";
    }
    private static boolean backendAvailable(Context c,ShizukuRecents access,boolean hidden){
        return hidden?DhizukuFreezer.ready(c):access!=null&&ShizukuEnable.allowed()
                ||AutoFreeze.rootFallback(c)||Ui.prefs(c).getBoolean(AppLaunch.ROOT_OPT_IN,false);
    }

    private static Outcome restore(Context c,BooleanSupplier current,Preview preview) throws InterruptedException{
        if(!current.getAsBoolean())return new Outcome(0,0,1,"Review or End session is no longer active.");
        Snapshot snapshot=snapshot(c);
        UseOnceReviewGate gate=preview==null?null:preview.gate;
        if(gate!=null&&!gate.isCurrent(snapshot.revision))
            return new Outcome(0,0,1,"The session changed. Review End session again.");
        Map<String,UseOnceRecord> candidates=new LinkedHashMap<>();
        int stale=0, previouslyProtected=preview==null?0:preview.deferred;
        for(Map.Entry<String,?> item:snapshot.ownership.entrySet()){
            String pkg=item.getKey();
            Object raw=item.getValue();
            UseOnceRecord record=UseOnceRecord.decode(raw);
            boolean permitted=gate==null||gate.mayFreeze(pkg,raw);
            boolean discardPermitted=permitted||gate.mayDiscard(pkg,raw);
            if(!discardPermitted)continue;
            State app=record!=null&&EnableRules.valid(c,pkg)?state(c,pkg):null;
            if(app==null||!app.matches(record)){dropIfUnchanged(c,pkg,raw);stale++;continue;}
            if(permitted)candidates.put(pkg,record);
        }
        if(candidates.isEmpty())return new Outcome(0,previouslyProtected,0,previouslyProtected>0
                ?"No reviewed apps can be refrozen. Protected apps were left alone."
                :stale>0?"No session-owned apps remain. Later app changes were left alone."
                :"No reviewed apps are waiting to be refrozen.");
        if(!current.getAsBoolean()||!AutoFreeze.safeState(c))
            return new Outcome(0,candidates.size()+previouslyProtected,0,"End session paused by a freeze protection. Try again when it clears.");
        int changed=0, deferred=previouslyProtected, failed=0;
        try(ShizukuRecents access=bind(c)){
            Set<String> foreground=foreground(c,access);
            if(foreground==null)
                return new Outcome(0,candidates.size()+previouslyProtected,0,"Couldn’t verify foreground apps. Check Shizuku or Usage Access.");
            AutoFreeze.ExceptionSnapshot exceptions=AutoFreeze.sessionExceptions(
                    c,candidates.keySet(),foreground,access,SystemClock.elapsedRealtime()+12000L,current);
            if(exceptions.error!=null)return new Outcome(0,candidates.size()+previouslyProtected,0,exceptions.error);
            foreground.addAll(exceptions.foreground);
            Set<String> protectedApps=FreezerSystemTargets.active(c);
            for(Map.Entry<String,UseOnceRecord> entry:candidates.entrySet()){
                String pkg=entry.getKey();UseOnceRecord record=entry.getValue();
                State app=state(c,pkg);
                if(app==null||!app.matches(record)){dropIfOwned(c,pkg,record);continue;}
                if(!current.getAsBoolean()||!AutoFreeze.safeState(c)
                        ||BluetoothRuleReceiver.protects(c,pkg)||foreground.contains(pkg)||exceptions.notifications.contains(pkg)
                        ||!manageable(c,pkg,app,protectedApps)){deferred++;continue;}
                try{ShortcutSearch.beforeManualFreeze(c,pkg);}
                catch(RuntimeException unavailable){/* Optional discovery must not block freezing. */}
                BooleanSupplier stillOwned=()->{
                    State latest=state(c,pkg);
                    return current.getAsBoolean()&&AutoFreeze.safeState(c)&&!BluetoothRuleReceiver.protects(c,pkg)
                            &&record.encode().equals(prefs(c).getAll().get(pkg))&&latest!=null
                            &&matchesBeforeRestore(latest,record)
                            &&manageable(c,pkg,latest,FreezerSystemTargets.active(c));
                };
                synchronized(BluetoothRuleReceiver.APP_CHANGE_LOCK){
                    if(BluetoothRuleReceiver.protects(c,pkg)){deferred++;continue;}
                    if(!change(c,access,pkg,true,record.wasHidden,stillOwned)){failed++;continue;}
                }
                State after=state(c,pkg);
                if(record.wasHidden?!DhizukuFreezer.owns(c,pkg):
                        after==null||!app.sameInstall(after)
                        ||after.enabled!=PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER){failed++;continue;}
                dropIfOwned(c,pkg,record);
                AutoFreeze.rememberChanged(c,pkg);
                changed++;
            }
        }
        String message=changed+" app(s) refrozen.";
        if(deferred>0)message+=" "+deferred+" protected; leave the app or clear the protection, then retry.";
        if(failed>0)message+=" "+failed+" couldn’t be refrozen. Check Freezer access and retry.";
        return new Outcome(changed,deferred,failed,message);
    }

    private static boolean matchesBeforeRestore(State current,UseOnceRecord record){
        if(!record.wasHidden)return current.matches(record);
        // Dhizuku stages its own ledger before applying hide, so inspect the
        // actual enabled state during this operation instead of that staged bit.
        return record.canRestore(current.info.applicationInfo.uid,current.info.firstInstallTime,
                current.info.lastUpdateTime,current.enabled,!current.info.applicationInfo.enabled
                        ||current.enabled>=PackageManager.COMPONENT_ENABLED_STATE_DISABLED);
    }
    private static ShizukuRecents bind(Context c) throws InterruptedException{
        if(!ShizukuEnable.allowed())return null;
        ShizukuRecents access=new ShizukuRecents(c,"use_once");
        boolean ready=false;
        try{ready=access.connected(35000);return ready?access:null;}
        finally{if(!ready)access.close();}
    }

    private static Set<String> foreground(Context c,ShizukuRecents access) throws InterruptedException{
        Map<String,Integer> tasks=access==null?null:access.read(0);
        if(tasks==null&&RecentTaskSnapshot.rootAllowed(c))tasks=RecentTaskSnapshot.readRoot();
        if(tasks==null)return AutoFreeze.recentForeground(c,System.currentTimeMillis());
        Set<String> out=new HashSet<>();
        for(Map.Entry<String,Integer> app:tasks.entrySet())
            if(app.getValue()==RecentTaskState.FOREGROUND)out.add(app.getKey());
        return out;
    }

    private static boolean change(Context c,ShizukuRecents access,String pkg,boolean freeze,boolean hidden,
                                  BooleanSupplier current) throws InterruptedException{
        AccessibilityKeepAlive.Freeze keep=hidden?null:AccessibilityKeepAlive.beforeFreeze(c,pkg,freeze);
        boolean confirmed=false;
        try{return confirmed=changeRaw(c,access,pkg,freeze,hidden,current);}
        finally{AccessibilityKeepAlive.afterChange(c,pkg,keep,freeze,confirmed);}
    }
    private static boolean changeRaw(Context c,ShizukuRecents access,String pkg,boolean freeze,boolean hidden,
                                  BooleanSupplier current) throws InterruptedException{
        if(!current.getAsBoolean()||freeze&&EnableCommand.providerProtected(pkg))return false;
        if(hidden)return DhizukuFreezer.change(c,pkg,pkg,freeze,current);
        boolean root=AutoFreeze.rootFallback(c)||Ui.prefs(c).getBoolean(AppLaunch.ROOT_OPT_IN,false);
        if(AutoFreeze.provider(c)!=AutoFreeze.Provider.ROOT&&access!=null){
            PackageChangePolicy.Result first=access.setFrozenDetailed(pkg,freeze,0,current);
            if(!first.permitsFallback())return first.confirmed();
        }
        if(root&&current.getAsBoolean()){
            PackageChangePolicy.Result local=PackageMutation.perform(c,pkg,freeze,current,()->PackageMutation.run(freeze
                    ?EnableCommand.freezePackage(pkg,android.os.Process.myUid())
                    :EnableCommand.forPackage(pkg,android.os.Process.myUid()),2000));
            if(!local.permitsFallback())return local.confirmed();
        }
        return AutoFreeze.provider(c)==AutoFreeze.Provider.ROOT&&access!=null&&current.getAsBoolean()
                &&access.setFrozenDetailed(pkg,freeze,0,current).confirmed();
    }
}
