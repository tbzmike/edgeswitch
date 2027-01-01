package za.co.edgeswitch.sidebar;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;

/** Optional exact component corroboration. Only an already granted Shizuku binder is used. */
final class AppLockDetection {
    static final String ENABLED="privileged_focus_probe";
    private static final long MAX_MS=1250;
    // Fixed shell command; never interpolate user package names, paths or commands.
    // No screenshots or window/node text. Filter out all but top-resumed metadata in the shell.
    private static final String COMMAND="set -o pipefail; /system/bin/dumpsys -t 1 activity activities"
        +" | /system/bin/toybox grep -E '^[[:space:]]*(mTopResumedActivity|topResumedActivity)[[:space:]]*='";
    private static final AtomicBoolean IN_FLIGHT=new AtomicBoolean();
    private static volatile int lastResult; // 0 not checked, 1 exact, 2 ambiguous/unavailable
    private AppLockDetection(){}

    static boolean enabled(Context c){return AppLockConfig.prefs(c).getBoolean(ENABLED,false);}

    /**
     * Synchronous one-shot; worker thread only. Caller must have an opted-in, current
     * protected-package foreground event and must recheck its visibility generation
     * after return. This method never grants a lock exemption. The package comparison is
     * outside the shell and requires an unambiguous same-user declared ActivityRecord.
     */
    static ComponentName corroborate(Context c,String expectedPackage){
        if(Looper.myLooper()==Looper.getMainLooper()||!enabled(c)||!AppLockFocusedRecord.validPackage(expectedPackage)
                ||!interactive(c)||!ShizukuEnable.allowed()||!IN_FLIGHT.compareAndSet(false,true))return null;
        IRemoteProcess process=null;
        ParcelFileDescriptor descriptor=null;
        FutureTask<AppLockFocusedRecord> parsed=null;
        boolean exact=false;
        try{
            long until=SystemClock.elapsedRealtime()+MAX_MS;
            IShizukuService backend=IShizukuService.Stub.asInterface(Shizuku.getBinder());
            if(backend==null||!ShizukuEnable.allowed())return null;
            process=backend.newProcess(new String[]{"/system/bin/sh","-c",COMMAND},null,null);
            if(process==null)return null;
            descriptor=process.getInputStream();
            if(descriptor==null)return null;
            final ParcelFileDescriptor fd=descriptor;
            final int user=android.os.Process.myUid()/100000;
            parsed=new FutureTask<>(()->{
                try(InputStreamReader in=new InputStreamReader(new ParcelFileDescriptor.AutoCloseInputStream(fd),StandardCharsets.UTF_8)){
                    return AppLockFocusedRecord.parse(in,user,expectedPackage);
                }
            });
            Thread reader=new Thread(parsed,"EdgeSwitch activity identity");
            reader.setDaemon(true);
            reader.start();
            AppLockFocusedRecord value=parsed.get(Math.max(1,until-SystemClock.elapsedRealtime()),TimeUnit.MILLISECONDS);
            if(value==null||SystemClock.elapsedRealtime()>=until
                    ||!process.waitForTimeout(Math.max(1,until-SystemClock.elapsedRealtime()),"MILLISECONDS")
                    ||process.exitValue()!=0||SystemClock.elapsedRealtime()>=until
                    ||!enabled(c)||!ShizukuEnable.allowed()||!interactive(c)
                    ||!AppLockConfig.declared(c,value.packageName,value.className))return null;
            exact=true;
            return new ComponentName(value.packageName,value.className);
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();return null;}
        catch(Exception|LinkageError unavailable){return null;}
        finally{
            if(process!=null)try{process.destroy();}catch(Exception ignored){}
            if(parsed!=null)parsed.cancel(true);
            if(descriptor!=null)try{descriptor.close();}catch(Exception ignored){}
            lastResult=exact?1:2;
            IN_FLIGHT.set(false);
        }
    }

    private static boolean interactive(Context c){
        try{
            return ManualData.interactive(c)&&!AppLockConfig.locked(c);
        }catch(RuntimeException gone){return false;}
    }

    /** Cheap status snapshot; never binds a service, executes shell, probes root or asks for grants. */
    static String diagnostics(Context c,boolean accessibilityReady){
        StringBuilder out=new StringBuilder();
        out.append("Foreground accessibility: ").append(accessibilityReady?"connected":"not connected")
                .append(". Required for detecting supported external app/window transitions.\n");
        boolean shizuku=ShizukuEnable.allowed();
        out.append("Shizuku: ").append(shizuku?(EmbeddedShizukuProvider.isEmbedded()?"built-in":"external")+" grant available"
                :"not authorized or not running").append(". Optional exact activity query: ")
                .append(enabled(c)?"on":"off").append(". ");
        if(enabled(c))out.append(lastResult==1?"Most recent query found one matching declared activity."
                :lastResult==2?"Most recent query was inconclusive; no component inferred.":"No query verified yet.");
        else out.append("No additional foreground queries.");
        out.append(" Provider compatibility may vary, and unresolved classes are not treated as protected features.\n");
        out.append("Usage access: ").append(AndroidUsageSnapshot.allowed(c)?"granted":"not granted")
                .append(". Historical usage events do not prove the current focused activity and never authorize an unlock.\n");
        out.append("Root: ").append(RecentTaskSnapshot.rootAllowed(c)?"existing Live Recents opt-in detected":"no Live Recents root opt-in")
                .append(". App Lock does not invoke su or silently request root.\n");
        boolean admin=false;
        try{admin=EdgeSwitchAdmin.active(c);}catch(RuntimeException ignored){}
        out.append("Android Device Admin: ").append(admin?"active":"not active or unavailable")
                .append(". Android may require device-admin deactivation before ordinary uninstall. Force-stop prevention is not guaranteed; Android controls still allow deactivation. ")
                .append("App Lock does not disable Android Settings or prevent owner recovery.\n");
        try{
            DevicePolicyManager policy=c.getSystemService(DevicePolicyManager.class);
            if(policy!=null&&policy.isDeviceOwnerApp(c.getPackageName()))
                out.append("EdgeSwitch is reported as device owner; App Lock does not change management restrictions.\n");
        }catch(RuntimeException ignored){}
        out.append("Shared-activity views require a supported screen detector; third-party app previews, split-screen and external launches remain subject to Android restrictions.");
        return out.toString();
    }
}
