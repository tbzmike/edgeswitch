package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Authentication only: no Freezer screen, progress dialog or review list. */
public final class FreezerQuickActivity extends Activity {
    private static final AtomicBoolean ACTIVE = new AtomicBoolean();
    private static final String SINGLE="za.co.edgeswitch.sidebar.action.FREEZE_APP";
    private static final String SINGLE_PACKAGE="freeze_package";
    private final FreezerDeviceAuth auth = new FreezerDeviceAuth(this);
    private boolean ownsAttempt;

    static Intent intent(Context context,FreezerBulkAction action) {
        return new Intent(context,FreezerQuickActivity.class).setAction(action.action())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    static Intent singleIntent(Context c,String pkg) {
        return new Intent(c,FreezerQuickActivity.class).setAction(SINGLE)
                .putExtra(SINGLE_PACKAGE,pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** Never offer the action for stale, frozen or protected packages. Includes active
     * third-party launchers, keyboards and device admins, not just system apps. */
    static ApplicationInfo singleTarget(Context c,String pkg) {
        ApplicationInfo target=singleSafeTarget(c,pkg);
        return target!=null&&!SearchAction.frozen(c,pkg)?target:null;
    }

    private static ApplicationInfo singleSafeTarget(Context c,String pkg) {
        // The freezer provider must remain reachable to thaw the user's apps.
        if(!RecentDismissPolicy.validPackage(pkg)||EnableCommand.providerProtected(pkg))return null;
        try {
            PackageInfo p=c.getPackageManager().getPackageInfo(pkg,AppLaunch.MATCH_INACTIVE);
            ApplicationInfo a=p.applicationInfo;
            if(a==null||!AutoFreeze.manageable(c,a)
                    ||FreezerSystemTargets.protectedPackage(a,FreezerSystemTargets.apex(p),FreezerSystemTargets.active(c)))return null;
            return a;
        } catch(PackageManager.NameNotFoundException|RuntimeException unavailable){return null;}
    }

    // A normal app is changed directly from its menu without opening any Activity.
    // System apps enter the private auth-only shortcut first. Neither changes the
    // selected Auto Freeze list, records a bulk undo, or asks for a second tap.
    static void freezeOne(Context c,String pkg,boolean systemAuthorized,Consumer<Boolean> done) {
        Context app=c.getApplicationContext();
        ApplicationInfo target=singleTarget(app,pkg);
        if(target==null||AutoFreeze.system(target)!=systemAuthorized
                ||systemAuthorized&&!FreezerSystemTargets.unlocked(app)){
            AccessibilityKeepAlive.recordFreeze(app,pkg,true,"Manual freeze unavailable: protected/disabled/missing package or system authentication required.");
            message(app,"This app cannot be frozen.");done.accept(false);return;
        }
        if(!FreezeBatchUndo.acquire()){
            AccessibilityKeepAlive.recordFreeze(app,pkg,true,"Manual freeze deferred: another Freezer batch is running.");
            message(app,"Another Freezer batch is running.");done.accept(false);return;
        }
        java.util.function.BooleanSupplier allowed=()->{
            if(Thread.currentThread().isInterrupted()||!ManualData.interactive(app))return false;
            KeyguardManager lock=app.getSystemService(KeyguardManager.class);
            if(lock==null||lock.isDeviceLocked())return false;
            // Do not treat Dhizuku's in-flight ownership ledger as an unsafe
            // target: it records the package before asking Android to hide it.
            ApplicationInfo a=singleSafeTarget(app,pkg);
            return a!=null&&AutoFreeze.system(a)==systemAuthorized
                    &&(!systemAuthorized||FreezerSystemTargets.unlocked(app));
        };
        try {
            new Thread(()->{
                boolean success=false;
                try(ShizukuRecents access=AutoFreeze.provider(app)==AutoFreeze.Provider.SHIZUKU
                        ?ShizukuRecents.forFreezer(app,"singlefreeze"):null){
                    if(access!=null)access.connected(35000);
                    if(allowed.getAsBoolean())
                        success=AutoFreeze.manualQuickFreeze(app,pkg,systemAuthorized,access,allowed);
                    else AccessibilityKeepAlive.recordFreeze(app,pkg,true,"Manual freeze canceled or package no longer safe/authorized.");
                }catch(InterruptedException canceled){Thread.currentThread().interrupt();}
                catch(RuntimeException unavailable){/* Report only confirmed changes. */}
                finally{FreezeBatchUndo.release();}
                final boolean changed=success;
                new Handler(Looper.getMainLooper()).post(()->{
                    message(app,changed?"App frozen.":"Could not freeze app. Check the provider in Auto Freeze settings.");
                    done.accept(changed);
                });
            },"EdgeSwitch single app freeze").start();
        }catch(RuntimeException unavailable){
            FreezeBatchUndo.release();
            message(app,"Could not start Freezer.");done.accept(false);
        }
    }

    private void authenticateSingle(Bundle state) {
        String pkg=getIntent().getStringExtra(SINGLE_PACKAGE);
        ApplicationInfo a=singleTarget(this,pkg);
        if(state!=null||a==null||!AutoFreeze.system(a)||!ACTIVE.compareAndSet(false,true)){finish();return;}
        ownsAttempt=true;
        KeyguardManager lock=getSystemService(KeyguardManager.class);
        if(lock==null||!lock.isDeviceSecure()){
            message(this,"Set a phone screen lock before freezing a system app.");finish();return;
        }
        auth.start("Unlock to freeze "+a.loadLabel(getPackageManager()),ok->{
            if(ok&&canProceed(this,lock,true))freezeOne(this,pkg,true,changed->{});
            finish();
        });
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if(SINGLE.equals(getIntent().getAction())){authenticateSingle(state);return;}
        FreezerBulkAction action=FreezerBulkAction.fromAction(getIntent().getAction());
        if(state!=null || action==null || !ACTIVE.compareAndSet(false,true)){finish();return;}
        ownsAttempt=true;
        if(action==FreezerBulkAction.UNDO){
            if(!FreezeControls.undoEnabled(this)){message(this,"Undo Freeze All is off in Freeze controls.");finish();return;}
            startActivity(AutoFreezeActivity.bulkIntent(this,action));
            finish();
            return;
        }
        final Context app=getApplicationContext();
        Set<String> selected=action.freeze?AutoFreeze.scheduled(app):AutoFreeze.selected(app);
        if(selected.isEmpty()) {
            message(app,"Select apps in Freezer first.");finish();return;
        }
        KeyguardManager lock=getSystemService(KeyguardManager.class);
        if(lock==null||lock.isDeviceLocked()||!ManualData.interactive(app)){
            message(app,"Unlock your phone before using Freezer.");finish();return;
        }
        boolean entryLocked=AutoFreezeActivity.entryLocked(app);
        boolean hasSystemTargets=action.freeze&&!java.util.Collections.disjoint(selected,AutoFreeze.selected(app,true));
        // A user's explicit Freezer entry setting governs the ordinary quick
        // bulk action. Independently protected system mutations always require
        // native credentials, even when ordinary entry locking is off.
        if(entryLocked||hasSystemTargets&&lock.isDeviceSecure()){
            if(!lock.isDeviceSecure()){
                message(app,"Set a phone screen lock before using this shortcut.");finish();return;
            }
            auth.start(action.freeze?"Freeze selected apps":"Defrost selected apps",ok->{
                if(ok&&canProceed(app,lock,true))startBatch(app,lock,selected,action,true);
                finish();
            });
            return;
        }
        // No credential prompt, settings Activity or permission request when
        // entry lock is off. A mixed batch without a configured credential may
        // freeze its selected user apps; system rows are reported skipped.
        if(canProceed(app,lock,false))startBatch(app,lock,selected,action,false);
        finish();
    }

    private void startBatch(Context app,KeyguardManager lock,Set<String> selected,
                            FreezerBulkAction action,boolean authenticated){
        try {
            new Thread(()->apply(app,lock,selected,action,authenticated),"EdgeSwitch quick Freezer").start();
            ownsAttempt=false; // The worker owns the one-at-a-time gate after handoff.
        }catch(RuntimeException unavailable){message(app,"Could not start Freezer.");}
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        auth.result(request,result);
    }

    @Override protected void onDestroy() {
        auth.destroy();
        if(ownsAttempt)ACTIVE.set(false);
        super.onDestroy();
    }

    private static boolean canProceed(Context app,KeyguardManager lock,boolean authenticated) {
        // Recheck the setting for every target; enabling entry lock or
        // turning off the screen must stop an unauthenticated in-flight batch.
        return !Thread.currentThread().isInterrupted() && ManualData.interactive(app)
                && lock!=null && !lock.isDeviceLocked()
                && (authenticated?lock.isDeviceSecure():!AutoFreezeActivity.entryLocked(app));
    }

    private static void apply(Context app,KeyguardManager lock,Set<String> selected,
                              FreezerBulkAction action,boolean authenticated) {
        if(!FreezeBatchUndo.acquire()){
            ACTIVE.set(false);
            new Handler(Looper.getMainLooper()).post(()->message(app,"Another Freezer batch is running."));
            return;
        }
        if(action.freeze){
            FreezeBatchUndo.Result report;
            java.util.LinkedHashMap<String,String> targets=new java.util.LinkedHashMap<>();
            for(String pkg:selected)targets.put(pkg,pkg);
            try(ShizukuRecents access=ShizukuRecents.forFreezer(app,"bulk")){
                report=FreezeBatchUndo.freeze(app,targets,access,()->canProceed(app,lock,authenticated),true,authenticated,checked->{});
            } catch(InterruptedException cancelled){
                Thread.currentThread().interrupt();
                report=new FreezeBatchUndo.Result();report.skipped=targets.size();
            } finally { FreezeBatchUndo.release(); ACTIVE.set(false); }
            final FreezeBatchUndo.Result result=report;
            new Handler(Looper.getMainLooper()).post(()->message(app,"Frozen: "+result.frozen
                    +(result.failed+result.skipped>0?" · Review the last Freeze All report in Freezer.":"")
                    +(result.frozen>0&&FreezeControls.showUndoAfterBatch(app)?" · Search Undo Freeze All to restore.":"")));
            return;
        }
        int done=0,failed=0,skipped=0;
        boolean available=false;
        long end=SystemClock.elapsedRealtime()+AutoFreezePolicy.manualBudgetMs(selected.size());
        try(ShizukuRecents access=ShizukuRecents.forFreezer(app,"bulk")) {
            available=AutoFreeze.provider(app)==AutoFreeze.Provider.SHIZUKU
                    ?(access!=null&&access.connected(35_000))||AutoFreeze.rootFallback(app)
                    :AutoFreeze.available(app);
            if(!java.util.Collections.disjoint(selected,DhizukuFreezer.owned(app)))
                available|=DhizukuFreezer.ready(app);
            if(available)for(String pkg:selected) {
                if(!canProceed(app,lock,authenticated)||SystemClock.elapsedRealtime()>=end)break;
                if(!AutoFreeze.isSelected(app,pkg)){
                    skipped++;
                    continue;
                }
                boolean changed=AutoFreeze.manual(app,pkg,false,false,access,()->canProceed(app,lock,authenticated));
                if(changed)done++;else failed++;
            }
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
        catch(RuntimeException unavailable){/* Return only verified changes below. */}
        finally {FreezeBatchUndo.release();ACTIVE.set(false);}
        final int remaining=selected.size()-done-failed-skipped;
        final String result;
        if(!available) {
            result="No apps changed. Check the provider in Auto Freeze settings.";
        } else {
            result="Defrosted: "+done
                    +(failed>0?" · Could not confirm: "+failed:"")
                    +(remaining+skipped>0?" · Skipped: "+(remaining+skipped):"");
        }
        new Handler(Looper.getMainLooper()).post(()->message(app,result));
    }

    private static void message(Context context,String text) {
        Toast.makeText(context,text,Toast.LENGTH_SHORT).show();
    }
}
