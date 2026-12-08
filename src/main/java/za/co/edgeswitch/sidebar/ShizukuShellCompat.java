package za.co.edgeswitch.sidebar;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;
import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuRemoteProcess;

/** Shizuku 13 compatibility when its UserService cannot start. Fixed internal operations only. */
final class ShizukuShellCompat {
    private static volatile Method launch;
    private ShizukuShellCompat(){}

    static Process start(String[] command) throws java.io.IOException {
        if(!ShizukuEnable.allowed())throw new java.io.IOException("Shizuku is unavailable");
        try {
            Method call=launch;
            if(call==null){
                call=Shizuku.class.getDeclaredMethod("newProcess",String[].class,String[].class,String.class);
                call.setAccessible(true);
                launch=call;
            }
            return (ShizukuRemoteProcess)call.invoke(null,command,null,null);
        }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
            throw new java.io.IOException("Shizuku compatibility transport unavailable",failure);
        }
    }
    static boolean waitFor(Process process,long ms) throws InterruptedException {
        return process instanceof ShizukuRemoteProcess
                ? ((ShizukuRemoteProcess)process).waitForTimeout(ms,TimeUnit.MILLISECONDS)
                : process.waitFor(ms,TimeUnit.MILLISECONDS);
    }
    static void close(Process process){
        if(process==null)return;
        try{process.destroyForcibly();}catch(RuntimeException gone){}
    }
}
