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
    private static final java.util.concurrent.atomic.AtomicBoolean loggedDirect=new java.util.concurrent.atomic.AtomicBoolean();
    private static final String COMMAND="set -o pipefail; /system/bin/dumpsys -t 2 activity -a activities"
            +" | /system/bin/toybox grep -E '(^ACTIVITY MANAGER ACTIVITIES|^[[:space:]]+(packageName=.* processName=|launchedFromUid=.* userId=|app=|state=|mVisibleRequested=))'";
    private RecentTaskSnapshot(){}
    static boolean enabled(Context c){return Ui.prefs(c).getBoolean(ENABLED,true);}
    static boolean allowed(Context c){
        return shizukuAllowed(c)||rootAllowed(c);
    }
    static boolean shizukuAllowed(Context c){
        return prefersShizuku(c)&&ShizukuEnable.allowed();
    }
    static boolean prefersShizuku(Context c){
        return Ui.prefs(c).getBoolean(SHIZUKU_ALLOWED,rootAllowed(c));
    }
    static boolean rootAllowed(Context c){
        return Ui.prefs(c).getBoolean(ROOT_ALLOWED,false);
    }
    static Map<String,Integer> read(Context c, ShizukuRecents session) {
        return read(c,session,"freeze",3000);
    }
    static Map<String,Integer> readRunningIcons(Context c){
        return read(c,null,"handle",7000);
    }
    private static Map<String,Integer> read(Context c,ShizukuRecents session,String scope,long bindMs){
        try{
            if(shizukuAllowed(c)){
                Map<String,Integer> snapshot;
                if(session!=null) snapshot=session.read(35000);
                else try(ShizukuRecents oneShot=new ShizukuRecents(c,scope)){
                    snapshot=oneShot.read(bindMs);
                }
                if(snapshot!=null)return snapshot;
            }
            return !Thread.currentThread().isInterrupted()&&rootAllowed(c)?readRoot():null;
        }catch(InterruptedException cancelled){Thread.currentThread().interrupt();return null;}
    }
    static Map<String,Integer> readLocalShell(int user){
        return readCommand(new String[]{"/system/bin/sh","-c",COMMAND},user);
    }
    /** Same read-only task command via the already authorized built-in engine.
     * No arbitrary caller commands, no extra provider, no root prompt, and no
     * permanent UserService for ordinary live-recents reads. */
    static Map<String,Integer> readEmbeddedShell(){
        if(!EmbeddedShizukuProvider.isEmbedded()||!ShizukuEnable.allowed())return null;
        moe.shizuku.server.IRemoteProcess remote=null;
        FutureTask<Map<String,Integer>> result=null;
        android.os.ParcelFileDescriptor pfd=null;
        try{
            long end=SystemClock.elapsedRealtime()+SNAPSHOT_MS;
            moe.shizuku.server.IShizukuService backend=
                    moe.shizuku.server.IShizukuService.Stub.asInterface(rikka.shizuku.Shizuku.getBinder());
            if(backend==null)return null;
            remote=backend.newProcess(new String[]{"/system/bin/sh","-c","{ "+COMMAND+"; } 2>&1"},null,null);
            if(remote==null)return null;
            pfd=remote.getInputStream();
            if(pfd==null)return null;
            final android.os.ParcelFileDescriptor inputFd=pfd;
            result=new FutureTask<>(()->{
                try(InputStreamReader input=new InputStreamReader(
                        new android.os.ParcelFileDescriptor.AutoCloseInputStream(inputFd),StandardCharsets.UTF_8)){
                    return RecentTaskState.parse(input,android.os.Process.myUid()/100000);
                }
            });
            Thread reader=new Thread(result,"Built-in engine task snapshot");
            reader.setDaemon(true);reader.start();
            Map<String,Integer> map=result.get(Math.max(1,end-SystemClock.elapsedRealtime()),TimeUnit.MILLISECONDS);
            if(!remote.waitForTimeout(Math.max(0,end-SystemClock.elapsedRealtime()),"MILLISECONDS")
                    ||remote.exitValue()!=0)return null;
            if(loggedDirect.compareAndSet(false,true))android.util.Log.i("EdgeRecents","Built-in engine task snapshot succeeded");
            return map;
        }catch(InterruptedException canceled){Thread.currentThread().interrupt();return null;}
        catch(Exception unavailable){
            android.util.Log.w("EdgeRecents","Built-in task snapshot failed: "+unavailable.getClass().getSimpleName());
            return null;
        }finally{
            if(remote!=null)try{remote.destroy();}catch(Exception ignored){}
            if(result!=null)result.cancel(true);
            if(pfd!=null)try{pfd.close();}catch(Exception ignored){}
        }
    }
    static Map<String,Integer> readRoot(){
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
            if(!process.waitFor(Math.max(0,end-SystemClock.elapsedRealtime()),TimeUnit.MILLISECONDS)){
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
            if(reason instanceof ExceptionInInitializerError&&reason.getCause()!=null)reason=reason.getCause();
            android.util.Log.w("EdgeRecents", "Snapshot rejected: "+(reason instanceof java.io.IOException
                    ?reason.getMessage():reason==null?"unknown":reason.getClass().getSimpleName()));
            return null;
        }
        catch(Exception unavailable){
            android.util.Log.w("EdgeRecents","Snapshot error: "+unavailable.getClass().getSimpleName());
            return null;
        }
        finally{if(result!=null)result.cancel(true);if(process!=null)process.destroyForcibly();}
    }
}
