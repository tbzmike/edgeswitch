package za.co.edgeswitch.sidebar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** One optional process-level package listener shared by independent opt-in
 * features. No recurring task, permanent worker, app launch or engine call. */
final class NewInstallEvents {
    interface Consumer {
        void accept(Context app,List<PackageInfo> packages,Set<String> genuineAddPkgs);
    }
    private static final Object LOCK=new Object();
    private static final Map<String,Consumer> consumers=new LinkedHashMap<>();
    private static Context registered;
    private static Thread worker;
    private static boolean fullScan;
    private static final Set<String> added=new HashSet<>();
    private static final List<BroadcastReceiver.PendingResult> pending=new ArrayList<>();
    private static final BroadcastReceiver receiver=new BroadcastReceiver() {
        @Override public void onReceive(Context c,Intent event){
            if(event==null||!Intent.ACTION_PACKAGE_ADDED.equals(event.getAction())
                    ||event.getBooleanExtra(Intent.EXTRA_REPLACING,false)||event.getData()==null
                    ||!"package".equals(event.getData().getScheme()))return;
            String pkg=event.getData().getSchemeSpecificPart();
            if(pkg==null||pkg.isEmpty())return;
            request(c,pkg,goAsync());
        }
    };
    private NewInstallEvents() {}

    /** Register an enabled feature once per process and immediately reconcile
     * installs Android may have delivered while the process was unavailable.
     * Android modern target SDKs do not guarantee manifest PACKAGE_ADDED.
     * Registration is independent of sidebar idle catalog listeners. */
    static void sync(Context c,String id,boolean enabled,Consumer consumer) {
        Context app=c.getApplicationContext();
        boolean reconcile=false;
        synchronized(LOCK) {
            if(enabled){
                if(consumers.put(id,consumer)==null)reconcile=true;
            }else consumers.remove(id);
            if(!consumers.isEmpty()&&registered==null){
                IntentFilter f=new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
                f.addDataScheme("package");
                try{
                    if(Build.VERSION.SDK_INT>=33)app.registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED);
                    else app.registerReceiver(receiver,f);
                    registered=app;
                }catch(RuntimeException unavailable){
                    // A one-shot reconciliation remains available on reopen.
                }
                reconcile=true;
            }else if(consumers.isEmpty()&&registered!=null){
                try{registered.unregisterReceiver(receiver);}catch(RuntimeException ignored){}
                registered=null;
            }
        }
        if(reconcile)request(app,null,null);
    }
    private static void request(Context c,String pkg,BroadcastReceiver.PendingResult result) {
        final Context app=c.getApplicationContext();
        synchronized(LOCK){
            if(consumers.isEmpty()){
                if(result!=null)result.finish();
                return;
            }
            if(pkg==null)fullScan=true;else added.add(pkg);
            if(result!=null)pending.add(result);
            if(worker!=null)return;
            worker=new Thread(()->drain(app),"EdgeSwitch new install events");
            worker.start();
        }
    }
    private static void drain(Context c){
        for(;;){
            final Set<String> packages;
            final List<Consumer> active;
            final List<BroadcastReceiver.PendingResult> outcomes;
            final boolean scan;
            synchronized(LOCK){
                if(!fullScan&&added.isEmpty()){worker=null;return;}
                scan=fullScan;fullScan=false;
                packages=new HashSet<>(added);added.clear();
                active=new ArrayList<>(consumers.values());
                outcomes=new ArrayList<>(pending);pending.clear();
            }
            try{
                if(!active.isEmpty()){
                    List<PackageInfo> info=new ArrayList<>();
                    PackageManager pm=c.getPackageManager();
                    if(scan)info.addAll(pm.getInstalledPackages(AppLaunch.MATCH_INACTIVE));
                    else for(String pkg:packages)try{
                        info.add(pm.getPackageInfo(pkg,AppLaunch.MATCH_INACTIVE));
                    }catch(PackageManager.NameNotFoundException disappeared){}
                    List<PackageInfo> immutable=Collections.unmodifiableList(info);
                    Set<String> verified=Collections.unmodifiableSet(packages);
                    for(Consumer consumer:active)try{
                        consumer.accept(c,immutable,verified);
                    }catch(RuntimeException failed){
                        android.util.Log.w("EdgeSwitch","New install feature could not update",failed);
                    }
                }
            }catch(RuntimeException unavailable){
                android.util.Log.w("EdgeSwitch","Could not reconcile new installs",unavailable);
            }finally{
                for(BroadcastReceiver.PendingResult result:outcomes)result.finish();
            }
        }
    }
}
