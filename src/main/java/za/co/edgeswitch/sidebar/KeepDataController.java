package za.co.edgeswitch.sidebar;

import android.content.*;
import android.database.ContentObserver;
import android.os.*;
import android.provider.Settings;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import rikka.shizuku.Shizuku;

/** Independent mobile-data guard hosted by the same foreground monitor. */
final class KeepDataController {
    private final KeepLocationService host;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable observe=this::observe;
    private final Shizuku.OnBinderReceivedListener received=()->main.post(this::schedule);
    private final Shizuku.OnBinderDeadListener dead=()->main.post(this::schedule);
    private final Shizuku.OnRequestPermissionResultListener permission=(id,r)->main.post(this::schedule);
    private final ContentObserver setting=new ContentObserver(main){
        @Override public void onChange(boolean self){dataSettingChanged(null);}
        @Override public void onChange(boolean self,android.net.Uri uri){dataSettingChanged(uri);}
    };
    private void dataSettingChanged(android.net.Uri uri){
        try{
            if(active&&!disposed&&episodeSub>=0&&episodeSub==SubscriptionManager.getDefaultDataSubscriptionId()
                    &&(uri==null||uri.equals(Settings.Global.getUriFor("mobile_data"))
                    ||uri.equals(Settings.Global.getUriFor("mobile_data"+episodeSub)))){
                Boolean actual=read(episodeSub);
                if(Boolean.TRUE.equals(actual)){attempts=0;latched=false;clearNetworkWindow();}
                else if(Boolean.FALSE.equals(actual))offEvents++;
            }
        }catch(RuntimeException unavailable){}
        schedule();
    }
    private final BroadcastReceiver changed=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){schedule();}
    };
    private volatile boolean active,disposed;
    private volatile long revision;
    private boolean listening, verifying, latched, sawAirplane;
    private int networkChecks;
    private long networkDeadline;
    private int attempts, subscribed=-2, episodeSub=-1;
    private long offEvents;
    private Binding binding;
    private Thread worker;
    KeepDataController(KeepLocationService service){host=service;}
    boolean busy(){return worker!=null;}
    void sync(){
        if(disposed)return;
        if(!KeepLocationService.dataEnabled(host)||!KeepLocationService.canStart()){
            active=false;revision++;verifying=false;clearNetworkWindow();main.removeCallbacks(observe);unlisten();
            if(binding!=null)binding.close();
            if(worker!=null){worker.interrupt();status("Stopping… waiting for previous SIM operation.");}
            else status(KeepLocationService.DATA_OFF);
            return;
        }
        if(!active){
            active=true;revision++;attempts=0;latched=false;episodeSub=-1;sawAirplane=false;clearNetworkWindow();
            if(!listen()){active=false;status("Android did not allow mobile-data observation. Toggle off and on to retry.");return;}
        }
        schedule();
    }
    void dispose(){disposed=true;active=false;revision++;main.removeCallbacksAndMessages(null);unlisten();if(binding!=null)binding.close();if(worker!=null)worker.interrupt();}
    private boolean current(long token){
        return !disposed&&active&&revision==token&&KeepLocationService.dataEnabled(host)&&!Thread.currentThread().isInterrupted();
    }
    private boolean listen(){
        if(listening)return true;
        try{
            IntentFilter filter=new IntentFilter(Intent.ACTION_AIRPLANE_MODE_CHANGED);
            filter.addAction("android.intent.action.ACTION_DEFAULT_DATA_SUBSCRIPTION_CHANGED");
            filter.addAction("android.intent.action.SIM_STATE_CHANGED");
            filter.addAction("android.intent.action.SERVICE_STATE");
            if(Build.VERSION.SDK_INT>=33)host.registerReceiver(changed,filter,Context.RECEIVER_EXPORTED);else host.registerReceiver(changed,filter);
            observeSettings(SubscriptionManager.getDefaultDataSubscriptionId());
            Shizuku.addBinderReceivedListener(received);Shizuku.addBinderDeadListener(dead);Shizuku.addRequestPermissionResultListener(permission);
            listening=true;return true;
        }catch(RuntimeException unable){unlisten();return false;}
    }
    private void observeSettings(int sub){
        if(sub==subscribed)return;
        try{host.getContentResolver().unregisterContentObserver(setting);}catch(RuntimeException ignored){}
        for(String key:new String[]{"mobile_data","multi_sim_data_call",Settings.Global.AIRPLANE_MODE_ON})
            host.getContentResolver().registerContentObserver(Settings.Global.getUriFor(key),false,setting);
        if(sub>=0)host.getContentResolver().registerContentObserver(Settings.Global.getUriFor("mobile_data"+sub),false,setting);
        subscribed=sub;
    }
    private void unlisten(){
        try{host.unregisterReceiver(changed);}catch(RuntimeException ignored){}
        try{host.getContentResolver().unregisterContentObserver(setting);}catch(RuntimeException ignored){}
        Shizuku.removeBinderReceivedListener(received);Shizuku.removeBinderDeadListener(dead);Shizuku.removeRequestPermissionResultListener(permission);
        subscribed=-2;listening=false;
    }
    private void schedule(){if(active&&!disposed&&KeepLocationService.dataEnabled(host)){main.removeCallbacks(observe);main.postDelayed(observe,300);}}
    private void status(String text){host.dataStatusChanged(text);}
    private boolean restricted(){
        try{UserManager user=host.getSystemService(UserManager.class);return user==null||user.isManagedProfile()||user.hasUserRestriction(UserManager.DISALLOW_CONFIG_MOBILE_NETWORKS);}
        catch(RuntimeException denied){return true;}
    }
    private boolean airplane(){return Settings.Global.getInt(host.getContentResolver(),Settings.Global.AIRPLANE_MODE_ON,0)!=0;}
    private Boolean read(int sub){
        try{TelephonyManager phone=host.getSystemService(TelephonyManager.class);return phone==null||sub<0?null:phone.createForSubscriptionId(sub).isDataEnabled();}
        catch(RuntimeException missing){return null;}
    }
    private void clearNetworkWindow(){networkChecks=0;networkDeadline=0;}
    private void noteAirplane(){sawAirplane=true;clearNetworkWindow();}
    private void networkRetry(long token){
        // Only a known airplane OFF transition gets three delayed registration
        // checks. A missing SIM, actual roaming, lost authority or policy denial
        // never arms this window, and an off switch cancels pending callbacks.
        if(!current(token)||airplane()||restricted()||!host.authority()
                ||networkChecks>=3||SystemClock.elapsedRealtime()>=networkDeadline){clearNetworkWindow();return;}
        long delay=1500L<<networkChecks++;
        main.removeCallbacks(observe);main.postDelayed(observe,delay);
    }
    private void observe(){
        long token=revision;if(!current(token)||binding!=null||worker!=null||verifying)return;
        final int sub=SubscriptionManager.getDefaultDataSubscriptionId();
        try{observeSettings(sub);}catch(RuntimeException denied){status("Mobile data state observation unavailable.");return;}
        if(sub!=episodeSub){episodeSub=sub;attempts=0;latched=false;clearNetworkWindow();}
        if(airplane()){noteAirplane();status("Paused · airplane mode. No setting changed.");return;}
        if(sawAirplane){sawAirplane=false;networkChecks=0;networkDeadline=SystemClock.elapsedRealtime()+30000L;}
        if(restricted()){clearNetworkWindow();status("Paused · Android administrator restriction.");return;}
        if(sub<0){clearNetworkWindow();status("Paused · no confirmed default data SIM.");return;}
        if(!host.authority()){clearNetworkWindow();status("Waiting for authorized built-in Shizuku.");return;}
        Boolean on=read(sub);
        if(Boolean.TRUE.equals(on)){attempts=0;latched=false;clearNetworkWindow();status("Active · mobile data switch on.");return;}
        try{
            int activeSub=SubscriptionManager.getActiveDataSubscriptionId();
            if(activeSub>=0&&activeSub!=sub){clearNetworkWindow();status("Paused · active/default data SIM could not be verified.");return;}
            TelephonyManager base=host.getSystemService(TelephonyManager.class);
            if(base!=null){TelephonyManager phone=base.createForSubscriptionId(sub);
                if(phone.isNetworkRoaming()){
                    clearNetworkWindow();status("Paused · roaming. No data setting changed.");return;
                }
                if(phone.getNetworkOperator().isEmpty()){
                    status("Paused · network registration pending. No data setting changed.");networkRetry(token);return;
                }}
        }catch(RuntimeException unavailable){/* exact privileged helper must confirm state */}
        if(latched||attempts>=2){clearNetworkWindow();status("Paused · Android refused mobile-data restoration. Toggle off and on to retry.");return;}
        attempts++;verifying=true;status("Checking the selected data SIM…");
        binding=new Binding(token,sub);binding.start();
    }
    private final class Binding implements ServiceConnection {
        final long token,startOffEvents;final int sub;final IBinder server;
        final Shizuku.UserServiceArgs args;
        boolean closed,working;
        final Runnable timeout=this::timedOut;
        void timedOut(){if(!working){close();verifying=false;complete(token,sub,KeepDataBridge.FAILED,startOffEvents);}else close();}
        Binding(long r,int s){
            token=r;sub=s;server=Shizuku.getBinder();startOffEvents=offEvents;
            String tag="keep_data_"+Long.toHexString(SystemClock.elapsedRealtimeNanos());
            args=new Shizuku.UserServiceArgs(new ComponentName(host,KeepDataBridge.class)).tag(tag).processNameSuffix(tag).version(1).daemon(false);
        }
        void start(){
            if(!current(token)||!host.authority()||server!=Shizuku.getBinder()){close();verifying=false;return;}
            main.postDelayed(timeout,35000);
            try{Shizuku.bindUserService(args,this);}catch(RuntimeException denied){close();verifying=false;complete(token,sub,KeepDataBridge.FAILED,startOffEvents);}
        }
        @Override public void onServiceConnected(ComponentName n,IBinder remote){
            if(closed||working)return;
            main.removeCallbacks(timeout);
            if(!current(token)||server!=Shizuku.getBinder()||!host.authority()||airplane()||restricted()||sub!=SubscriptionManager.getDefaultDataSubscriptionId()){
                close();verifying=false;if(current(token))schedule();return;
            }
            working=true;main.postDelayed(timeout,8000);
            worker=new Thread(()->{
                int result=KeepDataBridge.FAILED;
                try{if(current(token)&&host.authority()&&server==Shizuku.getBinder()&&!airplane()&&!restricted()&&sub==SubscriptionManager.getDefaultDataSubscriptionId())result=KeepDataBridge.restore(remote,sub);}
                catch(Exception rejected){}
                final int outcome=result;
                main.post(()->{worker=null;close();if(disposed)return;
                    if(!active||!KeepLocationService.dataEnabled(host)){verifying=false;status(KeepLocationService.DATA_OFF);host.finishIfDisabled();return;}
                    if(revision!=token){verifying=false;schedule();return;}
                    main.postDelayed(()->complete(token,sub,outcome,startOffEvents),350);
                });
            },"EdgeSwitch restore data SIM");
            worker.start();
        }
        @Override public void onServiceDisconnected(ComponentName n){if(!working){close();verifying=false;complete(token,sub,KeepDataBridge.FAILED,startOffEvents);}}
        @Override public void onNullBinding(ComponentName n){onServiceDisconnected(n);}
        @Override public void onBindingDied(ComponentName n){onServiceDisconnected(n);}
        void close(){
            if(closed)return;closed=true;main.removeCallbacks(timeout);
            if(binding==this)binding=null;
            try{Shizuku.unbindUserService(args,this,true);}catch(RuntimeException ignored){}
        }
    }
    private void complete(long token,int sub,int result,long startOffEvents){
        if(!current(token))return;verifying=false;
        if(sub!=SubscriptionManager.getDefaultDataSubscriptionId()){schedule();return;}
        if(airplane()){noteAirplane();status("Paused · airplane mode. No setting changed.");return;}
        if(restricted()||result==KeepDataBridge.RESTRICTED){clearNetworkWindow();status("Paused · Android administrator restriction.");return;}
        if(!host.authority()){clearNetworkWindow();status("Waiting for authorized built-in Shizuku.");return;}
        Boolean actual=read(sub);
        if(Boolean.TRUE.equals(actual)||actual==null&&result==KeepDataBridge.ON){attempts=0;latched=false;clearNetworkWindow();status("Active · mobile data switch on.");return;}
        if(result==KeepDataBridge.ON&&Boolean.FALSE.equals(actual)&&offEvents!=startOffEvents){
            // The exact privileged helper really observed ON, but a new OFF
            // arrived before post-operation confirmation. This is a new event.
            attempts=0;latched=false;schedule();return;
        }
        if(result==KeepDataBridge.ROAMING){attempts=0;clearNetworkWindow();status("Paused · roaming. No data setting changed.");return;}
        if(result==KeepDataBridge.LEGACY_UNVERIFIABLE){attempts=0;latched=true;clearNetworkWindow();status(KeepLocationService.DATA_UNAVAILABLE);return;}
        if(result==KeepDataBridge.NETWORK_UNREADY){attempts=0;status("Paused · network registration pending. No data setting changed.");networkRetry(token);return;}
        if(result==KeepDataBridge.UNSAFE_SIM){attempts=0;clearNetworkWindow();status("Paused · active/default data SIM could not be verified.");return;}
        if(result==KeepDataBridge.AIRPLANE){noteAirplane();status("Paused · airplane mode. No setting changed.");return;}
        if(attempts>=2){latched=true;clearNetworkWindow();status("Paused · Android refused mobile-data restoration. Toggle off and on to retry.");return;}
        main.removeCallbacks(observe);main.postDelayed(observe,850);
    }
}
