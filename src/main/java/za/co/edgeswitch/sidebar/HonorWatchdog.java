package za.co.edgeswitch.sidebar;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import rikka.shizuku.Shizuku;

/** Optional event-driven helper. The only restart capability is a cancellable one-shot
 * Android PendingIntent; no shell launch, process scan, alarms or repeated polling. */
final class HonorWatchdog implements ServiceConnection {
    static final String ACTION="za.co.edgeswitch.sidebar.HONOR_WATCHDOG_RECOVERY";
    private static final int REQUEST=6841;
    private static HonorWatchdog instance;
    private final Context app;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Shizuku.UserServiceArgs args;
    private final Binder lifetime=new Binder();
    private PendingIntent restart;
    private boolean bound, armed, closed;
    private final Runnable timeout=()->disconnect();
    private final Shizuku.OnBinderReceivedListener received=()->main.post(this::connect);
    private final Shizuku.OnBinderDeadListener dead=()->main.post(this::disconnect);

    private HonorWatchdog(Context c) {
        app=c.getApplicationContext();
        args=new Shizuku.UserServiceArgs(new ComponentName(app,HonorWatchdogService.class))
            .tag("edgeswitch_honor_watchdog").processNameSuffix("honor_watchdog")
            .version(2).daemon(true);
        Shizuku.addBinderReceivedListener(received);
        Shizuku.addBinderDeadListener(dead);
        connect();
    }
    static boolean supported(){return Build.VERSION.SDK_INT>=30;}
    // Android 11–14 do not cancel all PendingIntents on force-stop.
    // Route only a package-scoped, stopped-package-excluding broadcast on
    // those versions. Android resolves the broadcast before launching us.
    private static PendingIntent recoveryToken(Context c,int flags){
        if(Build.VERSION.SDK_INT<35){
            Intent request=new Intent(ACTION).setPackage(c.getPackageName())
                    .addFlags(Intent.FLAG_EXCLUDE_STOPPED_PACKAGES|Intent.FLAG_RECEIVER_FOREGROUND);
            return PendingIntent.getBroadcast(c,REQUEST,request,flags);
        }
        return PendingIntent.getForegroundService(c,REQUEST,new Intent(c,SidebarService.class)
                .setAction(ACTION),flags);
    }
    static void sync(Context c){
        if(!supported()||!SidebarService.running||!HonorSidebarRecovery.watchdogEnabled(c)){
            stop(c);return;
        }
        if(instance==null)instance=new HonorWatchdog(c);
        else instance.connect();
    }
    static String status(Context c){
        if(!supported())return "Unavailable (Android 11 or later required)";
        if(!HonorSidebarRecovery.watchdogEnabled(c))return "Off";
        if(!SidebarService.running)return "Waiting for Start EdgeSwitch";
        if(instance!=null&&instance.armed&&ShizukuEnable.allowed())return "Active";
        if(!ShizukuEnable.allowed())return "Waiting for authorized Shizuku";
        if(!ShizukuEnable.shellMode())return "Requires non-root (ADB) Shizuku";
        return "Waiting for connection";
    }
    private void connect(){
        if(closed||bound||!HonorSidebarRecovery.watchdogEnabled(app)||!SidebarService.running
                ||!ShizukuEnable.allowed()||!ShizukuEnable.shellMode())return;
        try{
            bound=true;
            restart=recoveryToken(app,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_ONE_SHOT|PendingIntent.FLAG_CANCEL_CURRENT);
            main.postDelayed(timeout,35000);
            Shizuku.bindUserService(args,this);
        }catch(RuntimeException e){disconnect();}
    }
    @Override public void onServiceConnected(ComponentName name,IBinder service){
        if(closed||!bound||restart==null)return;
        main.removeCallbacks(timeout);
        try{
            armed=HonorWatchdogService.arm(service,lifetime,Shizuku.getBinder(),restart,
                android.os.Process.myPid(),System.currentTimeMillis());
            if(!armed)disconnect();
            else Log.i("EdgeHonorWatchdog","Armed");
        }catch(Exception failure){disconnect();}
    }
    @Override public void onServiceDisconnected(ComponentName name){disconnect();}
    private void disconnect(){
        main.removeCallbacks(timeout);
        armed=false;
        if(restart!=null){restart.cancel();restart=null;}
        if(bound){bound=false;try{Shizuku.unbindUserService(args,this,true);}catch(RuntimeException ignored){}}
    }
    static void stop(Context c){
        if(!supported())return;
        PendingIntent prior=recoveryToken(c,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_ONE_SHOT|PendingIntent.FLAG_NO_CREATE);
        if(prior!=null)prior.cancel();
        if(instance==null)return;
        HonorWatchdog old=instance;instance=null;old.closed=true;
        Shizuku.removeBinderReceivedListener(old.received);
        Shizuku.removeBinderDeadListener(old.dead);
        old.disconnect();
    }
}
