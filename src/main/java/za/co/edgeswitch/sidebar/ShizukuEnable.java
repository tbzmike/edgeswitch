package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import rikka.shizuku.Shizuku;

final class ShizukuEnable implements ServiceConnection {
    static final String OPT_IN = "enable_shizuku";
    interface Result { void completed(boolean enabled); }
    private final Shizuku.UserServiceArgs args;
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Result result;
    private final java.util.List<String> packages;
    // Shizuku holds its startup token for 30 seconds. Keep the bind alive
    // through that window on slower devices; the operation gets its own limit.
    private static final long BIND_TIMEOUT_MS = 35000;
    private static final long ENABLE_TIMEOUT_MS = 25000;
    private final Runnable timeout = () -> finish(false);
    private boolean bound, closed, started;
    private Thread worker;

    ShizukuEnable(Context app, String pkg, Result result) {
        this(app,java.util.Collections.singletonList(pkg),result);
    }

    ShizukuEnable(Context app, java.util.List<String> packages, Result result) {
        if(packages.isEmpty()) throw new IllegalArgumentException("At least one app required");
        context=app.getApplicationContext();
        this.packages = new java.util.ArrayList<>(packages);
        this.result = result;
        String identity="shizuku_enable_"+Long.toHexString(android.os.SystemClock.elapsedRealtimeNanos());
        args = new Shizuku.UserServiceArgs(new ComponentName(app, ShizukuEnableService.class))
                .tag(identity).processNameSuffix(identity).version(16).daemon(false);
    }

    static boolean available() {
        try { return Shizuku.pingBinder() && !Shizuku.isPreV11() && Shizuku.getVersion() >= 13; }
        catch (RuntimeException e) { return false; }
    }

    static boolean allowed() {
        try { return available() && Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED; }
        catch (RuntimeException e) { return false; }
    }

    static boolean automaticOptIn(Context context) {
        android.content.SharedPreferences prefs=Ui.prefs(context);
        return prefs.getBoolean(OPT_IN,prefs.getBoolean(AppLaunch.ROOT_OPT_IN,false));
    }

    static boolean automaticAllowed(Context context) {
        return automaticOptIn(context)&&allowed();
    }

    /** An already-authorized Shizuku process, never a new root request. */
    static boolean windowTaskAccess(){
        try{if(!allowed())return false;int uid=Shizuku.getUid();return uid==0||uid==2000;}
        catch(RuntimeException unavailable){return false;}
    }

    static boolean shellMode() {
        try { return available() && Shizuku.getUid()==2000; }
        catch (RuntimeException e) { return false; }
    }

    void start() {
        if(EmbeddedPackageAccess.ready()){
            started=true;
            // Built-in operation allows 3s for exact command completion and
            // 1.8s for Android package-state publication, not a blind retry.
            main.postDelayed(timeout,Math.min(90_000L,5000L*packages.size()+1000));
            worker=new Thread(()->{
                boolean success=true;
                try{
                    for(String pkg:packages){
                        if(Thread.currentThread().isInterrupted())return;
                        if(!EmbeddedPackageAccess.change(context,pkg,false))success=false;
                    }
                }catch(InterruptedException cancelled){Thread.currentThread().interrupt();return;}
                final boolean enabled=success;
                main.post(()->finish(enabled));
            },"EdgeSwitch built-in enable");
            worker.start();
            return;
        }
        try {
            bound = true;
            main.postDelayed(timeout, BIND_TIMEOUT_MS);
            Shizuku.bindUserService(args, this);
        } catch (RuntimeException ex) { finish(false); }
    }

    @Override public void onServiceConnected(ComponentName component, IBinder service) {
        if (closed || started) return;
        started = true;
        main.removeCallbacks(timeout);
        main.postDelayed(timeout, Math.min(90_000L, ENABLE_TIMEOUT_MS * packages.size()));
        worker = new Thread(() -> {
            boolean success = true;
            for(String pkg:packages) {
                if(Thread.currentThread().isInterrupted()) return;
                try { if(!ShizukuEnableService.enable(service,pkg)) success=false; }
                catch (android.os.RemoteException | RuntimeException ignored) {success=false;break;}
            }
            final boolean enabled = success;
            main.post(() -> finish(enabled));
        }, "EdgeSwitch Shizuku enable");
        worker.start();
    }

    @Override public void onServiceDisconnected(ComponentName component) { finish(false); }

    private void finish(boolean enabled) {
        if (closed) return;
        close();
        for(String pkg:packages)AccessibilityKeepAlive.packageChanged(context,pkg);
        result.completed(enabled);
    }

    void close() {
        if (closed) return;
        closed = true;
        main.removeCallbacks(timeout);
        if (worker != null) worker.interrupt();
        if (bound) {
            try { Shizuku.unbindUserService(args, this, true); }
            catch (RuntimeException ignored) {}
            bound = false;
        }
    }
}
