package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;

/**
 * Built-in engine already has the user's granted shell/root identity. Use its
 * existing process endpoint for just the validated package command, rather than
 * starting and destroying another privileged Java process for every tap.
 */
final class EmbeddedPackageAccess {
    private EmbeddedPackageAccess() {}
    static boolean ready() {
        return EmbeddedShizukuProvider.isEmbedded() && ShizukuEnable.allowed();
    }
    static boolean change(Context context,String pkg,boolean freeze) throws InterruptedException {
        if(!ready()||Thread.currentThread().isInterrupted()||"android".equals(pkg)
                ||context.getPackageName().equals(pkg))return false;
        IRemoteProcess process=null;
        try {
            final int uid=android.os.Process.myUid();
            final String[] command=freeze?EnableCommand.freezeForShell(pkg,uid):EnableCommand.forShell(pkg,uid);
            IShizukuService backend=IShizukuService.Stub.asInterface(Shizuku.getBinder());
            if(backend==null||!ready())return false;
            long start=SystemClock.elapsedRealtime();
            process=backend.newProcess(command,null,null);
            if(process==null)return false;
            boolean exited=process.waitForTimeout(3000,"MILLISECONDS");
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            if(!exited||process.exitValue()!=0)return false;
            // A successful command alone isn't sufficient. Re-read the package state
            // through Android, allowing a short bounded propagation interval.
            long until=SystemClock.elapsedRealtime()+300;
            do {
                PackageManager pm=context.getPackageManager();
                if(AppLaunch.isDisabled(pm,pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE))==freeze) {
                    android.util.Log.i("EdgeRecents","Built-in package change verified in "+(SystemClock.elapsedRealtime()-start)+" ms");
                    return true;
                }
                if(SystemClock.elapsedRealtime()>=until)return false;
                Thread.sleep(30);
            }while(true);
        }catch(InterruptedException cancelled){throw cancelled;}
        catch(Exception unavailable){
            android.util.Log.w("EdgeRecents","Built-in package command failed: "+unavailable.getClass().getSimpleName());
            return false;
        }finally{if(process!=null)try{process.destroy();}catch(Exception ignored){}}
    }
}
