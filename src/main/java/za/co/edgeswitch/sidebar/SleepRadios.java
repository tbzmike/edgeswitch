package za.co.edgeswitch.sidebar;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.util.Log;
import rikka.shizuku.Shizuku;

/** Optional connectivity changes for the screen-off portion of sidebar sleep. */
final class SleepRadios {
    static final String CONFIG="idle_sleep_radios", WIFI_WAKE="idle_wifi_on_screen_on";
    static final String WIFI_WAKE_LABEL="Turn on Wi-Fi when the screen turns on";
    static final String[] LABELS={"Turn off mobile data","Turn off Wi-Fi","Turn off Bluetooth"};
    static final int DATA=1, WIFI=2, BT=4;
    private static final int UNKNOWN=-1, OFF=0, ON=1, TRANSITION=2;
    private static final String PENDING="pending", SUB="subscription";
    private static SleepRadios instance;
    private final Context app;
    private final SharedPreferences journal;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Shizuku.OnBinderReceivedListener received=()->main.post(this::recoverOnScreen);
    private volatile int disableMask;
    private volatile boolean wifiWakeRequested;
    private boolean active, rerun, listening;
    private Binding binding;

    private SleepRadios(Context c){
        app=c.getApplicationContext();
        journal=app.getSharedPreferences("sleep_radio_recovery",Context.MODE_PRIVATE);
    }
    static SleepRadios get(Context c){
        if(instance==null)instance=new SleepRadios(c);
        return instance;
    }
    static boolean eligible(){return android.os.Process.myUid()/100000==0;}
    boolean pending(){return journal.getInt(PENDING,0)!=0;}

    void screenOrSleepChanged(boolean sleeping){
        int choices=Ui.prefs(app).getInt(CONFIG,0)&7;
        boolean screenOn=ManualData.interactive(app);
        disableMask=sleeping&&!screenOn?choices:0;
        if(KeepLocationService.dataEnabled(app))disableMask&=~DATA;
        if(EmbeddedShizukuProvider.isEmbedded()&&ShizukuEnable.shellMode())disableMask&=~WIFI;
        if(!screenOn)wifiWakeRequested=false;
        runIfNeeded();
    }
    void screenTurnedOn(){
        wifiWakeRequested=Ui.prefs(app).getBoolean(WIFI_WAKE,false);
        screenOrSleepChanged(false);
    }
    void recoverOnScreen(){
        if(ManualData.interactive(app))screenOrSleepChanged(false);
    }
    private void observeRecovery(){
        boolean needed=pending()||wifiWakeRequested;
        if(needed==listening)return;
        listening=needed;
        if(needed)Shizuku.addBinderReceivedListener(received);
        else Shizuku.removeBinderReceivedListener(received);
    }

    private void runIfNeeded(){
        if(active){rerun=true;return;}
        if(ManualData.interactive(app)){
            // The Wi-Fi wake switch is independent of mobile data and of idle sleep.
            if(!Ui.prefs(app).getBoolean(WIFI_WAKE,false)){
                wifiWakeRequested=false;
                int mask=journal.getInt(PENDING,0);
                if((mask&WIFI)!=0)journal.edit().putInt(PENDING,mask&~WIFI).commit();
            }else if(wifiWakeRequested&&(airplaneMode()||state(WIFI,-1)==ON))wifiWakeRequested=false;
        }
        observeRecovery();
        if((disableMask==0&&!pending()&&!wifiWakeRequested)||!eligible()||!ShizukuEnable.allowed())return;
        active=true;
        if(binding==null) {
            binding=new Binding();
            binding.start();
        } else {
            binding.startWork();
        }
    }

    // Reuse the shell helper across adjacent screen events. Removing a
    // Shizuku user service and instantly binding a new one can let the old
    // process's death remove the new service record before it connects.
    private final class Binding implements ServiceConnection {
        final Shizuku.UserServiceArgs args=new Shizuku.UserServiceArgs(new ComponentName(app,SleepRadioService.class))
                .processNameSuffix("sleep_radios").version(1).daemon(false);
        IBinder remote;
        boolean ended,working;
        final Runnable timeout=this::close;
        final Runnable release=this::close;

        void start(){
            main.postDelayed(timeout,35_000);
            try{Shizuku.bindUserService(args,this);}catch(RuntimeException ex){close();}
        }
        @Override public void onServiceConnected(ComponentName name,IBinder binder){
            if(ended||working)return;
            remote=binder;
            main.removeCallbacks(timeout);
            startWork();
        }
        void startWork(){
            if(ended||working||remote==null)return;
            main.removeCallbacks(release);
            working=true;
            IBinder binder=remote;
            new Thread(()->{
                try{apply(binder);}
                catch(Exception blocked){Log.w("EdgeSwitch","Sleep connectivity change unavailable",blocked);}
                finally{main.post(this::finished);}
            },"EdgeSwitch sleep connectivity").start();
        }
        void finished(){
            if(ended)return;
            working=false;
            active=false;
            observeRecovery();
            main.postDelayed(release,2_000);
            if(rerun){rerun=false;runIfNeeded();}
        }
        @Override public void onServiceDisconnected(ComponentName name){if(!working)close();}
        @Override public void onNullBinding(ComponentName name){if(!working)close();}
        @Override public void onBindingDied(ComponentName name){if(!working)close();}
        void close(){
            if(ended||working)return;
            ended=true;
            remote=null;
            main.removeCallbacks(timeout);
            main.removeCallbacks(release);
            if(binding==this)binding=null;
            try{Shizuku.unbindUserService(args,this,true);}catch(RuntimeException ignored){}
            active=false;
            observeRecovery();
            if(rerun){rerun=false;runIfNeeded();}
        }
    }

    private boolean airplaneMode(){
        return Settings.Global.getInt(app.getContentResolver(),Settings.Global.AIRPLANE_MODE_ON,0)!=0;
    }
    private boolean canDisable(int bit){
        // An ADB-shell engine may depend on Wi-Fi for its saved pairing and recovery.
        // Never disable that connection as a side effect of EdgeSwitch idle sleep.
        return (disableMask&bit)!=0&&!ManualData.interactive(app)&&!airplaneMode()
                &&(bit!=DATA||!KeepLocationService.dataEnabled(app))
                &&(bit!=WIFI||!EmbeddedShizukuProvider.isEmbedded()||!ShizukuEnable.shellMode());
    }
    private void apply(IBinder binder) throws Exception{
        // Wi-Fi last: on some devices an ADB session uses that network.
        for(int bit:new int[]{DATA,BT,WIFI}){
            if(Thread.currentThread().isInterrupted())return;
            int mask=journal.getInt(PENDING,0);
            int selectedSub=android.os.Build.VERSION.SDK_INT>=29?SubscriptionManager.getDefaultDataSubscriptionId():-1;
            int ownerSub=journal.getInt(SUB,-1);
            if((mask&bit)!=0){
                boolean screenOn=ManualData.interactive(app);
                if(bit==WIFI&&screenOn&&(!Ui.prefs(app).getBoolean(WIFI_WAKE,false)||airplaneMode())){
                    journal.edit().putInt(PENDING,mask&~bit).commit();
                    continue;
                }
                if((disableMask&bit)!=0&&!screenOn)continue;
                // Never turn on a different data SIM if the default has changed.
                if(bit==DATA&&ownerSub!=selectedSub)continue;
                int state=state(bit,selectedSub);
                if(state==ON||((state==OFF||state==TRANSITION)&&(bit!=DATA||sameDataSim(selectedSub))&&
                        SleepRadioService.set(binder,bit,true,selectedSub)&&awaitOn(bit,selectedSub))){
                    journal.edit().putInt(PENDING,mask&~bit).commit();
                }
            } else if(canDisable(bit)&&state(bit,selectedSub)==ON){
                SharedPreferences.Editor edit=journal.edit().putInt(PENDING,mask|bit);
                if(bit==DATA)edit.putInt(SUB,selectedSub);
                if(!edit.commit())continue; // Don't disable unless recovery is recorded.
                if(!canDisable(bit)||(bit==DATA&&!sameDataSim(selectedSub))){
                    journal.edit().putInt(PENDING,mask).commit();
                    continue;
                }
                // Keep the journal when an operation fails ambiguously.
                SleepRadioService.set(binder,bit,false,selectedSub);
            }
        }
        if(wifiWakeRequested&&ManualData.interactive(app)&&!airplaneMode()
                &&Ui.prefs(app).getBoolean(WIFI_WAKE,false)){
            int wifi=state(WIFI,-1);
            if(wifi==ON||(wifi!=UNKNOWN&&SleepRadioService.set(binder,WIFI,true,-1)&&awaitOn(WIFI,-1)))
                wifiWakeRequested=false;
        }
    }

    private boolean sameDataSim(int sub){
        return android.os.Build.VERSION.SDK_INT>=29&&sub>=0&&sub==SubscriptionManager.getDefaultDataSubscriptionId();
    }
    private boolean awaitOn(int bit,int sub) throws InterruptedException{
        for(int i=0;i<20;i++){
            if(state(bit,sub)==ON)return true;
            Thread.sleep(150);
        }
        return state(bit,sub)==ON;
    }
    private int state(int bit,int sub){
        try{
            if(bit==WIFI){
                WifiManager manager=app.getSystemService(WifiManager.class);
                if(manager==null)return UNKNOWN;
                int state=manager.getWifiState();
                if(state==WifiManager.WIFI_STATE_ENABLED)return ON;
                if(state==WifiManager.WIFI_STATE_DISABLED)return OFF;
                return state==WifiManager.WIFI_STATE_UNKNOWN?UNKNOWN:TRANSITION;
            }
            if(bit==BT){
                BluetoothManager manager=app.getSystemService(BluetoothManager.class);
                BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
                if(adapter==null)return UNKNOWN;
                int state=adapter.getState();
                return state==BluetoothAdapter.STATE_ON?ON:state==BluetoothAdapter.STATE_OFF?OFF:TRANSITION;
            }
            TelephonyManager phone=app.getSystemService(TelephonyManager.class);
            if(phone==null||sub<0||android.os.Build.VERSION.SDK_INT<29)return UNKNOWN;
            return phone.createForSubscriptionId(sub).isDataEnabled()?ON:OFF;
        }catch(RuntimeException unsupported){return UNKNOWN;}
    }
}
