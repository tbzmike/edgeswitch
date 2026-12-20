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

/** An explicit, local session. Package operations happen only on its two user actions. */
final class UseOnceSession {
    private static final String PREFS="use_once_session";
    private static final int LIMIT=32;
    private static final AtomicBoolean BUSY=new AtomicBoolean();
    private UseOnceSession(){}

    interface Result { void finished(Outcome outcome); }
    static final class Outcome {
        final int changed,deferred,failed;
        final String message;
        Outcome(int changed,int deferred,int failed,String message){
            this.changed=changed;this.deferred=deferred;this.failed=failed;this.message=message;
        }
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
        if(pkg!=null&&prefs(c).contains(pkg))prefs(c).edit().remove(pkg).commit();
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
        return prefs(c).edit().putString(pkg,record.encode()).commit();
    }
    private static synchronized void dropIfOwned(Context c,String pkg,UseOnceRecord record){
        if(record.encode().equals(prefs(c).getAll().get(pkg)))prefs(c).edit().remove(pkg).commit();
    }

    static boolean begin(Context c,String owner,BooleanSupplier active,Result done) {
        if(!EnableRules.valid(c,owner))return false;
        return start(c,active,done,(app,current)->prepare(app,owner,current));
    }
    static boolean end(Context c,BooleanSupplier active,Result done) {
        return start(c,active,done,UseOnceSession::restore);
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

    private static Outcome restore(Context c,BooleanSupplier current) throws InterruptedException{
        Map<String,UseOnceRecord> candidates=new LinkedHashMap<>();
        int stale=0;
        for(Map.Entry<String,?> item:prefs(c).getAll().entrySet()){
            String pkg=item.getKey();
            UseOnceRecord record=UseOnceRecord.decode(item.getValue());
            if(record==null||!EnableRules.valid(c,pkg)){changedElsewhere(c,pkg);continue;}
            State app=state(c,pkg);
            if(app==null||!app.matches(record)){dropIfOwned(c,pkg,record);stale++;continue;}
            candidates.put(pkg,record);
        }
        if(candidates.isEmpty())return new Outcome(0,0,0,stale>0
                ?"No session-owned apps remain. Later app changes were left alone."
                :"No apps are waiting to be refrozen.");
        if(!current.getAsBoolean()||!AutoFreeze.safeState(c))
            return new Outcome(0,candidates.size(),0,"End session paused by a freeze protection. Try again when it clears.");
        int changed=0, deferred=0, failed=0;
        try(ShizukuRecents access=bind(c)){
            Set<String> foreground=foreground(c,access);
            if(foreground==null)
                return new Outcome(0,candidates.size(),0,"Couldn’t verify foreground apps. Check Shizuku or Usage Access.");
            AutoFreeze.ExceptionSnapshot exceptions=AutoFreeze.sessionExceptions(
                    c,candidates.keySet(),foreground,access,SystemClock.elapsedRealtime()+12000L,current);
            if(exceptions.error!=null)return new Outcome(0,candidates.size(),0,exceptions.error);
            foreground.addAll(exceptions.foreground);
            Set<String> protectedApps=FreezerSystemTargets.active(c);
            for(Map.Entry<String,UseOnceRecord> entry:candidates.entrySet()){
                String pkg=entry.getKey();UseOnceRecord record=entry.getValue();
                State app=state(c,pkg);
                if(app==null||!app.matches(record)){dropIfOwned(c,pkg,record);continue;}
                if(!current.getAsBoolean()||!AutoFreeze.safeState(c)
                        ||foreground.contains(pkg)||exceptions.notifications.contains(pkg)
                        ||!manageable(c,pkg,app,protectedApps)){deferred++;continue;}
                try{ShortcutSearch.beforeManualFreeze(c,pkg);}
                catch(RuntimeException unavailable){/* Optional discovery must not block freezing. */}
                BooleanSupplier stillOwned=()->{
                    State latest=state(c,pkg);
                    return current.getAsBoolean()&&AutoFreeze.safeState(c)
                            &&record.encode().equals(prefs(c).getAll().get(pkg))&&latest!=null
                            &&matchesBeforeRestore(latest,record)
                            &&manageable(c,pkg,latest,FreezerSystemTargets.active(c));
                };
                if(!change(c,access,pkg,true,record.wasHidden,stillOwned)){failed++;continue;}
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
        if(!current.getAsBoolean())return false;
        if(hidden)return DhizukuFreezer.change(c,pkg,pkg,freeze,current);
        boolean root=AutoFreeze.rootFallback(c)||Ui.prefs(c).getBoolean(AppLaunch.ROOT_OPT_IN,false);
        if(AutoFreeze.provider(c)!=AutoFreeze.Provider.ROOT&&access!=null
                &&access.setFrozen(pkg,freeze,0))return true;
        if(root&&current.getAsBoolean()&&AutoFreeze.runCommand(freeze
                ?EnableCommand.freezePackage(pkg,android.os.Process.myUid())
                :EnableCommand.forPackage(pkg,android.os.Process.myUid()),false))return true;
        return AutoFreeze.provider(c)==AutoFreeze.Provider.ROOT&&access!=null&&current.getAsBoolean()
                &&access.setFrozen(pkg,freeze,0);
    }
}
