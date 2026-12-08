package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import rikka.shizuku.Shizuku;

/** A tab-scoped binding, or a one-shot binding for the settings and freeze checks. */
final class ShizukuRecents implements ServiceConnection, AutoCloseable {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final CountDownLatch ready=new CountDownLatch(1);
    private final Shizuku.UserServiceArgs args;
    private volatile IBinder remote;
    private volatile boolean closed;
    private boolean bound;

    ShizukuRecents(Context c,String scope){
        args=new Shizuku.UserServiceArgs(new ComponentName(c,ShizukuRecentsService.class))
                .tag("edgeswitch_recents_"+scope).processNameSuffix("shizuku_recents_"+scope)
                .version(2).daemon(false);
        main.post(()->{
            if(closed){ready.countDown();return;}
            try{
                bound=true;
                Shizuku.bindUserService(args,this);
            }catch(RuntimeException failed){
                android.util.Log.w("EdgeRecents","Shizuku bind error: "+failed.getClass().getSimpleName());
                ready.countDown();
            }
        });
    }
    @Override public void onServiceConnected(ComponentName name,IBinder service){
        if(!closed)remote=service;
        ready.countDown();
    }
    @Override public void onServiceDisconnected(ComponentName name){remote=null;ready.countDown();}

    Map<String,Integer> read(long bindMs) throws InterruptedException {
        IBinder service=await(Math.min(1800,bindMs));
        if(closed||Thread.currentThread().isInterrupted())return null;
        if(service!=null){
            try {
                Map<String,Integer> snapshot=ShizukuRecentsService.read(service);
                if(snapshot!=null)return snapshot;
            }catch(android.os.RemoteException|RuntimeException failure){
                android.util.Log.w("EdgeRecents","Shizuku snapshot error: "+failure.getClass().getSimpleName());
            }
        }
        return closed?null:RecentTaskSnapshot.readShizukuShell();
    }

    private IBinder await(long bindMs) throws InterruptedException {
        return ready.await(bindMs,TimeUnit.MILLISECONDS)&&!closed&&ShizukuEnable.allowed()?remote:null;
    }
    boolean connected(long ms) throws InterruptedException {
        return await(Math.min(1800,ms))!=null||(!closed&&ShizukuEnable.allowed());
    }
    boolean setFrozen(String pkg,boolean freeze,long ms) throws InterruptedException {
        IBinder service=await(Math.min(1800,ms));
        if(closed||Thread.currentThread().isInterrupted())return false;
        if(service!=null){
            try{return ShizukuRecentsService.setFrozen(service,pkg,freeze);}
            catch(android.os.RemoteException|RuntimeException failure){return false;}
        }
        int uid=android.os.Process.myUid();
        return AutoFreeze.runCommand(freeze?EnableCommand.freezeForShell(pkg,uid):EnableCommand.forShell(pkg,uid),
                false,true);
    }
    java.util.Set<String> notificationPackages(long ms) throws InterruptedException {
        IBinder service=await(ms);
        if(closed||Thread.currentThread().isInterrupted())return null;
        if(service!=null){
            try{
                java.util.Set<String> result=ShizukuRecentsService.notificationPackages(service);
                if(result!=null)return result;
            }catch(android.os.RemoteException|RuntimeException failure){}
        }
        return AutoFreeze.activeNotifications(new String[]{"/system/bin/cmd","notification","list"},
                android.os.Process.myUid()/100000,true);
    }

    @Override public void close(){
        closed=true;
        remote=null;
        ready.countDown();
        Runnable unbind=()->{
            if(bound){
                bound=false;
                try{Shizuku.unbindUserService(args,this,true);}
                catch(RuntimeException unavailable){}
            }
        };
        if(Looper.myLooper()==main.getLooper())unbind.run();
        else main.post(unbind);
    }
}
