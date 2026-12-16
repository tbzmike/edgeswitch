package za.co.edgeswitch.sidebar;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Listens only while the existing sidebar is running and there is a saved rule. */
final class BluetoothRuleReceiver extends BroadcastReceiver {
    private final Context app;
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(0,1,1,TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(24),task->new Thread(task,"EdgeSwitch Bluetooth rule"));
    private final Map<String,Session> sessions=new HashMap<>();
    private final SharedPreferences.OnSharedPreferenceChangeListener changes=(p,key)->{
        if(BluetoothRules.isRuleKey(key)){
            synchronized(sessions){
                if(key==null)sessions.clear();
                else sessions.remove(BluetoothRules.ruleId(key));
            }
            update();
        }
    };
    private boolean registered;
    private volatile boolean closed;

    private static final class Session {
        int transports;
        long change;
        // Only packages successfully thawed by this connection, with their original freezer.
        final Map<String,Boolean> thawed=new LinkedHashMap<>();
    }

    BluetoothRuleReceiver(Context context){
        app=context.getApplicationContext();
        BluetoothRules.prefs(app).registerOnSharedPreferenceChangeListener(changes);
        update();
    }
    private void update(){
        boolean want=!closed&&BluetoothRules.permitted(app)&&!BluetoothRules.addresses(app).isEmpty();
        if(want==registered)return;
        if(!want){app.unregisterReceiver(this);registered=false;return;}
        IntentFilter filter=new IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED);
        filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        try{
            // Android's Bluetooth service runs under its own UID. Restrict senders to
            // the system-only Bluetooth permission in addition to the protected actions.
            String sender="android.permission.BLUETOOTH_PRIVILEGED";
            if(Build.VERSION.SDK_INT>=33)app.registerReceiver(this,filter,sender,null,Context.RECEIVER_EXPORTED);
            else app.registerReceiver(this,filter,sender,null);
            registered=true;
        }catch(SecurityException unavailable){registered=false;}
    }
    void close(){
        closed=true;
        BluetoothRules.prefs(app).unregisterOnSharedPreferenceChangeListener(changes);
        update();
        synchronized(sessions){sessions.clear();}
        worker.shutdownNow();
    }
    @Override public void onReceive(Context context,Intent intent){
        if(closed||intent==null||!BluetoothRules.permitted(app))return;
        String action=intent.getAction();
        boolean connect=BluetoothDevice.ACTION_ACL_CONNECTED.equals(action);
        if(!connect&&!BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(action))return;
        try{
            BluetoothDevice device=Build.VERSION.SDK_INT>=33
                    ?intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE,BluetoothDevice.class)
                    :intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if(device==null||device.getBondState()!=BluetoothDevice.BOND_BONDED)return;
            String id=BluetoothRulePolicy.address(device.getAddress());
            if(id==null)return;
            onLink(id,intent.getIntExtra("android.bluetooth.device.extra.TRANSPORT",0),connect);
        }catch(RuntimeException unavailable){/* Permission or device changed before delivery. */}
    }
    private void onLink(String id,int transport,boolean connect){
        BluetoothRules.Rule rule=BluetoothRules.load(app,id);
        if(rule==null)return;
        Session session;
        long stamp;
        synchronized(sessions){
            session=sessions.computeIfAbsent(id,k->new Session());
            int previous=session.transports;
            session.transports=BluetoothRulePolicy.update(previous,transport,connect);
            if((previous==0)==(session.transports==0))return;
            stamp=++session.change;
        }
        try{worker.execute(()->run(rule,session,stamp,connect));}
        catch(java.util.concurrent.RejectedExecutionException busy){/* User can see the last completed event. */}
    }
    private boolean current(BluetoothRules.Rule rule,Session session,long stamp){
        if(closed||Thread.currentThread().isInterrupted()||!BluetoothRules.permitted(app))return false;
        synchronized(sessions){
            if(sessions.get(rule.id)!=session||session.change!=stamp)return false;
        }
        BluetoothRules.Rule latest=BluetoothRules.load(app,rule.id);
        return latest!=null&&latest.disconnect==rule.disconnect&&latest.connect.equals(rule.connect)
                &&latest.other.equals(rule.other);
    }
    private boolean neededByOtherDevice(String device,String pkg){
        synchronized(sessions){
            for(Map.Entry<String,Session> entry:sessions.entrySet()){
                if(entry.getKey().equals(device)||entry.getValue().transports==0)continue;
                BluetoothRules.Rule other=BluetoothRules.load(app,entry.getKey());
                if(other!=null&&other.connect.contains(pkg))return true;
            }
        }
        return false;
    }
    private void run(BluetoothRules.Rule rule,Session session,long stamp,boolean connect){
        if(!current(rule,session,stamp))return;
        long deadline=SystemClock.elapsedRealtime()+45_000L;
        java.util.function.BooleanSupplier allowed=()->current(rule,session,stamp)
                &&SystemClock.elapsedRealtime()<deadline;
        int changed=0, skipped=0;
        try{
            if(connect||rule.disconnect==BluetoothRulePolicy.ENABLE_OTHER){
                if(!connect)session.thawed.clear();
                List<String> targets=connect?rule.connect:rule.other;
                try(ShizukuRecents access=ShizukuEnable.automaticAllowed(app)
                        ?new ShizukuRecents(app,"bluetooth"):null){
                    for(String pkg:targets) {
                        if(!allowed.getAsBoolean())break;
                        if(EnableRules.enabled(app,pkg))continue;
                        boolean dhizuku=DhizukuFreezer.owns(app,pkg);
                        if(change(pkg,false,dhizuku,access,allowed)){
                            changed++;
                            if(connect)session.thawed.put(pkg,dhizuku);
                        }else skipped++;
                    }
                }
            }else if(rule.disconnect==BluetoothRulePolicy.RESTORE){
                List<String> targets=new ArrayList<>(session.thawed.keySet());
                if(!targets.isEmpty())try(ShizukuRecents access=ShizukuEnable.automaticAllowed(app)
                        ?new ShizukuRecents(app,"bluetooth"):null){
                    targets.removeIf(pkg->neededByOtherDevice(rule.id,pkg)||!EnableRules.enabled(app,pkg));
                    java.util.Set<String> requested=new java.util.HashSet<>(targets);
                    AutoFreeze.ExceptionSnapshot exceptions=AutoFreeze.ruleExceptions(app,requested,access,deadline,allowed);
                    if(exceptions.error!=null)skipped+=targets.size();
                    else for(String pkg:targets){
                        if(!allowed.getAsBoolean())break;
                        if(!AutoFreeze.safeState(app)||neededByOtherDevice(rule.id,pkg)
                                ||AutoFreezePolicy.exceptionFor(pkg,exceptions.foreground,exceptions.notifications)
                                    !=AutoFreezePolicy.ExceptionRule.NONE){skipped++;continue;}
                        if(change(pkg,true,Boolean.TRUE.equals(session.thawed.get(pkg)),access,allowed))changed++;
                        else skipped++;
                    }
                }
                if(current(rule,session,stamp))session.thawed.clear();
            }else session.thawed.clear();
            if(current(rule,session,stamp))BluetoothRules.status(app,rule.id,
                    (connect?"Connected":"Disconnected")+": "+changed+
                    (!connect&&rule.disconnect==BluetoothRulePolicy.RESTORE?" refrozen":" enabled")
                    +(skipped>0?" · "+skipped+" skipped (protected or access unavailable)":"")+".");
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
        catch(RuntimeException unavailable){
            if(current(rule,session,stamp))BluetoothRules.status(app,rule.id,"Couldn’t complete rule. Check app-enable access.");
        }
    }
    private boolean change(String pkg,boolean freeze,boolean dhizuku,ShizukuRecents access,
                           java.util.function.BooleanSupplier allowed) throws InterruptedException {
        if(!allowed.getAsBoolean()||!EnableRules.valid(app,pkg))return false;
        boolean ok;
        if(dhizuku){
            ok=DhizukuFreezer.change(app,pkg,null,freeze,allowed);
        }else{
            PackageManager pm=app.getPackageManager();
            ApplicationInfo info;
            try{info=pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);}
            catch(PackageManager.NameNotFoundException gone){return false;}
            if(!AutoFreeze.manageable(app,info)||freeze&&(AutoFreeze.system(info)
                    ||AppLaunch.isDisabled(pm,info)))return false;
            if(!allowed.getAsBoolean()||freeze&&!AutoFreeze.safeState(app))return false;
            if(access!=null){
                if(!access.connected(35000)||!allowed.getAsBoolean()||freeze&&!AutoFreeze.safeState(app))return false;
                ok=access.setFrozen(pkg,freeze,0);
            }else if(Ui.prefs(app).getBoolean(AppLaunch.ROOT_OPT_IN,false)){
                int uid=android.os.Process.myUid();
                ok=AutoFreeze.runCommand(freeze?EnableCommand.freezePackage(pkg,uid)
                        :EnableCommand.forPackage(pkg,uid),false);
            }else return false;
        }
        boolean verified=ok&&EnableRules.enabled(app,pkg)!=freeze;
        if(verified)AutoFreeze.rememberChanged(pkg);
        return verified;
    }
}
