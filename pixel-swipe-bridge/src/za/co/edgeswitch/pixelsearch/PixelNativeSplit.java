package za.co.edgeswitch.pixelsearch;

import android.app.Activity;
import android.app.KeyguardManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.ResolveInfo;
import android.os.IInterface;
import android.os.PowerManager;
import android.os.Process;
import android.os.SystemClock;
import java.lang.ref.WeakReference;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.XposedBridge;

/** Handles only explicit same-signed EdgeSwitch requests in the already scoped Launcher process. */
final class PixelNativeSplit {
    private static final String EDGE="za.co.edgeswitch.sidebar";
    private static final String ACTION=EDGE+".action.REQUEST_NATIVE_SPLIT";
    private static final int TOP_OR_LEFT=0, HALF=1;
    private static final int UNSUPPORTED=2, APP_CHANGED=3;
    private WeakReference<Activity> home=new WeakReference<>(null);
    private boolean registered;

    void attach(Activity activity) {
        if (activity==null || activity.getDisplay()==null || activity.getDisplay().getDisplayId()!=0) return;
        try {
            XposedHelpers.findField(activity.getClass(),"mSplitSelectStateController");
            home=new WeakReference<>(activity);
            if (registered) return;
            activity.getApplicationContext().registerReceiver(new BroadcastReceiver() {
                @Override public void onReceive(Context context,Intent intent) {
                    if (!ACTION.equals(intent.getAction()) || !SplitRequestGate.accepts(
                            isOrderedBroadcast(),getSentFromPackage(),intent.getLongExtra("issued",-1),
                            SystemClock.elapsedRealtime())) return;
                    try {
                        Activity launcher=home.get();
                        if (launcher==null || launcher.isDestroyed() || !ready(context)) return;
                        ComponentName first=intent.getParcelableExtra("first",ComponentName.class);
                        ComponentName second=intent.getParcelableExtra("second",ComponentName.class);
                        if (first==null || second==null || first.getPackageName().equals(second.getPackageName())) return;
                        ActivityInfo a=launcherTarget(context,first), b=launcherTarget(context,second);
                        if (a==null || b==null) { setResultCode(APP_CHANGED); return; }
                        if (cannotResize(context,a) || cannotResize(context,b)) {
                            setResultCode(UNSUPPORTED);
                            return;
                        }
                        Object controller=XposedHelpers.getObjectField(launcher,"mSplitSelectStateController");
                        if (controller==null) return;
                        Object proxy=XposedHelpers.getObjectField(controller,"mSystemUiProxy");
                        if (proxy==null) return;
                        Object remote=XposedHelpers.getObjectField(proxy,"splitScreen");
                        if (!(remote instanceof IInterface) || !((IInterface)remote).asBinder().isBinderAlive()) return;
                        PendingIntent left=launchToken(context,first,1);
                        PendingIntent right=launchToken(context,second,2);
                        int user=(Integer)XposedHelpers.callMethod(Process.myUserHandle(),"getIdentifier");
                        XposedHelpers.callMethod(proxy,"startIntents",left,user,null,null,right,user,null,null,
                                TOP_OR_LEFT,HALF,null,null);
                        // Only confirms handoff to the ROM. SystemUI owns the transition.
                        setResultCode(Activity.RESULT_OK);
                    } catch (Throwable failure) {
                        XposedBridge.log("EdgeSwitch native split: "+failure.getClass().getSimpleName());
                    }
                }
            },new IntentFilter(ACTION),EDGE+".permission.REQUEST_SPLIT",null,Context.RECEIVER_EXPORTED);
            registered=true;
        } catch (Throwable failure) {
            XposedBridge.log("EdgeSwitch native split unavailable: "+failure.getClass().getSimpleName());
        }
    }

    private static boolean ready(Context context) {
        KeyguardManager keyguard=context.getSystemService(KeyguardManager.class);
        PowerManager power=context.getSystemService(PowerManager.class);
        if (keyguard==null || keyguard.isKeyguardLocked() || power==null || !power.isInteractive()) return false;
        ResolveInfo home=context.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),0);
        return home!=null && home.activityInfo!=null && context.getPackageName().equals(home.activityInfo.packageName);
    }

    private static ActivityInfo launcherTarget(Context ctx,ComponentName component) {
        String pkg=component.getPackageName();
        if (EDGE.equals(pkg) || ctx.getPackageName().equals(pkg)) return null;
        // Do not accept injected intents/extras or arbitrary exported activities.
        Intent main=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg);
        for(ResolveInfo info:ctx.getPackageManager().queryIntentActivities(main,0)) {
            ActivityInfo a=info.activityInfo;
            if (a!=null && a.exported && a.enabled && a.applicationInfo.enabled
                    && pkg.equals(a.packageName) && component.getClassName().equals(a.name)) return a;
        }
        return null;
    }

    private static boolean cannotResize(Context context,ActivityInfo info) {
        // Android can override manifest resizability on large displays or via a developer setting.
        if (context.getResources().getConfiguration().smallestScreenWidthDp>=600
                || android.provider.Settings.Global.getInt(context.getContentResolver(),
                        "force_resizable_activities",0)!=0) return false;
        try {
            ActivityInfo target=info.targetActivity==null?info:context.getPackageManager().getActivityInfo(
                    new ComponentName(info.packageName,info.targetActivity),0);
            return XposedHelpers.getIntField(target,"resizeMode")==0;
        } catch (Exception ignored) { return false; } // WM remains the authority.
    }

    private static PendingIntent launchToken(Context context,ComponentName target,int request) {
        Intent intent=Intent.makeMainActivity(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(context,request,intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_ONE_SHOT);
    }
}
