package za.co.edgeswitch.sidebar;

import android.content.Context;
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
        return changeDetailed(context,pkg,freeze,()->true).confirmed();
    }
    static PackageChangePolicy.Result changeDetailed(Context context,String pkg,boolean freeze,
            java.util.function.BooleanSupplier allowed) throws InterruptedException {
        long start=android.os.SystemClock.elapsedRealtime();
        PackageChangePolicy.Result result=PackageMutation.perform(context,pkg,freeze,allowed,()->dispatch(context,pkg,freeze));
        if(result.confirmed())android.util.Log.i("EdgeRecents","Built-in package change verified in "+
                (android.os.SystemClock.elapsedRealtime()-start)+" ms");
        return result;
    }
    private static PackageChangePolicy.Dispatch dispatch(Context context,String pkg,boolean freeze) throws InterruptedException {
        if(!ready()||"android".equals(pkg)||context.getPackageName().equals(pkg))
            return PackageChangePolicy.Dispatch.NOT_DISPATCHED;
        IRemoteProcess process=null;
        boolean attempted=false;
        try {
            final int uid=android.os.Process.myUid();
            final String[] command=freeze?EnableCommand.freezeForShell(pkg,uid):EnableCommand.forShell(pkg,uid);
            IShizukuService backend=IShizukuService.Stub.asInterface(Shizuku.getBinder());
            if(backend==null||!ready())return PackageChangePolicy.Dispatch.NOT_DISPATCHED;
            attempted=true;
            process=backend.newProcess(command,null,null);
            if(process==null)return PackageChangePolicy.Dispatch.UNCERTAIN;
            boolean exited=process.waitForTimeout(3000,"MILLISECONDS");
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            if(!exited)return PackageChangePolicy.Dispatch.UNCERTAIN;
            return process.exitValue()==0?PackageChangePolicy.Dispatch.ACCEPTED:PackageChangePolicy.Dispatch.REJECTED;
        }catch(InterruptedException cancelled){throw cancelled;}
        catch(Exception unavailable){
            android.util.Log.w("EdgeRecents","Built-in package command failed: "+unavailable.getClass().getSimpleName());
            return attempted?PackageChangePolicy.Dispatch.UNCERTAIN:PackageChangePolicy.Dispatch.NOT_DISPATCHED;
        }finally{if(process!=null)try{process.destroy();}catch(Exception ignored){}}
    }
}
