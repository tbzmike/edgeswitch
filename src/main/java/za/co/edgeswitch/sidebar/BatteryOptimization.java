package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.Process;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import rikka.shizuku.Shizuku;

/** Foreground user-requested work. No receiver, scheduler, package state changes or saved app list. */
final class BatteryOptimization {
    static final String DEVICE_POWER="android.permission.DEVICE_POWER";
    private BatteryOptimization(){}

    static boolean owner(){return Process.myUid()/100000==0;}
    private static boolean eligible(ApplicationInfo a,int userUid){
        return BatteryOptimizationPolicy.target(a.packageName,a.uid,userUid,
                (a.flags&ApplicationInfo.FLAG_INSTALLED)!=0,(a.flags&ApplicationInfo.FLAG_SYSTEM)!=0,
                (a.flags&ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)!=0);
    }
    static boolean onlyUserApk(Context c,String name,int ownerUid){
        if(!BatteryOptimizationPolicy.validName(name))return false;
        PackageManager pm=c.getPackageManager();
        try{
            ApplicationInfo found=pm.getApplicationInfo(name,AppLaunch.MATCH_INACTIVE);
            if(!eligible(found,ownerUid))return false;
            // Doze exemptions map to app IDs. Never alter an ID shared with a system app.
            String[] siblings=pm.getPackagesForUid(found.uid);
            if(siblings==null||siblings.length==0)return false;
            for(String pkg:siblings)if(!eligible(pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE),ownerUid))return false;
            return true;
        }catch(PackageManager.NameNotFoundException|RuntimeException absent){return false;}
    }
    private static List<String> inventory(Context c){
        List<String> names=new ArrayList<>();
        HashSet<String> unique=new HashSet<>();
        int uid=Process.myUid();
        for(ApplicationInfo app:c.getPackageManager().getInstalledApplications(AppLaunch.MATCH_INACTIVE))
            if(eligible(app,uid)&&unique.add(app.packageName))names.add(app.packageName);
        Collections.sort(names);
        return names;
    }
    private static Boolean read(PowerManager manager,String pkg){
        if(manager==null)return null;
        try{return manager.isIgnoringBatteryOptimizations(pkg);}
        catch(RuntimeException unavailable){return null;}
    }
    static final class Result {
        final int total,verified,changed;
        Result(int total,int verified,int changed){this.total=total;this.verified=verified;this.changed=changed;}
    }
    static Result run(Context app,boolean exempt){
        if(!owner())throw new IllegalStateException("Requires primary Android user");
        PowerManager power=app.getSystemService(PowerManager.class);
        List<String> all=inventory(app);
        HashSet<String> permitted=new HashSet<>();
        for(String pkg:all)if(onlyUserApk(app,pkg,Process.myUid()))permitted.add(pkg);
        List<String> before=BatteryOptimizationPolicy.pending(all,exempt,p->read(power,p));
        BatteryOptimizationPolicy.applyInOrder(all,exempt,p->read(power,p),(access,pending)->{
            pending.removeIf(pkg->!permitted.contains(pkg)||!onlyUserApk(app,pkg,Process.myUid()));
            if(pending.isEmpty())return;
            switch(access){
                case ANDROID:
                    if(app.checkSelfPermission(DEVICE_POWER)==PackageManager.PERMISSION_GRANTED)
                        applyAndroid(app,pending,exempt);
                    break;
                case SHIZUKU:
                    if(ShizukuEnable.allowed())applyShizuku(app,pending,exempt);
                    break;
                case ROOT:
                    if(AutoFreeze.rootFallback(app)||Ui.prefs(app).getBoolean(AppLaunch.ROOT_OPT_IN,false))
                        forBatches(pending,batch->{
                            if(AutoFreeze.rootFallback(app)||Ui.prefs(app).getBoolean(AppLaunch.ROOT_OPT_IN,false)){
                                batch.removeIf(pkg->!onlyUserApk(app,pkg,Process.myUid()));
                                if(!batch.isEmpty())execute(batch,exempt,true);
                            }
                        });
                    break;
            }
        });
        int verified=0,changed=0;
        HashSet<String> needed=new HashSet<>(before);
        for(String pkg:all){
            if(onlyUserApk(app,pkg,Process.myUid())&&Boolean.valueOf(exempt).equals(read(power,pkg))){
                verified++;
                if(needed.contains(pkg))changed++;
            }
        }
        return new Result(all.size(),verified,changed);
    }

    private static void applyAndroid(Context app,List<String> pending,boolean exempt){
        // The framework's bulk mutator is a SystemApi, not an ordinary runtime permission.
        // Do not bypass hidden API enforcement; if unavailable use the authorized next provider.
        if(android.os.Build.VERSION.SDK_INT<31)return;
        try{
            Class<?> type=Class.forName("android.os.PowerExemptionManager");
            Object manager=app.getSystemService(type);
            if(manager==null)return;
            java.lang.reflect.Method method=exempt?type.getMethod("addToPermanentAllowList",List.class)
                    :type.getMethod("removeFromPermanentAllowList",String.class);
            forBatches(pending,batch->{
                batch.removeIf(pkg->!onlyUserApk(app,pkg,Process.myUid()));
                if(batch.isEmpty())return;
                try{
                    if(exempt)method.invoke(manager,batch);
                    else for(String pkg:batch)try{method.invoke(manager,pkg);}
                         catch(java.lang.reflect.InvocationTargetException denied){/* Recheck below. */}
                }catch(ReflectiveOperationException|RuntimeException unavailable){/* Recheck below. */}
            });
        }catch(ReflectiveOperationException|RuntimeException unavailable){/* No public write capability. */}
    }

    private static void applyShizuku(Context app,List<String> packages,boolean exempt){
        Shizuku.UserServiceArgs args=new Shizuku.UserServiceArgs(new ComponentName(app,BatteryOptimizationService.class))
                .processNameSuffix("battery_optimization").tag("battery-"+android.os.SystemClock.elapsedRealtimeNanos()).version(1).daemon(false);
        CountDownLatch ready=new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<IBinder> service=new java.util.concurrent.atomic.AtomicReference<>();
        ServiceConnection connection=new ServiceConnection(){
            @Override public void onServiceConnected(ComponentName name,IBinder binder){service.set(binder);ready.countDown();}
            @Override public void onServiceDisconnected(ComponentName name){service.set(null);ready.countDown();}
            @Override public void onNullBinding(ComponentName name){ready.countDown();}
            @Override public void onBindingDied(ComponentName name){onServiceDisconnected(name);}
        };
        try{
            Shizuku.bindUserService(args,connection);
            if(!ready.await(35,TimeUnit.SECONDS))return;
            forBatches(packages,batch->{
                IBinder binder=service.get();
                if(binder==null||!ShizukuEnable.allowed())return;
                try{BatteryOptimizationService.update(binder,batch,exempt);}
                catch(android.os.RemoteException|RuntimeException failed){service.set(null);}
            });
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
        catch(RuntimeException unavailable){/* Root fallback can still be authorized. */}
        finally{try{Shizuku.unbindUserService(args,connection,true);}catch(RuntimeException ignored){}}
    }
    private static void forBatches(List<String> apps,java.util.function.Consumer<List<String>> action){
        for(int i=0;i<apps.size()&&!Thread.currentThread().isInterrupted();i+=BatteryOptimizationPolicy.CHUNK)
            action.accept(new ArrayList<>(apps.subList(i,Math.min(i+BatteryOptimizationPolicy.CHUNK,apps.size()))));
    }

    static void execute(List<String> names,boolean exempt,boolean root){
        java.lang.Process shell=null;
        try{
            shell=new ProcessBuilder(BatteryOptimizationPolicy.command(names,exempt,root))
                    .redirectErrorStream(true).redirectOutput(new File("/dev/null")).start();
            shell.waitFor(root?25:8,TimeUnit.SECONDS);
        }catch(IOException|RuntimeException unavailable){/* The platform readback is decisive. */}
        catch(InterruptedException stopped){Thread.currentThread().interrupt();}
        finally{if(shell!=null)shell.destroyForcibly();}
    }
}
