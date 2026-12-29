package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Only entered by the existing screen-off Auto Freeze run, never by a timer of its own. */
final class GoogleCacheMaintenance {
    static final String ENABLED="google_cache_maintenance", LAST="google_cache_maintenance_last";
    static boolean enabled(Context c){return AutoFreeze.prefs(c).getBoolean(ENABLED,false);}
    static boolean availableForOptIn(){
        return AutoFreeze.probeRoot()&&GoogleCachePolicy.cacheSupported(rootRead("/system/bin/cmd package help",
                SystemClock.elapsedRealtime()+3500L));
    }
    static void record(Context c,String result){AutoFreeze.prefs(c).edit().putString(LAST,result).apply();}
    private static Set<String> protectedApps(Context c,Set<String> foreground,Set<String> notifications){
        Set<String> result=new HashSet<>(foreground);
        result.addAll(notifications);
        for(String pkg:GoogleCachePolicy.TARGETS){
            if(BluetoothRuleReceiver.protects(c,pkg)||FreezePause.active(c,pkg)||UseOnceSession.owns(c,pkg))result.add(pkg);
        }
        return result;
    }
    static String run(Context c,long foregroundAt,Set<String> foreground,Set<String> notifications,long deadline,BooleanSupplier due){
        BooleanSupplier allowed=()->enabled(c)&&due.getAsBoolean()&&AutoFreeze.safeState(c)
                &&!Thread.currentThread().isInterrupted()&&SystemClock.elapsedRealtime()<deadline;
        if(!allowed.getAsBoolean())return "Skipped: Auto Freeze ended or device state changed.";
        Set<String> installed=new HashSet<>();
        PackageManager pm=c.getPackageManager();
        for(String pkg:GoogleCachePolicy.TARGETS){
            try{
                ApplicationInfo info=pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
                if((info.flags&ApplicationInfo.FLAG_INSTALLED)!=0)installed.add(pkg);
            }catch(PackageManager.NameNotFoundException absent){/* Nothing to do. */}
            catch(RuntimeException uncertain){return "Skipped: could not verify Google apps.";}
        }
        if(installed.isEmpty())return "Skipped: no Google maintenance apps installed.";
        // Never call an ambiguous clear command, even on a ROM without the cache-only flag.
        String help=rootRead("/system/bin/cmd package help",deadline);
        if(!GoogleCachePolicy.cacheSupported(help))return "Skipped: root or cache-only command unavailable on this device.";
        if(!allowed.getAsBoolean())return "Skipped: screen woke or time budget ended.";
        // If no normal freeze candidates remained, the ordinary exception snapshot is empty.
        // Maintain the configured exceptions independently, never weaken the main freezer.
        final int user=android.os.Process.myUid()/100000;
        final Set<String> fg=foreground!=null?foreground:
                AutoFreeze.prefs(c).getBoolean(AutoFreeze.KEEP_FOREGROUND,true)
                        ?AutoFreeze.recentForeground(c,foregroundAt):Collections.emptySet();
        final Set<String> notes=notifications!=null?notifications:
                AutoFreeze.prefs(c).getBoolean(AutoFreeze.KEEP_NOTIFICATIONS,false)
                        ?AutoFreeze.activeNotifications(new String[]{"su","-c","exec /system/bin/cmd notification list"},user)
                        :Collections.emptySet();
        if(fg==null||notes==null)return "Skipped: could not verify configured exceptions.";
        if(!allowed.getAsBoolean())return "Skipped: screen woke or time budget ended.";
        // Explicit per-user root snapshot, regardless of whether the visible Live Recents UI is enabled.
        java.util.concurrent.atomic.AtomicReference<Map<String,Integer>> live=
                new java.util.concurrent.atomic.AtomicReference<>(RecentTaskSnapshot.readRoot());
        long[] checkedAt={SystemClock.elapsedRealtime()};
        String block=GoogleCachePolicy.blocked(live.get(),protectedApps(c,fg,notes));
        if(block!=null)return block;
        final String[] deferred={null};
        String result=GoogleCachePolicy.execute(installed,()->{
            if(!allowed.getAsBoolean())return false;
            // A cache operation can take time. Refresh only at an actual command
            // boundary if the previous snapshot has aged, never on a timer.
            if(SystemClock.elapsedRealtime()-checkedAt[0]>=1000L){
                live.set(RecentTaskSnapshot.readRoot());
                checkedAt[0]=SystemClock.elapsedRealtime();
            }
            deferred[0]=GoogleCachePolicy.blocked(live.get(),protectedApps(c,fg,notes));
            return deferred[0]==null&&allowed.getAsBoolean();
        },(pkg,cache)->{
            String output=rootRead(GoogleCachePolicy.command(pkg,user,cache),deadline);
            return output!=null&&(!cache||"Success".equals(output.trim()));
        });
        return deferred[0]==null?result:deferred[0]+" "+result;
    }
    /** Bounded output and deadline; no fallback to deleting files or app data. Each command
     * verifies that su actually obtained UID 0 before executing the fixed system command. */
    private static String rootRead(String command,long deadline){
        long remaining=Math.min(3000L,deadline-SystemClock.elapsedRealtime());
        if(remaining<=0||Thread.currentThread().isInterrupted())return null;
        java.lang.Process process=null;
        FutureTask<String> task=null;
        try{
            process=new ProcessBuilder("su","-c","[ \"$(/system/bin/id -u)\" = 0 ] && exec "+command)
                    .redirectErrorStream(true).start();
            final java.lang.Process child=process;
            task=new FutureTask<>(()->{
                try(InputStream in=child.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    byte[] buf=new byte[4096];int n;
                    while((n=in.read(buf))!=-1){
                        if(out.size()+n>131072)throw new IOException("Command output too large");
                        out.write(buf,0,n);
                    }
                    return new String(out.toByteArray(),StandardCharsets.UTF_8);
                }
            });
            Thread reader=new Thread(task,"Google cache maintenance response");
            reader.setDaemon(true);reader.start();
            long end=SystemClock.elapsedRealtime()+remaining;
            String result=task.get(remaining,TimeUnit.MILLISECONDS);
            return process.waitFor(Math.max(0,end-SystemClock.elapsedRealtime()),TimeUnit.MILLISECONDS)
                    &&process.exitValue()==0?result:null;
        }catch(InterruptedException cancelled){Thread.currentThread().interrupt();return null;}
        catch(IOException|ExecutionException|TimeoutException|RuntimeException unavailable){return null;}
        finally{if(task!=null)task.cancel(true);if(process!=null)process.destroyForcibly();}
    }
    private GoogleCacheMaintenance(){}
}
