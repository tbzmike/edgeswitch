package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

/** EdgeSwitch-owned launch preflight and conservative content redaction.
 * No passwords, biometric material, screen content or launch payloads are persisted.
 * A continuation is a one-shot in-process capability, not an exported intent. */
public final class AppLockController {
    private static final long EXPIRY_MS=90000;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ThreadLocal<String> DISPATCHING=new ThreadLocal<>();
    private static Request pending;
    private static final Runnable EXPIRY=()->{
        if(pending!=null)complete(pending,false);
    };
    private AppLockController(){}

    public static boolean suppressPreview(Context c,String pkg) {
        return AppLockConfig.protectedPackage(c,pkg);
    }
    public static boolean suppressNotification(Context c,String pkg) {
        return AppLockConfig.hideNotifications(c)&&suppressPreview(c,pkg);
    }
    public static void observe(Context c,SharedPreferences.OnSharedPreferenceChangeListener listener) {
        AppLockConfig.prefs(c).registerOnSharedPreferenceChangeListener(listener);
    }
    public static void forget(Context c,SharedPreferences.OnSharedPreferenceChangeListener listener) {
        AppLockConfig.prefs(c).unregisterOnSharedPreferenceChangeListener(listener);
    }
    /** Only used to determine whether an already known target needs preflight. */
    static String componentClass(Context c,SearchAction action) {
        if(action==null)return null;
        Intent intent=action.publicIntent();
        if(intent==null&&action.shortcutId()!=null&&!action.savedPin
                &&("public".equals(action.publisherSource)||"pulse-provider".equals(action.publisherSource))){
            // Saved public metadata is represented as a hosted action after reload.
            // Only preflight a revalidated explicit route when normal open() cannot
            // take a dynamic/pinned LauncherApps route of unknown component identity.
            try{
                android.content.pm.LauncherApps apps=c.getSystemService(android.content.pm.LauncherApps.class);
                if(PulseLinks.publishedId(action.packageName,action.shortcutId())||apps==null||!apps.hasShortcutHostPermission())
                    intent=action.windowIntent(c);
            }catch(RuntimeException unavailable){return null;}
        }
        ComponentName name=intent==null?null:intent.getComponent();
        return name!=null&&name.getPackageName().equals(action.packageName)?name.getClassName():null;
    }
    public static void noticeWindow(Context c) {
        Toast.makeText(c,"App Lock cannot reliably protect this app in a separate or split display. Open it fullscreen. Unprotected apps can still use windows.",Toast.LENGTH_LONG).show();
    }
    static final class Request {
        final Context owner;
        final String token=java.util.UUID.randomUUID().toString(),pkg,activity,key;
        final long deadline=SystemClock.elapsedRealtime()+EXPIRY_MS;
        final Runnable continuation,cancel;
        Request(Context owner,String pkg,String activity,String key,Runnable continuation,Runnable cancel) {
            this.owner=owner;this.pkg=pkg;this.activity=activity;this.key=key;this.continuation=continuation;this.cancel=cancel;
        }
        boolean ownerAlive() {
            return !(owner instanceof Activity)||(!((Activity)owner).isFinishing()&&!((Activity)owner).isDestroyed());
        }
        boolean live() {return SystemClock.elapsedRealtime()<=deadline&&ownerAlive();}
    }
    /** True means a lock screen owns this dispatch (or it was safely denied). False means launch normally.
     * Unknown Advanced targets are checked by the foreground service, not blocked as whole-app rules. */
    public static boolean intercept(Context c,String pkg,String activity,Runnable continuation) {
        return intercept(c,pkg,activity,continuation,()->{});
    }
    public static boolean intercept(Context c,String pkg,String activity,Runnable continuation,Runnable cancel) {
        // This launch gate cannot alter authentication-protected App Lock settings.
        // EdgeSwitch's own settings have their independent native authentication.
        if(pkg==null||pkg.equals(c.getPackageName())||AppLockControls.suspended(c))return false;
        String key=AppLockConfig.match(c,pkg,activity);
        if(key==null||key.equals(DISPATCHING.get()))return false;
        if(Looper.myLooper()!=Looper.getMainLooper()||!AppLockService.ready(c)
                ||!AppLockConfig.secure(c)||AppLockConfig.locked(c)||!ManualData.interactive(c)) {
            AppLockControls.record(c,pkg,"unavailable");
            Toast.makeText(c,"App Lock is unavailable. Check screen lock and App Lock protection diagnostics.",Toast.LENGTH_LONG).show();
            cancel.run();return true;
        }
        if(AppLockService.hasActiveGrant(key)||AppLockTrust.trusted(c))return false;
        if(pending!=null) {
            if(pending.live()) {
                Toast.makeText(c,"Finish the current App Lock prompt first.",Toast.LENGTH_SHORT).show();
                cancel.run();return true;
            }
            complete(pending,false);
        }
        Request request=new Request(c,pkg,activity,key,continuation,cancel);
        pending=request;
        MAIN.postDelayed(EXPIRY,EXPIRY_MS);
        try {
            c.startActivity(new Intent(c,AppLockPreflightActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                .putExtra("app_lock_request",request.token));
        }catch(RuntimeException unavailable) {
            complete(request,false,"unavailable");
            Toast.makeText(c,"Could not open the App Lock prompt.",Toast.LENGTH_SHORT).show();
        }
        return true;
    }
    static Request attach(String token) {
        Request request=pending;
        return request!=null&&request.token.equals(token)&&request.live()?request:null;
    }
    static boolean complete(Request request,boolean authenticated) {
        return complete(request,authenticated,"cancel");
    }
    private static boolean complete(Request request,boolean authenticated,String rejectedOutcome) {
        if(request==null||pending!=request)return false;
        pending=null;
        MAIN.removeCallbacks(EXPIRY);
        boolean valid=authenticated&&request.live()&&ManualData.interactive(request.owner)
                &&!AppLockConfig.locked(request.owner)&&request.key.equals(AppLockConfig.match(request.owner,request.pkg,request.activity))
                &&AppLockService.ready(request.owner)&&AppLockService.preAuthorize(request.key);
        if(valid) {
            DISPATCHING.set(request.key);
            try{
                AppLockControls.record(request.owner,request.pkg,"success");
                request.continuation.run();return true;
            }catch(RuntimeException unavailable){
                Toast.makeText(request.owner,"Could not open the protected app.",Toast.LENGTH_SHORT).show();
            }finally{DISPATCHING.remove();}
        }else AppLockControls.record(request.owner,request.pkg,authenticated?"unavailable":rejectedOutcome);
        if(request.ownerAlive())request.cancel.run();
        return false;
    }
}
