package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.SystemClock;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.*;

/** Bounded, read-only snapshot. Only activity identity/lifecycle lines leave the root shell. */
final class RecentTaskSnapshot {
    static final String ENABLED="live_recents_enabled";
    static final String SHIZUKU_ALLOWED="live_recents_shizuku";
    static final String ROOT_ALLOWED="live_recents_root";
    private static final long SNAPSHOT_MS=2700;
    private static final String COMMAND="set -o pipefail; /system/bin/dumpsys -t 2 activity -a activities"
            +" | /system/bin/toybox grep -E '(^ACTIVITY MANAGER ACTIVITIES|^[[:space:]]+(packageName=.* processName=|launchedFromUid=.* userId=|app=|state=|mVisibleRequested=))'";
    private RecentTaskSnapshot(){}
    static boolean enabled(Context c){return Ui.prefs(c).getBoolean(ENABLED,true);}
    static boolean allowed(Context c){
        return shizukuAllowed(c)||rootAllowed(c);
    }
    static boolean shizukuAllowed(Context c){
        return Ui.prefs(c).getBoolean(SHIZUKU_ALLOWED,false)&&ShizukuEnable.allowed();
    }
    static boolean rootAllowed(Context c){
        return Ui.prefs(c).getBoolean(ROOT_ALLOWED,false);
    }
    static Map<String,Integer> read(Context c, ShizukuRecents session) {
        try{
            if(shizukuAllowed(c)){
                Map<String,Integer> snapshot;
                if(session!=null) snapshot=session.read(35000);
                else try(ShizukuRecents oneShot=new ShizukuRecents(c,"freeze")){
                    snapshot=oneShot.read(3000);
                }
                if(snapshot!=null)return snapshot;
            }
            return !Thread.currentThread().isInterrupted()&&rootAllowed(c)?readRoot():null;
        }catch(InterruptedException cancelled){Thread.currentThread().interrupt();return null;}
    }
    static Map<String,Integer> readLocalShell(int user){
        return readCommand(new String[]{"/system/bin/sh","-c",COMMAND},user);
    }
    static Map<String,Integer> readRoot(){
        return readCommand(new String[]{"su","-c",COMMAND},android.os.Process.myUid()/100000);
    }
    static Map<String,Integer> readCommand(String[] args,int user){
        return readCommand(args,user,false);
    }
    static Map<String,Integer> readShizukuShell(){
        return readCommand(new String[]{"/system/bin/sh","-c","exec 2>/dev/null; "+COMMAND},
                android.os.Process.myUid()/100000,true);
    }
    private static Map<String,Integer> readCommand(String[] args,int user,boolean shizuku){
        java.lang.Process process=null;
        FutureTask<Map<String,Integer>> result=null;
        try{
            process=shizuku?ShizukuShellCompat.start(args):new ProcessBuilder(args).redirectErrorStream(true).start();
            final java.lang.Process child=process;
            result=new FutureTask<>(()->{
                try(InputStreamReader input=new InputStreamReader(child.getInputStream(),StandardCharsets.UTF_8)){
                    return RecentTaskState.parse(input,user);
                }
            });
            Thread reader=new Thread(result,"Recent activity snapshot");
            reader.setDaemon(true);reader.start();
            long end=SystemClock.elapsedRealtime()+SNAPSHOT_MS;
            Map<String,Integer> map=result.get(SNAPSHOT_MS,TimeUnit.MILLISECONDS);
            if(!ShizukuShellCompat.waitFor(process,Math.max(0,end-SystemClock.elapsedRealtime()))){
                android.util.Log.w("EdgeRecents","Snapshot process timed out");
                return null;
            }
            if(process.exitValue()!=0){
                android.util.Log.w("EdgeRecents","Snapshot process exit "+process.exitValue());
                return null;
            }
            return map;
        }catch(InterruptedException canceled){Thread.currentThread().interrupt();return null;}
        catch(ExecutionException unavailable){
            Throwable reason=unavailable.getCause();
            android.util.Log.w("EdgeRecents", "Snapshot rejected: "+(reason instanceof java.io.IOException
                    ?reason.getMessage():reason==null?"unknown":reason.getClass().getSimpleName()));
            return null;
        }
        catch(Exception unavailable){
            android.util.Log.w("EdgeRecents","Snapshot error: "+unavailable.getClass().getSimpleName());
            return null;
        }
        finally{if(result!=null)result.cancel(true);ShizukuShellCompat.close(process);}
    }
}
