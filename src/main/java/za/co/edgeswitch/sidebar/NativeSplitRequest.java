package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.BroadcastOptions;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Handler;
import android.os.SystemClock;

final class NativeSplitRequest {
    static final String LAUNCHER = "com.google.android.apps.nexuslauncher";
    static final String ACTION = "za.co.edgeswitch.sidebar.action.REQUEST_NATIVE_SPLIT";
    static final int NOT_READY = 0, UNSUPPORTED = 2, APP_CHANGED = 3;
    private NativeSplitRequest() {}
    interface Reply { void received(int result); }

    static boolean compatible(Context context) {
        if (Build.VERSION.SDK_INT != 36) return false;
        try {
            ResolveInfo home=context.getPackageManager().resolveActivity(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),0);
            return home!=null && home.activityInfo!=null && LAUNCHER.equals(home.activityInfo.packageName)
                    && context.getPackageManager().getPackageInfo(LAUNCHER,0).getLongVersionCode()==907;
        } catch (Exception unavailable) { return false; }
    }

    static void probe(Context context,Handler handler,Reply reply){
        // These exact components do not exist. The installed bridge validates the
        // selected launcher components before opening anything and returns APP_CHANGED.
        send(context,handler,new ComponentName("android","android.edgeswitch.capability.NoLaunchProbe"),
                new ComponentName("com.android.systemui","com.android.systemui.edgeswitch.capability.NoLaunchProbe"),reply);
    }

    static void send(Context context,Handler handler,ComponentName first,ComponentName second,Reply reply) {
        long now=SystemClock.elapsedRealtime();
        final boolean[] replied={false};
        final Reply complete=result->{if(!replied[0]){replied[0]=true;reply.received(result);}};
        final Runnable timeout=()->complete.received(NOT_READY);
        handler.postDelayed(timeout,3100);
        try {
            BroadcastOptions opts=BroadcastOptions.makeBasic();
            opts.setShareIdentityEnabled(true);
            Intent request=new Intent(ACTION).setPackage(LAUNCHER)
                    .putExtra("first",first).putExtra("second",second)
                    .putExtra("issued",now);
            context.sendOrderedBroadcast(request,null,opts.toBundle(),new BroadcastReceiver() {
                @Override public void onReceive(Context receiverContext,Intent ignored) {
                    handler.removeCallbacks(timeout);
                    if (SystemClock.elapsedRealtime()-now <= 3000) complete.received(getResultCode());
                    else complete.received(NOT_READY);
                }
            },handler,Activity.RESULT_CANCELED,null,null);
        } catch (RuntimeException failure) {
            handler.removeCallbacks(timeout);
            complete.received(NOT_READY);
        }
    }
}
