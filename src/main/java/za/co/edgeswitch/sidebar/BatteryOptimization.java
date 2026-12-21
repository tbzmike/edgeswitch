package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageInfo;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.Process;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.TimeUnit;
import rikka.shizuku.Shizuku;

/** Foreground-only. Stores one local journal of verified optimization changes, not an app inventory. */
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
    static BatteryUndoJournal.Install identity(Context app,String name){
        if(!onlyUserApk(app,name,Process.myUid()))return null;
        try{
            PackageInfo info=app.getPackageManager().getPackageInfo(name,AppLaunch.MATCH_INACTIVE);
            return info.applicationInfo==null?null:new BatteryUndoJournal.Install(info.applicationInfo.uid,
                    info.firstInstallTime,info.lastUpdateTime,info.getLongVersionCode());
        }catch(PackageManager.NameNotFoundException|RuntimeException absent){return null;}
    }

    private static SharedPreferences undoPrefs(Context app){
        return app.getSharedPreferences("battery_optimization_undo",Context.MODE_PRIVATE);
    }
    private static BatteryUndoJournal lastChange(Context app){
        return BatteryUndoJournal.decode(undoPrefs(app).getString("last",null));
    }
    static boolean canUndo(Context app){return owner()&&lastChange(app)!=null;}
    private static boolean save(Context app,boolean applied,Map<String,BatteryUndoJournal.Install> packages){
        SharedPreferences.Editor edit=undoPrefs(app).edit();
        return (packages.isEmpty()?edit.remove("last"):edit.putString("last",
                new BatteryUndoJournal(applied,packages).encode())).commit();
    }

    private interface Action {
        Set<String> write(List<String> packages);
    }
    private interface Change {
        void apply(List<String> batch,Action write);
    }

    static Result run(Context app,boolean exempt){
        if(!owner())throw new IllegalStateException("Requires primary Android user");
        PowerManager power=app.getSystemService(PowerManager.class);
        List<String> all=inventory(app);
        Map<String,BatteryUndoJournal.Install> initial=new LinkedHashMap<>();
        for(String pkg:all){
            BatteryUndoJournal.Install install=identity(app,pkg);
            if(install!=null&&Boolean.valueOf(!exempt).equals(read(power,pkg)))initial.put(pkg,install);
        }
        Map<String,BatteryUndoJournal.Install> recorded=new LinkedHashMap<>();
        boolean[] started={false};
        apply(app,power,new ArrayList<>(initial.keySet()),exempt,(batch,write)->{
            // Compare the current setting and the same install at the write boundary.
            batch.removeIf(pkg->!initial.get(pkg).equals(identity(app,pkg))
                    ||!Boolean.valueOf(!exempt).equals(read(power,pkg)));
            if(batch.isEmpty()||Thread.currentThread().isInterrupted())return;
            if(!started[0]){
                // A process death during a new operation must not expose the old journal as its undo.
                if(!save(app,exempt,Collections.emptyMap()))throw new IllegalStateException("Battery journal unavailable");
                started[0]=true;
            }
            Set<String> changed=write.write(batch);
            for(String pkg:batch)
                if(changed.contains(pkg)&&initial.get(pkg).equals(identity(app,pkg))
                        &&Boolean.valueOf(exempt).equals(read(power,pkg)))recorded.put(pkg,initial.get(pkg));
            // An interrupted command produces no receipts. Keep only earlier acknowledged changes.
            if(!save(app,exempt,recorded))throw new IllegalStateException("Battery journal unavailable");
        });
        int verified=0;
        for(String pkg:all)if(onlyUserApk(app,pkg,Process.myUid())&&Boolean.valueOf(exempt).equals(read(power,pkg)))verified++;
        return new Result(all.size(),verified,recorded.size());
    }

    static final class UndoResult {
        final int total,restored,skipped;
        UndoResult(int total,int restored,int skipped){this.total=total;this.restored=restored;this.skipped=skipped;}
    }
    static UndoResult undo(Context app){
        if(!owner())throw new IllegalStateException("Requires primary Android user");
        BatteryUndoJournal journal=lastChange(app);
        if(journal==null)return new UndoResult(0,0,0);
        PowerManager power=app.getSystemService(PowerManager.class);
        List<String> all=new ArrayList<>(journal.packages.keySet());
        Set<String> restored=new HashSet<>(),skipped=new HashSet<>();
        apply(app,power,all,!journal.applied,(batch,write)->{
            batch.removeIf(pkg->{
                BatteryUndoJournal.Install installed=identity(app,pkg);
                Boolean current=read(power,pkg);
                if(!journal.packages.get(pkg).equals(installed)
                        ||Boolean.valueOf(!journal.applied).equals(current))skipped.add(pkg);
                return skipped.contains(pkg)||!journal.restore(pkg,installed,current);
            });
            if(batch.isEmpty()||Thread.currentThread().isInterrupted())return;
            Set<String> acknowledged=write.write(batch);
            for(String pkg:batch)
                if(acknowledged.contains(pkg)&&journal.packages.get(pkg).equals(identity(app,pkg))
                        &&Boolean.valueOf(!journal.applied).equals(read(power,pkg)))restored.add(pkg);
        });
        Map<String,BatteryUndoJournal.Install> remaining=new LinkedHashMap<>();
        for(String pkg:all){
            if(restored.contains(pkg))continue;
            BatteryUndoJournal.Install current=identity(app,pkg);
            Boolean state=read(power,pkg);
            if(skipped.contains(pkg)||!journal.packages.get(pkg).equals(current)
                    ||Boolean.valueOf(!journal.applied).equals(state))skipped.add(pkg);
            else remaining.put(pkg,journal.packages.get(pkg));
        }
        if(!save(app,journal.applied,remaining))throw new IllegalStateException("Battery journal unavailable");
        return new UndoResult(all.size(),restored.size(),skipped.size());
    }

    private static void apply(Context app,PowerManager power,List<String> packages,boolean exempt,Change change){
        BatteryOptimizationPolicy.applyInOrder(packages,exempt,p->read(power,p),(access,pending)->{
            switch(access){
                case ANDROID:
                    if(app.checkSelfPermission(DEVICE_POWER)==PackageManager.PERMISSION_GRANTED)
                        applyAndroid(app,pending,exempt,change);
                    break;
                case SHIZUKU:
                    if(ShizukuEnable.allowed())applyShizuku(app,pending,exempt,change);
                    break;
                case ROOT:
                    if(rootAllowed(app))forBatches(pending,batch->{
                        if(rootAllowed(app))change.apply(batch,names->execute(names,exempt,true));
                    });
                    break;
            }
        });
    }
    private static boolean rootAllowed(Context app){
        return AutoFreeze.rootFallback(app)||Ui.prefs(app).getBoolean(AppLaunch.ROOT_OPT_IN,false);
    }

    private static void applyAndroid(Context app,List<String> pending,boolean exempt,Change change){
        // The framework's bulk mutator is a SystemApi, not an ordinary runtime permission.
        // Do not bypass hidden API enforcement; if unavailable use the authorized next provider.
        if(android.os.Build.VERSION.SDK_INT<31)return;
        try{
            Class<?> type=Class.forName("android.os.PowerExemptionManager");
            Object manager=app.getSystemService(type);
            if(manager==null)return;
            java.lang.reflect.Method method=exempt?type.getMethod("addToPermanentAllowList",List.class)
                    :type.getMethod("removeFromPermanentAllowList",String.class);
            forBatches(pending,batch->change.apply(batch,names->{
                Set<String> result=new HashSet<>();
                try{
                    if(exempt){method.invoke(manager,names);result.addAll(names);}
                    else for(String pkg:names)try{method.invoke(manager,pkg);result.add(pkg);}
                         catch(java.lang.reflect.InvocationTargetException denied){/* Recheck below. */}
                }catch(ReflectiveOperationException|RuntimeException unavailable){/* Recheck below. */}
                return result;
            }));
        }catch(ReflectiveOperationException|RuntimeException unavailable){/* No public write capability. */}
    }

    private static void applyShizuku(Context app,List<String> packages,boolean exempt,Change change){
        Shizuku.UserServiceArgs args=new Shizuku.UserServiceArgs(new ComponentName(app,BatteryOptimizationService.class))
                .processNameSuffix("battery_optimization").tag("battery-"+android.os.SystemClock.elapsedRealtimeNanos()).version(2).daemon(false);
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
                change.apply(batch,names->{
                    try{return BatteryOptimizationService.update(binder,names,exempt);}
                    catch(android.os.RemoteException|RuntimeException failed){
                        service.set(null);
                        return Collections.emptySet();
                    }
                });
            });
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
        catch(RuntimeException unavailable){/* Root fallback can still be authorized. */}
        finally{try{Shizuku.unbindUserService(args,connection,true);}catch(RuntimeException ignored){}}
    }
    private static void forBatches(List<String> apps,java.util.function.Consumer<List<String>> action){
        for(int i=0;i<apps.size()&&!Thread.currentThread().isInterrupted();i+=BatteryOptimizationPolicy.CHUNK)
            action.accept(new ArrayList<>(apps.subList(i,Math.min(i+BatteryOptimizationPolicy.CHUNK,apps.size()))));
    }

    private static byte[] drain(InputStream pipe) throws IOException {
        // Always drain stdout so a noisy OEM command cannot deadlock in write().
        // Keep only a bounded prefix, larger than the maximum normal receipt batch.
        final int budget=16_384;
        try(InputStream source=pipe; ByteArrayOutputStream capture=new ByteArrayOutputStream()){
            byte[] buffer=new byte[2048];
            int n;
            while((n=source.read(buffer))!=-1){
                int remaining=budget-capture.size();
                if(remaining>0)capture.write(buffer,0,Math.min(remaining,n));
            }
            return capture.toByteArray();
        }
    }

    static Set<String> execute(List<String> names,boolean exempt,boolean root){
        java.lang.Process shell=null;
        FutureTask<byte[]> output=null;
        Set<String> receipts=new HashSet<>();
        try{
            shell=new ProcessBuilder(BatteryOptimizationPolicy.command(names,exempt,root))
                    .redirectErrorStream(true).start();
            InputStream pipe=shell.getInputStream();
            output=new FutureTask<>(()->drain(pipe));
            Thread reader=new Thread(output,"EdgeSwitch battery command output");
            reader.setDaemon(true);
            reader.start();
            if(!shell.waitFor(root?25:8,TimeUnit.SECONDS)||shell.exitValue()!=0)return receipts;
            String lines=new String(output.get(2,TimeUnit.SECONDS),java.nio.charset.StandardCharsets.UTF_8);
            String prefix=exempt?"Added: ":"Removed: ";
            int end=lines.lastIndexOf('\n');
            if(end<0)return receipts;
            for(String line:lines.substring(0,end).split("\n")){
                if(!line.startsWith(prefix))continue;
                String name=line.substring(prefix.length()).trim();
                if(names.contains(name))receipts.add(name);
            }
        }catch(IOException|ExecutionException|TimeoutException|RuntimeException unavailable){/* No reliable receipt. */}
        catch(InterruptedException stopped){Thread.currentThread().interrupt();}
        finally{
            if(shell!=null)shell.destroyForcibly();
            if(output!=null)output.cancel(true);
        }
        return receipts;
    }
}
