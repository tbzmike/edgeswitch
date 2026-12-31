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
    private final Context context;
    private volatile IBinder remote;
    private volatile boolean closed;
    private boolean bound;
    private final java.util.concurrent.atomic.AtomicBoolean bindingStarted=new java.util.concurrent.atomic.AtomicBoolean();

    ShizukuRecents(Context c,String scope){this(c,scope,true);}
    ShizukuRecents(Context c,String scope,boolean eagerExternal){
        context=c.getApplicationContext();
        // A previous service can die after unbind. Never give its server record
        // the same identity as the next request (including across process restarts).
        String identity=scope+"_"+Long.toHexString(android.os.SystemClock.elapsedRealtimeNanos());
        args=new Shizuku.UserServiceArgs(new ComponentName(c,ShizukuRecentsService.class))
                .tag("edgeswitch_recents_"+identity).processNameSuffix("shizuku_recents_"+identity)
                .version(11).daemon(false);
        // The built-in server can read a fixed, bounded task snapshot directly.
        // Only create its separate UserService if a caller needs other operations
        // or the direct snapshot is unavailable. External Shizuku stays unchanged.
        if(eagerExternal&&!EmbeddedShizukuProvider.isEmbedded())ensureBinding();
    }
    // Wait only for an already-enabled engine to deliver its authorized binder.
    // No restart, pairing or permission request runs behind the user's back.
    static ShizukuRecents forFreezer(Context c,String scope) throws InterruptedException {
        if(AutoFreeze.provider(c)!=AutoFreeze.Provider.SHIZUKU)return null;
        if(!ShizukuEnable.allowed()&&EmbeddedEngineEntry.enabled(c)&&!ShizukuEnable.available()){
            CountDownLatch arrived=new CountDownLatch(1);
            Shizuku.OnBinderReceivedListener listener=arrived::countDown;
            Shizuku.addBinderReceivedListener(listener);
            try{
                if(!ShizukuEnable.allowed())arrived.await(3500,TimeUnit.MILLISECONDS);
            }finally{Shizuku.removeBinderReceivedListener(listener);}
        }
        return ShizukuEnable.allowed()?new ShizukuRecents(c,scope):null;
    }
    private void ensureBinding(){
        if(!bindingStarted.compareAndSet(false,true))return;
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
        if(!closed&&EmbeddedShizukuProvider.isEmbedded()&&ShizukuEnable.allowed()){
            Map<String,Integer> direct=RecentTaskSnapshot.readEmbeddedShell();
            if(direct!=null)return direct;
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            android.util.Log.w("EdgeRecents","Built-in task snapshot unavailable; trying its UserService");
        }
        IBinder service=await(bindMs);
        if(service==null){
            android.util.Log.w("EdgeRecents","No Shizuku service connection");
            return null;
        }
        try{return ShizukuRecentsService.read(service);}
        catch(android.os.RemoteException|RuntimeException failure){
            android.util.Log.w("EdgeRecents","Shizuku snapshot error: "+failure.getClass().getSimpleName());
            return null;
        }
    }

    private IBinder await(long bindMs) throws InterruptedException {
        ensureBinding();
        return ready.await(bindMs,TimeUnit.MILLISECONDS)&&!closed&&ShizukuEnable.allowed()?remote:null;
    }
    boolean connected(long ms) throws InterruptedException {
        return !closed&&(EmbeddedPackageAccess.ready()||await(ms)!=null);
    }
    boolean setFrozen(String pkg,boolean freeze,long ms) throws InterruptedException {
        return setFrozenDetailed(pkg,freeze,ms,()->true).confirmed();
    }
    PackageChangePolicy.Result setFrozenDetailed(String pkg,boolean freeze,long ms,
            java.util.function.BooleanSupplier allowed) throws InterruptedException {
        if(!closed&&EmbeddedPackageAccess.ready())
            return EmbeddedPackageAccess.changeDetailed(context,pkg,freeze,allowed);
        IBinder service=await(ms);
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        if(service==null)return PackageChangePolicy.Result.UNAVAILABLE;
        return PackageMutation.perform(context,pkg,freeze,allowed,()->{
            if(closed||!ShizukuEnable.allowed())return PackageChangePolicy.Dispatch.NOT_DISPATCHED;
            try{return ShizukuRecentsService.setFrozenDetailed(service,pkg,freeze);}
            catch(android.os.RemoteException|RuntimeException failure){
                android.util.Log.w("EdgeRecents","Freezer Shizuku outcome unknown: "+failure.getClass().getSimpleName());
                return PackageChangePolicy.Dispatch.UNCERTAIN;
            }
        });
    }
    String[] listPublisherShortcuts(String pkg,long ms)throws InterruptedException{
        IBinder service=await(ms);
        if(service==null||Thread.currentThread().isInterrupted())return null;
        try{return ShizukuRecentsService.listPublisherShortcuts(service,pkg);}
        catch(android.os.RemoteException|RuntimeException unavailable){return null;}
    }
    String[] captureOrigin(int task,boolean external,long ms)throws InterruptedException{
        IBinder service=await(ms);if(service==null)return null;
        try{return ShizukuRecentsService.captureOrigin(service,task,external);}
        catch(android.os.RemoteException|RuntimeException denied){return null;}
    }
    boolean validateOrigin(String[] source,long ms)throws InterruptedException{
        IBinder service=await(ms);if(service==null)return false;
        try{return ShizukuRecentsService.validateOrigin(service,source);}
        catch(android.os.RemoteException|RuntimeException denied){return false;}
    }
    int completeExact(String[] source,ComponentName selected,boolean split,long ms)throws InterruptedException{
        IBinder service=await(ms);if(service==null)return PlatformSplitPair.UNAVAILABLE;
        try{return ShizukuRecentsService.completeExact(service,source,selected,split);}
        catch(android.os.RemoteException|RuntimeException denied){return PlatformSplitPair.UNAVAILABLE;}
    }
    boolean restoreAccessibility(String pkg,String expected,String signer,String[] selected,long ms,java.util.function.BooleanSupplier stillAllowed)throws InterruptedException{
        return restoreAccessibilityDetailed(pkg,expected,signer,selected,ms,stillAllowed)==AccessibilityRestoreBridge.RESTORED;
    }
    int restoreAccessibilityDetailed(String pkg,String expected,String signer,String[] selected,long ms,
                                     java.util.function.BooleanSupplier stillAllowed)throws InterruptedException{
        return accessibilityChangeDetailed(pkg,expected,signer,selected,ms,stillAllowed,false);
    }
    int accessibilityChangeDetailed(String pkg,String expected,String signer,String[] selected,long ms,java.util.function.BooleanSupplier stillAllowed,boolean remove)throws InterruptedException{
        IBinder service=await(ms);
        if(service==null)return AccessibilityRestoreBridge.PROVIDER_UNAVAILABLE; // no operation dispatched
        if(Thread.currentThread().isInterrupted()||!stillAllowed.getAsBoolean())return AccessibilityRestoreBridge.LOCAL_RECHECK_REQUIRED;
        try{return ShizukuRecentsService.accessibilityChangeDetailed(service,pkg,expected,signer,selected,remove);}
        catch(android.os.RemoteException|RuntimeException denied){return AccessibilityRestoreBridge.OUTCOME_UNVERIFIED;}
    }
    int demandAccessibility(String pkg,String expected,String signer,String[] selected,int mode,boolean global,
                            long ms,java.util.function.BooleanSupplier stillAllowed)throws InterruptedException{
        IBinder service=await(ms);if(service==null)return AccessibilityRestoreBridge.PROVIDER_UNAVAILABLE;
        if(Thread.currentThread().isInterrupted()||!stillAllowed.getAsBoolean())return AccessibilityRestoreBridge.LOCAL_RECHECK_REQUIRED;
        try{return ShizukuRecentsService.demandAccessibility(service,pkg,expected,signer,selected,mode,global);}
        catch(android.os.RemoteException|RuntimeException denied){return AccessibilityRestoreBridge.OUTCOME_UNVERIFIED;}
    }
    int openPopup(ComponentName app,long ms)throws InterruptedException{
        IBinder service=await(ms);
        if(service==null||Thread.currentThread().isInterrupted())return PlatformSplitPair.UNAVAILABLE;
        try{return ShizukuRecentsService.openPopup(service,app);}
        catch(android.os.RemoteException|RuntimeException unavailable){return PlatformSplitPair.UNAVAILABLE;}
    }
    int probeSplit(long ms)throws InterruptedException{
        IBinder service=await(ms);
        if(service==null||Thread.currentThread().isInterrupted())return -1;
        try{return ShizukuRecentsService.probeSplit(service);}
        catch(android.os.RemoteException|RuntimeException unavailable){return -1;}
    }
    int openSplit(ComponentName first,ComponentName second,long ms)throws InterruptedException{
        return splitResult(first,second,ms,false).result;
    }
    PlatformSplitPair.PairResult splitResult(ComponentName first,ComponentName second,long ms,boolean verifyOnly)throws InterruptedException{
        IBinder service=await(ms);
        if(service==null||Thread.currentThread().isInterrupted())
            return new PlatformSplitPair.PairResult(PlatformSplitPair.UNAVAILABLE,"Authorized task service did not connect");
        try{return ShizukuRecentsService.splitResult(service,first,second,verifyOnly);}
        catch(android.os.RemoteException|RuntimeException unavailable){
            return new PlatformSplitPair.PairResult(PlatformSplitPair.UNAVAILABLE,"Authorized task service unavailable");
        }
    }
    int closeBackground(String pkg,long ms)throws InterruptedException{
        IBinder service=await(ms);
        if(service==null||Thread.currentThread().isInterrupted())return -1;
        try{return ShizukuRecentsService.closeBackground(service,pkg);}
        catch(android.os.RemoteException|RuntimeException unavailable){return -1;}
    }

    java.util.Set<String> notificationPackages(long ms) throws InterruptedException {
        IBinder service=await(ms);
        if(service==null)return null;
        try{return ShizukuRecentsService.notificationPackages(service);}
        catch(android.os.RemoteException|RuntimeException failure){return null;}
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
