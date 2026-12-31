package za.co.edgeswitch.sidebar;

import android.content.*;
import android.content.pm.*;
import android.os.Build;
import android.os.SystemClock;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import static za.co.edgeswitch.sidebar.PackageChangePolicy.*;

/** One finite command/verification. A scoped package-change receiver plus
 * bounded read backs cover OEM publication delays; no sleeping background
 * watcher, privileged fallback, or cached success. */
final class PackageMutation {
    interface Command { Dispatch dispatch() throws InterruptedException; }
    private PackageMutation(){}
    private static final long PUBLICATION_MS=1800L;
    private static final class State {
        final long installed,updated;
        final int uid;
        final String source;
        final boolean disabled;
        State(PackageInfo p,boolean disabled){
            installed=p.firstInstallTime;updated=p.lastUpdateTime;uid=p.applicationInfo.uid;
            source=p.applicationInfo.sourceDir;this.disabled=disabled;
        }
        boolean same(State other){
            return other!=null&&installed==other.installed&&updated==other.updated&&uid==other.uid
                    &&source.equals(other.source);
        }
    }
    private static State state(Context c,String pkg){
        try{
            PackageManager pm=c.getPackageManager();
            PackageInfo p=pm.getPackageInfo(pkg,AppLaunch.MATCH_INACTIVE);
            // OEM-preinstalled packages can have zero install timestamps.
            // Require actual installed UID/source identity instead; reject
            // unreadable source/UID or changed install/update identities.
            if(p.applicationInfo==null||p.applicationInfo.uid<0||p.applicationInfo.sourceDir==null
                    ||p.applicationInfo.sourceDir.isEmpty()
                    ||(p.applicationInfo.flags&ApplicationInfo.FLAG_INSTALLED)==0)return null;
            return new State(p,AppLaunch.isDisabled(pm,p.applicationInfo));
        }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){return null;}
    }
    static boolean verified(Context c,String pkg,boolean freeze){
        State s=state(c,pkg);
        return s!=null&&s.disabled==freeze;
    }
    static Result perform(Context c,String pkg,boolean freeze,BooleanSupplier allowed,Command command)
            throws InterruptedException {
        if(!allowed.getAsBoolean())return Result.CANCELLED;
        final State before=state(c,pkg);
        if(before==null)return Result.STATE_UNKNOWN;
        if(before.disabled==freeze)return Result.CONFIRMED;
        Semaphore changed=new Semaphore(0);
        BroadcastReceiver observer=new BroadcastReceiver(){
            @Override public void onReceive(Context ctx,Intent message){
                if(message!=null&&message.getData()!=null&&pkg.equals(message.getData().getSchemeSpecificPart()))
                    changed.release();
            }
        };
        boolean registered=false;
        try{
            IntentFilter filter=new IntentFilter(Intent.ACTION_PACKAGE_CHANGED);
            filter.addDataScheme("package");
            try{
                if(Build.VERSION.SDK_INT>=33)c.registerReceiver(observer,filter,Context.RECEIVER_NOT_EXPORTED);
                else c.registerReceiver(observer,filter);
                registered=true;
            }catch(RuntimeException unavailable){/* small finite read-back loop remains */}
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            if(!allowed.getAsBoolean())return Result.CANCELLED;
            State latest=state(c,pkg);
            if(!before.same(latest))return Result.STATE_UNKNOWN;
            if(latest.disabled==freeze)return Result.CONFIRMED;
            Dispatch ack=command.dispatch();
            // Exit zero is not proof, and an interrupted/dead binder can have
            // already dispatched its one package command. Never dispatch again
            // while either result remains unverified.
            long until=SystemClock.elapsedRealtime()+PUBLICATION_MS;
            long backoff=40;
            boolean pending=ack==Dispatch.ACCEPTED||ack==Dispatch.UNCERTAIN;
            do {
                latest=state(c,pkg);
                if(!before.same(latest))return classify(ack,false,false);
                if(latest.disabled==freeze)return Result.CONFIRMED;
                if(!pending)return classify(ack,false,true);
                long remaining=until-SystemClock.elapsedRealtime();
                if(remaining<=0)return classify(ack,false,true);
                changed.tryAcquire(Math.min(remaining,backoff),TimeUnit.MILLISECONDS);
                changed.drainPermits();
                backoff=Math.min(backoff*2,400);
            }while(true);
        }finally{
            if(registered)try{c.unregisterReceiver(observer);}catch(RuntimeException ignored){}
        }
    }
    static Dispatch run(String[] command,long timeoutMs) throws InterruptedException {
        java.lang.Process process=null;
        try{
            process=new ProcessBuilder(command).redirectErrorStream(true).start();
            if(!process.waitFor(timeoutMs,TimeUnit.MILLISECONDS))return Dispatch.UNCERTAIN;
            return process.exitValue()==0?Dispatch.ACCEPTED:Dispatch.REJECTED;
        }catch(java.io.IOException|RuntimeException unavailable){
            return process==null?Dispatch.NOT_DISPATCHED:Dispatch.UNCERTAIN;
        }finally{if(process!=null)process.destroyForcibly();}
    }
}
