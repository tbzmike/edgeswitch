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
    static final String ROOT_ALLOWED="live_recents_root";
    private static final long SNAPSHOT_MS=2700;
    private static final String COMMAND="set -o pipefail; /system/bin/dumpsys -t 2 activity -a activities"
            +" | /system/bin/toybox grep -E '(^ACTIVITY MANAGER ACTIVITIES|^[[:space:]]+(packageName=.* processName=|launchedFromUid=.* userId=|app=|state=|mVisibleRequested=))'";
    private RecentTaskSnapshot(){}
    static boolean enabled(Context c){return Ui.prefs(c).getBoolean(ENABLED,true);}
    static boolean allowed(Context c){
        return Ui.prefs(c).getBoolean(ROOT_ALLOWED,false)
                ||Ui.prefs(c).getBoolean(AppLaunch.ROOT_OPT_IN,false)
                ||AutoFreeze.prefs(c).getInt(AutoFreeze.DELAY,0)>0;
    }
    static Map<String,Integer> read(){
        return readCommand(new String[]{"su","-c",COMMAND},android.os.Process.myUid()/100000);
    }
    static Map<String,Integer> readCommand(String[] args,int user){
        java.lang.Process process=null;
        FutureTask<Map<String,Integer>> result=null;
        try{
            process=new ProcessBuilder(args).redirectErrorStream(true).start();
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
            return process.waitFor(Math.max(0,end-SystemClock.elapsedRealtime()),TimeUnit.MILLISECONDS)
                    &&process.exitValue()==0?map:null;
        }catch(InterruptedException canceled){Thread.currentThread().interrupt();return null;}
        catch(Exception unavailable){return null;}
        finally{if(result!=null)result.cancel(true);if(process!=null)process.destroyForcibly();}
    }
}
