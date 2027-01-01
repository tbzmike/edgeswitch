package za.co.edgeswitch.sidebar;

import android.app.*;
import android.content.*;
import android.os.*;
import android.database.ContentObserver;
import android.location.LocationManager;
import android.provider.Settings;
import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;

/**
 * Opt-in master Location setting guard. No location readings, sensor requests,
 * external/root fallback, wakelocks, alarms, or repeating work.
 */
public final class KeepLocationService extends Service {
    static final String PREFS="keep_location_guard", ENABLED="enabled", STATUS="status", DATA_ENABLED="data_enabled", DATA_STATUS="data_status", LAST_STARTED="last_started";
    private static final String CHANNEL="keep_location_guard", STOP="za.co.edgeswitch.sidebar.STOP_KEEP_LOCATION", STOP_DATA="za.co.edgeswitch.sidebar.STOP_KEEP_DATA";
    private static final int NOTIFICATION=73117, MAX_ATTEMPTS=2;
    private static final String OFF="Off. Android Location is under your control.";
    static final String DATA_OFF="Off. Android mobile data remains under your control.";
    private static volatile KeepLocationService instance;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable observe=this::observe;
    private volatile boolean watching;
    private volatile long revision;
    private int attempts;
    private long offEvents;
    private boolean listening, latched, verifying;
    private volatile boolean disposed;
    private Thread worker;
    private String publishedStatus;
    private KeepDataController data;
    private SharedPreferences prefs;
    private final Shizuku.OnBinderReceivedListener binderReceived=()->main.post(this::schedule);
    private final Shizuku.OnBinderDeadListener binderDead=()->main.post(this::schedule);
    private final Shizuku.OnRequestPermissionResultListener permission=(id,result)->main.post(this::schedule);
    private final SharedPreferences.OnSharedPreferenceChangeListener prefsChanged=(p,key)->{
        if(ENABLED.equals(key)||DATA_ENABLED.equals(key))main.post(this::sync);
    };
    private final BroadcastReceiver locationChanged=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(!LocationManager.MODE_CHANGED_ACTION.equals(i.getAction()))return;
            // Only Android system can issue this protected broadcast. Preserve
            // its verified ON transition before debouncing, even when a fresh
            // OFF arrives before the bounded confirmation callback.
            if(watching&&enabled(KeepLocationService.this)&&i.hasExtra(LocationManager.EXTRA_LOCATION_ENABLED)){
                if(i.getBooleanExtra(LocationManager.EXTRA_LOCATION_ENABLED,false))successfulEpisode();
                else offEvents++;
            }
            schedule();
        }
    };
    private final ContentObserver secureMode=new ContentObserver(main){
        @Override public void onChange(boolean self){
            if(watching&&enabled(KeepLocationService.this)){
                Boolean actual=location();
                if(Boolean.TRUE.equals(actual))successfulEpisode();
                else if(Boolean.FALSE.equals(actual))offEvents++;
            }
            schedule();
        }
    };
    static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,MODE_PRIVATE);}
    static boolean enabled(Context c){return prefs(c).getBoolean(ENABLED,false);}
    static boolean dataSupported(){return Build.VERSION.SDK_INT>=33&&canStart();}
    static boolean dataPreferenceEnabled(Context c){return prefs(c).getBoolean(DATA_ENABLED,false);}
    static boolean dataEnabled(Context c){return dataSupported()&&dataPreferenceEnabled(c);}
    static final String DATA_UNAVAILABLE="Unavailable · Android 11–12L cannot safely confirm current cellular registration. Mobile data unchanged. GPS remains supported.";
    static boolean enabledAny(Context c){return enabled(c)||dataEnabled(c);}
    static String dataStatus(Context c){
        if(canStart()&&!dataSupported())return DATA_UNAVAILABLE+(dataPreferenceEnabled(c)?" Your previous choice is paused. Switch it off to forget it.":"");
        KeepLocationService a=instance;
        if(!dataEnabled(c))return a!=null&&a.data!=null&&a.data.busy()?"Stopping… waiting for previous SIM operation.":DATA_OFF;
        return a==null?"Monitoring not running yet. Open this setting to resume.":prefs(c).getString(DATA_STATUS,"Waiting for authorized built-in Shizuku.");
    }
    static boolean dataChanging(Context c){KeepLocationService a=instance;return !dataEnabled(c)&&a!=null&&a.data!=null&&a.data.busy();}
    static boolean setDataEnabled(Context c,boolean on){
        if(on&&!dataSupported())return false;
        if(!prefs(c).edit().putBoolean(DATA_ENABLED,on).commit())return false;
        if(instance!=null){instance.sync();return true;}
        if(on)return startIfEnabled(c);
        prefs(c).edit().putString(DATA_STATUS,DATA_OFF).apply();return true;
    }
    static String status(Context c){
        KeepLocationService active=instance;
        if(!enabled(c))return active!=null&&active.worker!=null?"Stopping… waiting for previous setting command.":OFF;
        return active==null?"Monitoring not running yet. Open this setting to resume.":prefs(c).getString(STATUS,"Waiting for authorized built-in Shizuku.");
    }
    static boolean changing(Context c){KeepLocationService active=instance;return !enabled(c)&&active!=null&&active.worker!=null;}
    static boolean canStart(){
        return Build.VERSION.SDK_INT>=30&&android.os.Process.myUid()/100000==0;
    }
    static boolean setEnabled(Context c,boolean on){
        if(on&&!canStart())return false;
        // A confirmed OFF is persisted before the observer or pending command
        // can act. The worker checks both preference and the active revision.
        if(!prefs(c).edit().putBoolean(ENABLED,on).commit())return false;
        if(on){
            if(instance!=null){instance.sync();return true;}
            return startIfEnabled(c);
        }
        if(instance!=null)instance.sync();
        else prefs(c).edit().putString(STATUS,OFF).apply();
        return true;
    }
    static boolean startIfEnabled(Context c){
        if(!enabledAny(c)||!canStart())return false;
        if(instance!=null){instance.sync();return true;}
        try{c.startForegroundService(new Intent(c,KeepLocationService.class));return true;}
        catch(RuntimeException denied){
            prefs(c).edit().putString(STATUS,"Monitoring not running. Open this setting to resume.").putString(DATA_STATUS,"Monitoring not running. Open this setting to resume.").apply();
            return false;
        }
    }
    @Override public void onCreate(){
        super.onCreate();prefs=prefs(this);instance=this;data=new KeepDataController(this);
        prefs.registerOnSharedPreferenceChangeListener(prefsChanged);
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        startForeground(NOTIFICATION,notification());
        if(intent!=null&&STOP.equals(intent.getAction())){
            if(!setEnabled(this,false))update("Could not save Off. Use the settings switch.");
        }else if(intent!=null&&STOP_DATA.equals(intent.getAction())){
            if(!setDataEnabled(this,false))dataStatusChanged("Could not save Off. Use the settings switch.");
        }
        if(enabledAny(this))prefs.edit().putLong(LAST_STARTED,System.currentTimeMillis()).commit();
        sync();return enabledAny(this)?START_STICKY:START_NOT_STICKY;
    }
    private void sync(){
        if(disposed)return;
        if(data!=null)data.sync();
        if(!enabled(this)||!canStart()){
            watching=false;revision++;verifying=false;main.removeCallbacks(observe);unlisten();
            if(worker!=null){worker.interrupt();update("Stopping… waiting for previous setting command.");}
            else finishOff();
            return;
        }
        if(!watching){
            watching=true;revision++;attempts=0;latched=false;
            if(!listen()){watching=false;update("Android did not allow Location monitoring. Turn the switch off and on to retry.");return;}
        }
        schedule();refreshNotification();
    }
    private boolean listen(){
        if(listening)return true;
        try{
            IntentFilter f=new IntentFilter(LocationManager.MODE_CHANGED_ACTION);
            // The system broadcasts the protected master Location setting
            // change; on receipt we always re-read actual, current user state.
            if(Build.VERSION.SDK_INT>=33)registerReceiver(locationChanged,f,Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(locationChanged,f);
            getContentResolver().registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.LOCATION_MODE),false,secureMode);
            Shizuku.addBinderReceivedListener(binderReceived);
            Shizuku.addBinderDeadListener(binderDead);
            Shizuku.addRequestPermissionResultListener(permission);
            listening=true;
            return true;
        }catch(RuntimeException denied){unlisten();return false;}
    }
    private void unlisten(){
        try{unregisterReceiver(locationChanged);}catch(RuntimeException ignored){}
        try{getContentResolver().unregisterContentObserver(secureMode);}catch(RuntimeException ignored){}
        Shizuku.removeBinderReceivedListener(binderReceived);
        Shizuku.removeBinderDeadListener(binderDead);
        Shizuku.removeRequestPermissionResultListener(permission);
        listening=false;
    }
    private void schedule(){
        if(!watching||disposed||!enabled(this))return;
        main.removeCallbacks(observe);
        // Broadcast and secure-setting observer are two views of the same
        // change. Coalesce them in one bounded, non-repeating callback.
        main.postDelayed(observe,250);
    }
    private boolean current(long token){
        return watching&&!disposed&&revision==token&&enabled(this)&&!Thread.currentThread().isInterrupted();
    }
    boolean authority(){
        try{return EmbeddedEngineEntry.enabled(this)&&EmbeddedShizukuProvider.isEmbedded()
                &&ShizukuEnable.allowed()&&ShizukuEnable.windowTaskAccess();}
        catch(RuntimeException unavailable){return false;}
    }
    private boolean restricted(){
        try{
            UserManager u=getSystemService(UserManager.class);
            return u==null||u.isManagedProfile()||u.hasUserRestriction(UserManager.DISALLOW_CONFIG_LOCATION)
                    ||u.hasUserRestriction(UserManager.DISALLOW_SHARE_LOCATION);
        }catch(RuntimeException blocked){return true;}
    }
    private Boolean location(){
        try{LocationManager m=getSystemService(LocationManager.class);return m==null?null:m.isLocationEnabled();}
        catch(RuntimeException denied){return null;}
    }
    private void successfulEpisode(){attempts=0;latched=false;}
    private void observe(){
        long token=revision;
        if(!current(token))return;
        Boolean location=location();
        if(location==null){update("Android Location state unavailable. No setting changed.");return;}
        if(location)successfulEpisode();
        if(restricted()){update("Android administrator restrictions prevent Location control.");return;}
        if(!authority()){update("Waiting for authorized built-in Shizuku. No setting changed.");return;}
        if(location){update("Active · Location on.");return;}
        if(worker!=null||verifying)return;
        if(latched||attempts>=MAX_ATTEMPTS){update("Android refused to restore Location. Turn the switch off and on to retry.");return;}
        attempts++;
        final long startOffEvents=offEvents;
        verifying=true;
        update("Restoring Location…");
        worker=new Thread(()->{
            boolean verifiedOn=restore(token);
            main.post(()->{
                worker=null;
                if(disposed)return;
                if(!watching||!enabled(this)){finishOff();return;}
                if(revision!=token){verifying=false;schedule();return;}
                // One bounded propagation observation. No repeated polling.
                main.postDelayed(()->complete(token,verifiedOn,startOffEvents),300);
            });
        },"EdgeSwitch Location restore");
        worker.start();
    }
    private boolean restore(long token){
        IRemoteProcess proc=null;
        try{
            if(!current(token)||!authority()||restricted()||!Boolean.FALSE.equals(location()))return false;
            final android.os.IBinder binder=Shizuku.getBinder();
            IShizukuService backend=IShizukuService.Stub.asInterface(binder);
            // Fixed command, own primary user only. No ad hoc shell, no global
            // settings writes, no direct su/other Shizuku fallback.
            if(backend==null||!current(token)||!authority()||binder!=Shizuku.getBinder()||restricted())return false;
            proc=backend.newProcess(new String[]{"/system/bin/cmd","location","set-location-enabled","true","--user","0"},null,null);
            if(proc==null||!current(token))return false;
            return proc.waitForTimeout(3000,"MILLISECONDS")&&proc.exitValue()==0&&current(token)&&Boolean.TRUE.equals(location());
        }catch(Exception unavailable){return false;}
        finally{if(proc!=null)try{proc.destroy();}catch(Exception ignored){}}
    }
    private void complete(long token,boolean verifiedOn,long startOffEvents){
        if(!current(token))return;
        verifying=false;
        Boolean actual=location();
        if(Boolean.TRUE.equals(actual)){successfulEpisode();update("Active · Location on.");return;}
        if(verifiedOn){
            // A successful native ON followed by a fresh actual OFF is a new
            // episode, not a refusal. Never reset the budget merely because
            // a setting command returned a zero exit status.
            successfulEpisode();
            if(Boolean.FALSE.equals(actual)){
                // Coalesce only a new observed native OFF; otherwise wait for
                // its system event rather than spin on a stale reading.
                if(offEvents!=startOffEvents)schedule();
                return;
            }
        }
        if(!authority()){update("Waiting for authorized built-in Shizuku. No setting changed.");return;}
        if(restricted()){update("Android administrator restrictions prevent Location control.");return;}
        if(attempts>=MAX_ATTEMPTS){latched=true;update("Android refused to restore Location. Turn the switch off and on to retry.");return;}
        // One optional bounded retry after a failed command, not a timer loop.
        main.removeCallbacks(observe);main.postDelayed(observe,800);
    }
    private Notification notification(){
        NotificationManager manager=getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,"GPS and mobile data guards",NotificationManager.IMPORTANCE_LOW));
        int flags=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open=PendingIntent.getActivity(this,NOTIFICATION,new Intent(this,KeepLocationActivity.class),flags);
        boolean gps=enabled(this),mobile=dataEnabled(this);
        String title=gps&&mobile?"Keep GPS and mobile data on":mobile?"Keep mobile data on":"Keep GPS on";
        String text=gps&&mobile?status(this)+" · "+dataStatus(this):mobile?dataStatus(this):status(this);
        Notification.Builder builder=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_edge_glyph).setContentTitle(title)
                .setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setOnlyAlertOnce(true).setOngoing(true).setContentIntent(open);
        android.graphics.drawable.Icon icon=android.graphics.drawable.Icon.createWithResource(this,R.drawable.ic_edge_glyph);
        if(gps)builder.addAction(new Notification.Action.Builder(icon,mobile?"Turn off GPS guard":"Turn off",
                PendingIntent.getService(this,NOTIFICATION,new Intent(this,KeepLocationService.class).setAction(STOP),flags)).build());
        if(mobile)builder.addAction(new Notification.Action.Builder(icon,gps?"Turn off mobile data guard":"Turn off",
                PendingIntent.getService(this,NOTIFICATION+1,new Intent(this,KeepLocationService.class).setAction(STOP_DATA),flags)).build());
        return builder.build();
    }
    private String lastNotification;
    private void refreshNotification(){
        if(disposed||!enabledAny(this))return;
        String key=enabled(this)+"|"+dataEnabled(this)+"|"+status(this)+"|"+dataStatus(this);
        if(key.equals(lastNotification))return;
        lastNotification=key;
        try{getSystemService(NotificationManager.class).notify(NOTIFICATION,notification());}catch(RuntimeException ignored){}
    }
    private void update(String text){
        if(!text.equals(publishedStatus)){
            publishedStatus=text;
            if(!text.equals(prefs.getString(STATUS,"")))prefs.edit().putString(STATUS,text).apply();
        }
        refreshNotification();
    }
    void dataStatusChanged(String text){
        if(!text.equals(prefs.getString(DATA_STATUS,"")))prefs.edit().putString(DATA_STATUS,text).apply();
        refreshNotification();
    }
    private void finishOff(){
        if(enabled(this)){schedule();return;}
        prefs.edit().putString(STATUS,OFF).apply();
        finishIfDisabled();
    }
    void finishIfDisabled(){
        if(enabledAny(this)||worker!=null||data!=null&&data.busy()){refreshNotification();return;}
        stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
    @Override public void onDestroy(){
        disposed=true;watching=false;revision++;main.removeCallbacksAndMessages(null);unlisten();if(data!=null)data.dispose();
        if(worker!=null)worker.interrupt();
        if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(prefsChanged);
        if(instance==this)instance=null;
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent){return null;}
}
