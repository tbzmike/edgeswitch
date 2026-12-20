package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/** Authentication only: no Freezer screen, progress dialog or review list. */
public final class FreezerQuickActivity extends Activity {
    private static final AtomicBoolean ACTIVE = new AtomicBoolean();
    private final FreezerDeviceAuth auth = new FreezerDeviceAuth(this);
    private boolean ownsAttempt;

    static Intent intent(Context context,FreezerBulkAction action) {
        return new Intent(context,FreezerQuickActivity.class).setAction(action.action())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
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
        int limit=action.freeze?2*AutoFreeze.LIMIT:AutoFreeze.LIMIT;
        if(selected.isEmpty() || selected.size()>limit) {
            message(app,"Select apps in Freezer first.");finish();return;
        }
        KeyguardManager lock=getSystemService(KeyguardManager.class);
        if(lock==null || !lock.isDeviceSecure()) {
            message(app,"Set a phone screen lock before using this shortcut.");finish();return;
        }
        auth.start(action.freeze?"Freeze selected apps":"Defrost selected apps",ok->{
            if(ok && canProceed(app,lock)) {
                try {
                    new Thread(()->apply(app,lock,selected,action),"EdgeSwitch quick Freezer").start();
                    // The worker owns the one-at-a-time gate after successful handoff.
                    ownsAttempt=false;
                } catch(RuntimeException unavailable) {
                    message(app,"Could not start Freezer.");
                }
            }
            finish();
        });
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

    private static boolean canProceed(Context app,KeyguardManager lock) {
        return !Thread.currentThread().isInterrupted() && ManualData.interactive(app)
                && lock.isDeviceSecure() && !lock.isDeviceLocked();
    }

    private static void apply(Context app,KeyguardManager lock,Set<String> selected,
                              FreezerBulkAction action) {
        if(!FreezeBatchUndo.acquire()){
            ACTIVE.set(false);
            new Handler(Looper.getMainLooper()).post(()->message(app,"Another Freezer batch is running."));
            return;
        }
        if(action.freeze){
            final FreezeBatchUndo.Result report;
            java.util.LinkedHashMap<String,String> targets=new java.util.LinkedHashMap<>();
            for(String pkg:selected)targets.put(pkg,pkg);
            try(ShizukuRecents access=ShizukuEnable.allowed()?new ShizukuRecents(app,"bulk"):null){
                report=FreezeBatchUndo.freeze(app,targets,access,()->canProceed(app,lock),true,checked->{});
            } finally { FreezeBatchUndo.release(); ACTIVE.set(false); }
            new Handler(Looper.getMainLooper()).post(()->message(app,"Frozen: "+report.frozen
                    +(report.failed+report.skipped>0?" · Review the last Freeze All report in Freezer.":"")
                    +(report.frozen>0&&FreezeControls.showUndoAfterBatch(app)?" · Search Undo Freeze All to restore.":"")));
            return;
        }
        int done=0,failed=0,skipped=0;
        boolean available=false;
        long end=SystemClock.elapsedRealtime()+45_000L;
        try(ShizukuRecents access=ShizukuEnable.allowed()?new ShizukuRecents(app,"bulk"):null) {
            available=AutoFreeze.provider(app)==AutoFreeze.Provider.SHIZUKU
                    ?(access!=null&&access.connected(35_000))||AutoFreeze.rootFallback(app)
                    :AutoFreeze.available(app);
            if(!java.util.Collections.disjoint(selected,DhizukuFreezer.owned(app)))
                available|=DhizukuFreezer.ready(app);
            if(available)for(String pkg:selected) {
                if(!canProceed(app,lock)||SystemClock.elapsedRealtime()>=end)break;
                if(!AutoFreeze.isSelected(app,pkg)){
                    skipped++;
                    continue;
                }
                boolean changed=AutoFreeze.manual(app,pkg,false,false,access,()->canProceed(app,lock));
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
