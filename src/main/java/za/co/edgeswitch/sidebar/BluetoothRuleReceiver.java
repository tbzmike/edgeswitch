package za.co.edgeswitch.sidebar;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** One protected system listener for enabled rules and panel profiles while the sidebar runs. */
final class BluetoothRuleReceiver extends BroadcastReceiver {
    private final Context app;
    // Shared only by the automatic freeze and Bluetooth-rule workers, never the UI.
    static final Object APP_CHANGE_LOCK = new Object();
    private static volatile BluetoothRuleReceiver active;
    private volatile Set<String> protectedApps=java.util.Collections.emptySet();
    private int profileQueryGeneration;
    static boolean protects(Context c,String pkg){
        BluetoothRuleReceiver receiver=active;
        return AutoFreeze.prefs(c).getBoolean(AutoFreeze.KEEP_BLUETOOTH,true)
                &&receiver!=null&&!receiver.closed&&receiver.radioOn&&BluetoothRules.permitted(c)
                &&receiver.protectedApps.contains(pkg);
    }
    private void refreshProtection(){
        Set<String> next=new HashSet<>();
        synchronized(sessions){
            for(Map.Entry<String,Session> entry:sessions.entrySet()){
                if(entry.getValue().transports==0)continue;
                BluetoothRules.Rule rule=BluetoothRules.load(app,entry.getKey());
                if(rule!=null)next.addAll(rule.connect);
            }
            protectedApps=java.util.Collections.unmodifiableSet(next);
        }
    }
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(0,1,1,TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(24),task->new Thread(task,"EdgeSwitch Bluetooth rule"));
    private final Map<String,Session> sessions=new HashMap<>();
    private final BluetoothPanelProfilePolicy profileLinks=new BluetoothPanelProfilePolicy();
    private final SharedPreferences.OnSharedPreferenceChangeListener profileChanges=(p,key)->update();
    private BluetoothPanelProfiles.Profile activeProfile;
    private Set<String> profileAddresses=java.util.Collections.emptySet();
    private Set<String> watched=java.util.Collections.emptySet();
    private final SharedPreferences.OnSharedPreferenceChangeListener changes=(p,key)->{
        if(BluetoothRules.isRuleKey(key)){
            synchronized(sessions){
                if(key==null)sessions.clear();
                else {
                    String id=BluetoothRules.ruleId(key);
                    Session prior=sessions.remove(id);
                    if(prior!=null&&prior.transports!=0&&BluetoothRules.load(appContext(),id)!=null){
                        Session replacement=new Session();
                        replacement.transports=prior.transports;
                        replacement.thawed.putAll(prior.thawed);
                        replacement.thawed.keySet().retainAll(BluetoothRules.load(appContext(),id).connect);
                        sessions.put(id,replacement);
                    }
                }
            }
            refreshProtection();
            update();
            // Re-evaluate a changed rule while already connected, including newly selected apps.
            if(key!=null){
                String id=BluetoothRules.ruleId(key);
                BluetoothRules.Rule rule=BluetoothRules.load(appContext(),id);
                Session session;
                long stamp;
                synchronized(sessions){
                    session=sessions.get(id);
                    stamp=session==null?0:++session.change;
                }
                if(rule!=null&&session!=null&&session.transports!=0){
                    try{worker.execute(()->run(rule,session,stamp,true));}
                    catch(java.util.concurrent.RejectedExecutionException ignored){}
                }
            }
            sleepChanged();
        }
    };
    private final Runnable onSleepStateChanged,onPanelProfileChanged;
    private Context appContext(){return app;}
    private boolean registered,stateRegistered;
    private volatile boolean radioOn;
    private final BroadcastReceiver adapterState=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(i!=null&&BluetoothAdapter.ACTION_STATE_CHANGED.equals(i.getAction()))
                setAdapterState(i.getIntExtra(BluetoothAdapter.EXTRA_STATE,BluetoothAdapter.ERROR));
        }
    };
    private volatile boolean closed;

    private static final class Session {
        int transports;
        long change;
        // Only packages successfully thawed by this connection, with their original freezer.
        final Map<String,Boolean> thawed=new java.util.concurrent.ConcurrentHashMap<>();
    }

    BluetoothRuleReceiver(Context context,Runnable onSleepStateChanged){
        this(context,onSleepStateChanged,()->{});
    }

    BluetoothRuleReceiver(Context context,Runnable onSleepStateChanged,Runnable onPanelProfileChanged){
        app=context.getApplicationContext();
        this.onSleepStateChanged=onSleepStateChanged;
        this.onPanelProfileChanged=onPanelProfileChanged;
        BluetoothRules.prefs(app).registerOnSharedPreferenceChangeListener(changes);
        BluetoothPanelProfiles.prefs(app).registerOnSharedPreferenceChangeListener(profileChanges);
        active=this;
        update();
    }

    BluetoothPanelProfiles.Profile panelProfile(){
        return !closed&&radioOn&&BluetoothRules.permitted(app)?activeProfile:null;
    }
    private void updatePanelProfile(){
        String id=radioOn?profileLinks.active(profileAddresses):null;
        BluetoothPanelProfiles.Profile next=BluetoothPanelProfiles.load(app,id);
        if(java.util.Objects.equals(activeProfile,next))return;
        activeProfile=next;
        if(!closed)onPanelProfileChanged.run();
    }

    private void sleepChanged(){if(!closed)onSleepStateChanged.run();}

    boolean blocksSleep(){
        if(!radioOn||!BluetoothRules.permitted(app))return false;
        synchronized(sessions){
            for(Session session:sessions.values())if(session.transports!=0)return true;
        }
        return false;
    }

    private void registerSystem(BroadcastReceiver receiver,IntentFilter filter){
        // The Android Bluetooth service runs under a privileged UID of its own.
        String sender="android.permission.BLUETOOTH_PRIVILEGED";
        if(Build.VERSION.SDK_INT>=33)app.registerReceiver(receiver,filter,sender,null,Context.RECEIVER_EXPORTED);
        else app.registerReceiver(receiver,filter,sender,null);
    }

    private void update(){
        profileAddresses=closed?java.util.Collections.emptySet():new HashSet<>(BluetoothPanelProfiles.addresses(app));
        watched=new HashSet<>(BluetoothRules.addresses(app));
        watched.addAll(profileAddresses);
        profileLinks.retain(watched);
        boolean want=!closed&&BluetoothRules.permitted(app)&&!watched.isEmpty();
        if(want!=stateRegistered){
            if(!want){
                app.unregisterReceiver(adapterState);
                stateRegistered=false;
            }else{
                try{
                    registerSystem(adapterState,new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED));
                    stateRegistered=true;
                    BluetoothManager manager=app.getSystemService(BluetoothManager.class);
                    BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
                    radioOn=adapter!=null&&adapter.isEnabled();
                }catch(RuntimeException unavailable){radioOn=false;}
            }
        }
        if(!want){
            radioOn=false;
            ++profileQueryGeneration;
            profileLinks.clear();
            synchronized(sessions){sessions.clear();}
            protectedApps=java.util.Collections.emptySet();
        }
        else refreshProtection();
        listenForLinks(want&&stateRegistered&&radioOn);
        updatePanelProfile();
        if(want&&registered&&radioOn)recoverConnectedAudio();
    }

    // A car may already be connected when EdgeSwitch restarts or the rule is added.
    // Public profile APIs provide a one-shot snapshot; no scan, poll or persistent proxy.
    private void recoverConnectedAudio(){
        final int generation=++profileQueryGeneration;
        BluetoothManager manager=app.getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
        if(adapter==null)return;
        for(int profile:new int[]{BluetoothProfile.A2DP,BluetoothProfile.HEADSET}){
            try{
                adapter.getProfileProxy(app,new BluetoothProfile.ServiceListener(){
                    @Override public void onServiceConnected(int type,BluetoothProfile proxy){
                        try{
                            if(closed||!radioOn||generation!=profileQueryGeneration||!BluetoothRules.permitted(app))return;
                            for(BluetoothDevice device:proxy.getConnectedDevices()){
                                String id=BluetoothRulePolicy.address(device.getAddress());
                                if(id!=null&&watched.contains(id)&&device.getBondState()==BluetoothDevice.BOND_BONDED){
                                    synchronized(sessions){
                                        Session session=sessions.get(id);
                                        if(session!=null&&session.transports!=0)continue;
                                    }
                                    onLink(id,1,true);
                                }
                            }
                        }catch(RuntimeException unavailable){}
                        finally{try{adapter.closeProfileProxy(type,proxy);}catch(RuntimeException ignored){}}
                    }
                    @Override public void onServiceDisconnected(int type){}
                },profile);
            }catch(RuntimeException unavailable){}
        }
    }

    private void listenForLinks(boolean want){
        if(want==registered)return;
        if(!want){app.unregisterReceiver(this);registered=false;return;}
        IntentFilter filter=new IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED);
        filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        filter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        try{registerSystem(this,filter);registered=true;}
        catch(SecurityException unavailable){registered=false;}
    }

    private void setAdapterState(int state){
        if(closed||!stateRegistered)return;
        if(state==BluetoothAdapter.STATE_ON){
            radioOn=true;
            listenForLinks(true);
            recoverConnectedAudio();
        }else if(state==BluetoothAdapter.STATE_OFF){
            radioOn=false;
            ++profileQueryGeneration;
            protectedApps=java.util.Collections.emptySet();
            listenForLinks(false);
            profileLinks.clear();
            // Treat a switched-off radio as disconnecting all observed devices,
            // even on builds that omit the final ACL disconnect broadcast.
            List<String> disconnected=new ArrayList<>();
            synchronized(sessions){
                for(Map.Entry<String,Session> entry:sessions.entrySet())
                    if(entry.getValue().transports!=0){
                        entry.getValue().transports=4;
                        disconnected.add(entry.getKey());
                    }
            }
            for(String id:disconnected)onLink(id,0,false);
        }
        updatePanelProfile();
        sleepChanged();
    }

    void close(){
        closed=true;
        ++profileQueryGeneration;
        protectedApps=java.util.Collections.emptySet();
        if(active==this)active=null;
        BluetoothRules.prefs(app).unregisterOnSharedPreferenceChangeListener(changes);
        BluetoothPanelProfiles.prefs(app).unregisterOnSharedPreferenceChangeListener(profileChanges);
        update();
        synchronized(sessions){sessions.clear();}
        worker.shutdownNow();
    }
    @Override public void onReceive(Context context,Intent intent){
        if(closed||!radioOn||intent==null||!BluetoothRules.permitted(app))return;
        String action=intent.getAction();
        boolean connect=BluetoothDevice.ACTION_ACL_CONNECTED.equals(action);
        boolean unpaired=BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(action)
                &&intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE,BluetoothDevice.ERROR)==BluetoothDevice.BOND_NONE;
        if(!connect&&!BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(action)&&!unpaired)return;
        try{
            BluetoothDevice device=Build.VERSION.SDK_INT>=33
                    ?intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE,BluetoothDevice.class)
                    :intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if(device==null)return;
            String id=BluetoothRulePolicy.address(device.getAddress());
            if(id==null)return;
            if(unpaired){
                profileLinks.remove(id);updatePanelProfile();
                synchronized(sessions){Session old=sessions.get(id);if(old!=null&&old.transports!=0)old.transports=4;}
                onLink(id,0,false);
                return;
            }
            if(device.getBondState()!=BluetoothDevice.BOND_BONDED)return;
            onLink(id,intent.getIntExtra("android.bluetooth.device.extra.TRANSPORT",0),connect);
        }catch(RuntimeException unavailable){/* Permission or device changed before delivery. */}
    }
    private void onLink(String id,int transport,boolean connect){
        if(radioOn&&watched.contains(id)){
            profileLinks.link(id,transport,connect);
            updatePanelProfile();
        }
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
        refreshProtection();
        sleepChanged();
        try{worker.execute(()->run(rule,session,stamp,connect));}
        catch(java.util.concurrent.RejectedExecutionException busy){/* User can see the last completed event. */}
    }
    private boolean current(BluetoothRules.Rule rule,Session session,long stamp){
        if(closed||Thread.currentThread().isInterrupted()||!BluetoothRules.permitted(app))return false;
        synchronized(sessions){
            if(sessions.get(rule.id)!=session||session.change!=stamp)return false;
        }
        return BluetoothRules.unchanged(app,rule);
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
        // A large app list may take longer than an exception snapshot. Do not
        // silently stop it partway through; edits and newer device events cancel it.
        java.util.function.BooleanSupplier allowed=()->current(rule,session,stamp);
        int changed=0, skipped=0;
        try{
            if(connect||rule.disconnect==BluetoothRulePolicy.ENABLE_OTHER){
                if(!connect)session.thawed.clear();
                List<String> targets=connect?rule.connect:rule.other;
                try(ShizukuRecents access=!targets.isEmpty()&&ShizukuEnable.automaticAllowed(app)
                        ?new ShizukuRecents(app,"bluetooth"):null){
                    boolean shizukuReady=access!=null&&access.connected(35000);
                    for(String pkg:targets) {
                        if(!allowed.getAsBoolean())break;
                        synchronized(APP_CHANGE_LOCK){
                            if(!allowed.getAsBoolean())break;
                            if(EnableRules.enabled(app,pkg))continue;
                            boolean dhizuku=DhizukuFreezer.owns(app,pkg);
                            if(change(pkg,false,dhizuku,access,shizukuReady,allowed)){
                                changed++;
                                if(connect)session.thawed.put(pkg,dhizuku);
                            }else skipped++;
                        }
                    }
                }
            }else if(rule.disconnect==BluetoothRulePolicy.RESTORE){
                List<String> targets=new ArrayList<>(session.thawed.keySet());
                if(!targets.isEmpty())try(ShizukuRecents access=ShizukuEnable.automaticAllowed(app)
                        ?new ShizukuRecents(app,"bluetooth"):null){
                    targets.removeIf(pkg->neededByOtherDevice(rule.id,pkg)||!EnableRules.enabled(app,pkg));
                    java.util.Set<String> requested=new java.util.HashSet<>(targets);
                    long deadline=SystemClock.elapsedRealtime()+45_000L;
                    AutoFreeze.ExceptionSnapshot exceptions=AutoFreeze.ruleExceptions(app,requested,access,deadline,allowed);
                    boolean shizukuReady=exceptions.error==null&&access!=null&&access.connected(
                            Math.max(0,deadline-SystemClock.elapsedRealtime()));
                    if(exceptions.error!=null)skipped+=targets.size();
                    else for(String pkg:targets){
                        if(!allowed.getAsBoolean())break;
                        if(!AutoFreeze.safeState(app)||neededByOtherDevice(rule.id,pkg)
                                ||AutoFreezePolicy.exceptionFor(pkg,exceptions.foreground,exceptions.notifications)
                                    !=AutoFreezePolicy.ExceptionRule.NONE){skipped++;continue;}
                        synchronized(APP_CHANGE_LOCK){
                            if(protects(app,pkg)){skipped++;continue;}
                            if(change(pkg,true,Boolean.TRUE.equals(session.thawed.get(pkg)),access,shizukuReady,allowed))changed++;
                            else skipped++;
                        }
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
                           boolean shizukuReady,java.util.function.BooleanSupplier allowed) throws InterruptedException {
        AccessibilityKeepAlive.Freeze keep=dhizuku?null:AccessibilityKeepAlive.beforeFreeze(app,pkg,freeze);
        boolean confirmed=false;
        try{return confirmed=changeRaw(pkg,freeze,dhizuku,access,shizukuReady,allowed);}
        finally{AccessibilityKeepAlive.afterChange(app,pkg,keep,freeze,confirmed);}
    }
    private boolean changeRaw(String pkg,boolean freeze,boolean dhizuku,ShizukuRecents access,
                           boolean shizukuReady,java.util.function.BooleanSupplier allowed) throws InterruptedException {
        if(!allowed.getAsBoolean()||!EnableRules.valid(app,pkg)||freeze&&(UseOnceSession.owns(app,pkg)||EnableCommand.providerProtected(pkg)))return false;
        java.util.function.BooleanSupplier permitted=()->allowed.getAsBoolean()&&(!freeze||!UseOnceSession.owns(app,pkg)&&!protects(app,pkg));
        boolean ok;
        if(dhizuku){
            ok=DhizukuFreezer.change(app,pkg,null,freeze,permitted);
        }else{
            PackageManager pm=app.getPackageManager();
            ApplicationInfo info;
            try{info=pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);}
            catch(PackageManager.NameNotFoundException gone){return false;}
            if(!AutoFreeze.manageable(app,info)||freeze&&(AutoFreeze.system(info)
                    ||AppLaunch.isDisabled(pm,info)))return false;
            if(!permitted.getAsBoolean()||freeze&&!AutoFreeze.safeState(app))return false;
            if(access!=null){
                if(!shizukuReady||!permitted.getAsBoolean()||freeze&&!AutoFreeze.safeState(app))return false;
                ok=access.setFrozenDetailed(pkg,freeze,0,permitted).confirmed();
            }else if(Ui.prefs(app).getBoolean(AppLaunch.ROOT_OPT_IN,false)){
                int uid=android.os.Process.myUid();
                ok=PackageMutation.perform(app,pkg,freeze,permitted,()->PackageMutation.run(
                        freeze?EnableCommand.freezePackage(pkg,uid):EnableCommand.forPackage(pkg,uid),2000)).confirmed();
            }else return false;
        }
        boolean verified=ok&&EnableRules.enabled(app,pkg)!=freeze;
        if(verified)AutoFreeze.rememberChanged(app,pkg);
        return verified;
    }
}
