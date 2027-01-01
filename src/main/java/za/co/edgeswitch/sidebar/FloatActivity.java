package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

import fr.neamar.kiss.freeform.EdgeWindowRoot;
import fr.neamar.kiss.freeform.FreeformOverlayService;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Private entry point for user-selected window actions. */
public final class FloatActivity extends Activity {
    private static final String TARGET = "float_target";
    private static final String ACTION_TOKEN = "float_action_token";
    static final String MODE = "float_mode";
    static final int NORMAL = 0, FLOATING = 1, MINIATURE = 2;
    private static final AtomicBoolean LAUNCHING = new AtomicBoolean();
    private AlertDialog prompt;
    private static final AtomicReference<ActionLaunch> PENDING_ACTION=new AtomicReference<>();

    private static final class ActionLaunch {
        final String token=java.util.UUID.randomUUID().toString();
        final String key,pkg;
        final SearchAction route;
        final Intent exact;
        final int mode;
        ActionLaunch(String key,String pkg,SearchAction route,Intent exact,int mode) {
            this.key=key; this.pkg=pkg; this.route=route; this.exact=exact; this.mode=mode;
        }
        boolean launch(Activity activity) {
            if(route!=null&&route.contact&&!ContactSearch.allowed(activity)) return false;
            if(exact==null) return route!=null&&route.isHosted()&&route.open(activity);
            Intent verified=route==null?SearchAction.explicitForWindow(activity,exact,pkg,null):route.windowIntent(activity);
            if(verified==null||!exact.getComponent().equals(verified.getComponent())) return false;
            activity.startActivity(verified);
            return true;
        }
    }

    static boolean supported(Context context) {
        if (Build.VERSION.SDK_INT < 35) return false;
        return context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)
                || Settings.Global.getInt(context.getContentResolver(), "enable_freeform_support", 0) == 1;
    }

    static boolean manages(ComponentName target) {
        return FreeformOverlayService.manages(target);
    }

    static boolean hasWindows(Context context) {
        return supported(context) && FreeformOverlayService.hasManaged(context);
    }

    static void resumeWindows(Context context) {
        if (hasWindows(context) && EdgeWindowRoot.restoreConsent(context))
            FreeformOverlayService.resumeIfNeeded(context);
    }

    static void recoverWindows(Context context) {
        if (hasWindows(context) && EdgeWindowRoot.restoreConsent(context))
            FreeformOverlayService.restoreAndStop(context);
    }

    static Intent intent(Context context, ComponentName app, int mode) {
        return new Intent(context, FloatActivity.class).putExtra(TARGET, app.flattenToString())
                .putExtra(MODE, mode).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    static Intent actionIntent(Context c,SearchAction route,Intent settings,String key,int mode) {
        Intent exact=route==null?(settings==null?null:SearchAction.explicitForWindow(c,settings,null,null))
                :route.windowIntent(c);
        String pkg=exact==null?(route!=null&&route.isHosted()?route.packageName:null):exact.getComponent().getPackageName();
        if(pkg==null||pkg.equals(c.getPackageName())||mode==NORMAL) return null;
        ActionLaunch request=new ActionLaunch(key,pkg,route,exact,mode);
        PENDING_ACTION.set(request);
        return new Intent(c,FloatActivity.class).putExtra(ACTION_TOKEN,request.token)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        String token=getIntent().getStringExtra(ACTION_TOKEN);
        if(token!=null) {
            ActionLaunch action=PENDING_ACTION.get();
            if(saved!=null||action==null||!action.token.equals(token)||
                    !PENDING_ACTION.compareAndSet(action,null)||!supported(this)) { finish(); return; }
            if(AppLockController.suppressPreview(this,action.pkg)||EdgeWindowRoot.restoreConsent(this)) runAction(action);
            else {
                prompt=new AlertDialog.Builder(this)
                        .setTitle(action.mode==MINIATURE?"Open as a live miniature?":"Open in a floating window?")
                        .setMessage("Allow root to move the selected action’s Android task. The action itself opens with EdgeSwitch’s normal permissions.")
                        .setPositiveButton("Continue with root",(dialog,which)->{
                            EdgeWindowRoot.saveConsent(this);
                            runAction(action);
                        }).setNegativeButton("Cancel",(dialog,which)->finish())
                        .setOnCancelListener(dialog->finish()).show();
            }
            return;
        }
        String target = getIntent().getStringExtra(TARGET);
        ComponentName name = target == null ? null : ComponentName.unflattenFromString(target);
        int mode = getIntent().getIntExtra(MODE, FLOATING);
        if (saved != null || name == null || getPackageName().equals(name.getPackageName())
                || mode < NORMAL || mode > MINIATURE || !supported(this)) {
            finish();
            return;
        }
        Intent app = AppLaunch.enabledIntent(getPackageManager(), name);
        if (app == null || !name.equals(app.getComponent())) {
            notice("This app’s launcher screen is no longer available.");
            finish();
            return;
        }
        if (AppLockController.suppressPreview(this,name.getPackageName())||EdgeWindowRoot.restoreConsent(this)) run(name, mode);
        else if (mode == NORMAL) {
            // Ordinary launches do not prompt for or acquire root.
            openNormally(name);
        } else {
            prompt = new AlertDialog.Builder(this)
                    .setTitle(mode == MINIATURE ? "Open as a live miniature?" : "Open in a floating window?")
                    .setMessage("EdgeSwitch needs root access to move the selected app’s existing Android task between floating, miniature and fullscreen views.")
                    .setPositiveButton("Continue with root", (dialog, which) -> {
                        EdgeWindowRoot.saveConsent(this);
                        run(name, mode);
                    })
                    .setNegativeButton("Cancel", (dialog, which) -> finish())
                    .setOnCancelListener(dialog -> finish()).show();
        }
    }

    private void runAction(ActionLaunch request) {
        if(AppLockController.suppressPreview(this,request.pkg)){
            AppLockController.noticeWindow(this);
            String klass=request.exact==null?null:request.exact.getComponent().getClassName();
            if(AppLockController.intercept(this,request.pkg,klass,()->runAction(request),this::finish))return;
            try{if(request.launch(this))AppLaunch.remember(this,request.key,request.pkg);}
            catch(RuntimeException unavailable){notice("Could not open this protected action.");}
            finish();return;
        }
        KeyguardManager locked=getSystemService(KeyguardManager.class);
        if(locked!=null&&locked.isKeyguardLocked()){finish();return;}
        if(!LAUNCHING.compareAndSet(false,true)){notice("Another floating launch is in progress.");finish();return;}
        if(!FreeformOverlayService.prepare(this)){
            LAUNCHING.set(false); notice(getString(R.string.freeform_control_failed)); finish(); return;
        }
        Context app=getApplicationContext();
        new Thread(()->{
            int status;
            try {
                status=FreeformOverlayService.openManagedAction(app,request.pkg,request.mode==MINIATURE,()->{
                    FutureTask<Boolean> open=new FutureTask<>(()->{
                        if(isFinishing()||isDestroyed()||!request.launch(this))return false;
                        AppLaunch.remember(app,request.key,request.pkg);
                        return true;
                    });
                    runOnUiThread(open);
                    try { return open.get(6,TimeUnit.SECONDS); }
                    catch(InterruptedException interrupted){open.cancel(false);Thread.currentThread().interrupt();return false;}
                    catch(Exception failed){open.cancel(false);return false;}
                });
            }finally{LAUNCHING.set(false);}
            final int result=status;
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                if(result==FreeformOverlayService.OPEN_UNVERIFIED)
                    notice("Opened the action, but Android didn’t verify a floating window for it.");
                else if(result!=FreeformOverlayService.OPEN_VERIFIED)
                    notice("Could not open this action in a window.");
                finish();
            });
        },"EdgeSwitch exact action window").start();
    }

    private void run(ComponentName name, int mode) {
        if(AppLockController.suppressPreview(this,name.getPackageName())){
            if(mode!=NORMAL)AppLockController.noticeWindow(this);
            if(AppLockController.intercept(this,name.getPackageName(),name.getClassName(),()->run(name,NORMAL),this::finish))return;
            if(!FreeformOverlayService.manages(name)){openNormally(name);return;}
            mode=NORMAL;
        }
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        if (keyguard != null && keyguard.isKeyguardLocked()) {
            finish();
            return;
        }
        if (!LAUNCHING.compareAndSet(false, true)) {
            notice("Another floating launch is in progress.");
            finish();
            return;
        }
        if (mode != NORMAL && !FreeformOverlayService.prepare(this)) {
            LAUNCHING.set(false);
            notice(getString(R.string.freeform_control_failed));
            finish();
            return;
        }
        if (mode == NORMAL) FreeformOverlayService.resumeIfNeeded(this);
        Context app = getApplicationContext();
        final int launchMode=mode;
        new Thread(() -> {
            int result;
            try {
                result = launchMode == NORMAL ? FreeformOverlayService.launcherSelected(app, name)
                        : FreeformOverlayService.openManaged(app, name, launchMode == MINIATURE);
                if (result == FreeformOverlayService.OPEN_VERIFIED) AppLaunch.remember(app, name);
            } catch (RuntimeException failure) {
                result = launchMode == NORMAL ? -1 : FreeformOverlayService.OPEN_FAILED;
            } finally {
                LAUNCHING.set(false);
            }
            final int status = result;
            runOnUiThread(() -> complete(name, launchMode, status));
        }, "EdgeSwitch window launch").start();
    }

    private void complete(ComponentName name, int mode, int status) {
        if (isFinishing() || isDestroyed()) return;
        if (mode == NORMAL) {
            if (status == 0) {openNormally(name);return;}
            else if (status < 0) notice(getString(R.string.freeform_operation_unverified));
        } else if (status != FreeformOverlayService.OPEN_VERIFIED) {
            int message = status == FreeformOverlayService.OPEN_AMBIGUOUS ? R.string.freeform_ambiguous
                    : status == FreeformOverlayService.OPEN_UNVERIFIED ? R.string.freeform_operation_unverified
                    : R.string.freeform_failed;
            notice(getString(message));
        }
        finish();
    }

    private void openNormally(ComponentName name) {
        try {
            Intent normal = AppLaunch.enabledIntent(getPackageManager(), name);
            if (normal != null) {
                ComponentName target=normal.getComponent();
                if(AppLockController.intercept(this,target.getPackageName(),target.getClassName(),()->openNormally(target),this::finish))return;
                startActivity(normal);
                AppLaunch.remember(this, target);
            }
        } catch (RuntimeException blocked) {
            notice("Android could not open this app.");
        }
        finish();
    }

    private void notice(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }

    @Override public void onDestroy() {
        if (prompt != null) prompt.dismiss();
        super.onDestroy();
    }
}
