package za.co.edgeswitch.sidebar;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import javax.net.ssl.HttpsURLConnection;

/** One explicitly requested private download. A paused transfer has no active socket or worker. */
public final class UpdateDownloadService extends Service {
    static final String CHANNEL="edgeswitch_updates";
    static final int NOTICE=87;
    static final String START="update.start", PAUSE="update.pause", RESUME="update.resume", STOP="update.stop";
    static final String DOWNLOADING="Downloading", PAUSED="Paused", READY="Verified and ready",
            VERIFYING="Verifying", FAILED="Download failed", STOPPING="Stopping", INSTALLING="Installing";
    private static final LinkedHashSet<Runnable> observers=new LinkedHashSet<>();
    private static UpdateDownloadService live;
    
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile VerifiedUpdateTransfer engine;
    private volatile boolean cancelled, paused, destroyed;
    private boolean resumeRequested;
    private Thread worker;
    private boolean startingWorker;
    private String token;
    private long lastNotice;
    private int latestStartId;
    private Runnable pendingShutdown,pausedNotice;
    private static final long IDLE_STOP_DELAY_MS=750L;
    private NotificationManager notifications;

    static SharedPreferences prefs(Context c){return c.getSharedPreferences("verified_update",MODE_PRIVATE);}
    static File folder(Context c){File f=new File(c.getFilesDir(),"verified-update");f.mkdirs();return f;}
    static File partial(Context c){return new File(folder(c),"download.part.apk");}
    static File verified(Context c){return new File(folder(c),"verified.apk");}
    static boolean manualActive(){return live!=null&&(live.worker!=null||live.startingWorker);}
    static boolean active(){return manualActive()||UpdateAutoDownloadJob.active();}
    static void observe(Runnable r){observers.add(r);}
    static void unobserve(Runnable r){observers.remove(r);}
    static void changed(){for(Runnable r:new ArrayList<>(observers))r.run();}
    static void channel(Context c){
        NotificationManager m=c.getSystemService(NotificationManager.class);
        if(m!=null)m.createNotificationChannel(new NotificationChannel(CHANNEL,"EdgeSwitch updates",NotificationManager.IMPORTANCE_LOW));
    }
    static void cleanupInstalled(Context c){
        SharedPreferences p=prefs(c);
        String tag=p.getString("tag","");
        try{
            String current=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;
            if(!tag.isEmpty()&&ReleasePolicy.compare(tag,current)<=0&&!active()){
                partial(c).delete();verified(c).delete();p.edit().clear().apply();
                c.getSystemService(NotificationManager.class).cancel(NOTICE);
            }
        }catch(Exception ignored){}
    }
    static void begin(Context c,ReleaseUpdater.Result r){
        if(active()||!r.downloadable())return;
        UpdateAutoDownloadJob.cancelQueue(c,false);
        prepare(c,r,false);
        command(c,START);
    }
    static void prepare(Context c,ReleaseUpdater.Result r,boolean automatic){
        String tag=r.tag;
        UpdateAlerts.clear(c);
        SharedPreferences p=prefs(c);
        if(!tag.equals(p.getString("tag",""))||r.size!=p.getLong("size",0)||
                !r.digest.isEmpty()&&!r.digest.equals(p.getString("sha",""))){
            partial(c).delete();verified(c).delete();
        }
        p.edit().clear().putString("tag",tag).putString("name",r.name).putLong("size",r.size)
                .putString("sha",r.digest).putBoolean("sums",r.checksumFile)
                .putString("token",java.util.UUID.randomUUID().toString()).putBoolean("automatic",automatic)
                .putString("phase",automatic?UpdateAutoDownloadJob.WAITING:PAUSED)
                .putString("message",automatic?"Waiting for unmetered network, battery and storage.":"Ready to download.").commit();
    }
    static void command(Context c,String action){
        String id=prefs(c).getString("token","");
        if(id.isEmpty())return;
        Intent i=intent(c,action,id);
        if(UpdateAutoDownloadJob.handle(c,action))return;
        // Always acknowledge each foreground start; even stale queued starts must
        // not leave a pending platform foreground-service timeout.
        if(STOP.equals(action))UpdateAutoDownloadJob.suppress(c,prefs(c).getString("tag",""));
        c.startForegroundService(i);
    }
    private static Intent intent(Context c,String action,String id){
        return new Intent(c,UpdateDownloadService.class).setAction(action).setData(android.net.Uri.parse("edgeswitch-update:"+id)).putExtra("token",id);
    }
    static void state(Context c,String phase,String message){
        prefs(c).edit().putString("phase",phase).putString("message",message).commit();changed();
    }
    @Override public void onCreate(){
        super.onCreate();channel(this);notifications=getSystemService(NotificationManager.class);live=this;
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent i,int flags,int id){
        SharedPreferences p=prefs(this);
        String expected=p.getString("token","");

        // A queued Resume must never be destroyed by a previous Pause's stopSelf().
        // START/RESUME may arrive while the old foreground lifetime is ending.
        latestStartId=id;
        if(pausedNotice!=null){main.removeCallbacks(pausedNotice);pausedNotice=null;}
        if(pendingShutdown!=null){main.removeCallbacks(pendingShutdown);pendingShutdown=null;}
        token=expected;
        String action=i==null?null:i.getAction(),phase=p.getString("phase",PAUSED);
        // Resume and Stop may originate from a notification after the process died.
        try{
            Notification n=notice(phase);
            if(Build.VERSION.SDK_INT>=29)startForeground(NOTICE,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(NOTICE,n);
        }catch(RuntimeException e){state(this,FAILED,"Android could not start the update transfer.");stopSelf();return START_NOT_STICKY;}
        if(i==null||expected.isEmpty()||!expected.equals(i.getStringExtra("token"))){
            if(worker==null)finishTransfer(!expected.isEmpty());
            return START_NOT_STICKY;
        }
        if(INSTALLING.equals(phase)){finishTransfer(true);return START_NOT_STICKY;}
        if(STOP.equals(action)){
            cancelled=true;paused=false;resumeRequested=false;disconnect();state(this,STOPPING,"Stopping and deleting the partial download.");
            if(worker==null)finishStopped();
        }else if(PAUSE.equals(action)&&worker!=null){
            if(VERIFYING.equals(phase))return START_NOT_STICKY;
            paused=true;resumeRequested=false;disconnect();state(this,PAUSED,"Paused. Downloaded bytes are kept.");notifyLatest();ensurePausedNotice();
        }else if(START.equals(action)||RESUME.equals(action)){
            if(worker!=null&&paused&&!cancelled)resumeRequested=true;
            else if(worker==null&&!READY.equals(phase)&&!INSTALLING.equals(phase))startWorker();
            else if(worker==null){finishTransfer(true);}
        }else if(worker==null){
            finishTransfer(true);
        }
        return START_NOT_STICKY;
    }
    private void startWorker(){
        paused=false;cancelled=false;resumeRequested=false;startingWorker=true;
        state(this,DOWNLOADING,"Connecting to GitHub…");notifyLatest();
        worker=new Thread(this::transfer,"EdgeSwitch update transfer");startingWorker=false;worker.start();
    }
    private void disconnect(){VerifiedUpdateTransfer e=engine;if(e!=null)e.cancel();}
    private void transfer(){
        VerifiedUpdateTransfer job=new VerifiedUpdateTransfer(this,null,token,new VerifiedUpdateTransfer.Callback(){
            public boolean allowed(){return !paused&&!cancelled&&!destroyed;}
            public void progress(){UpdateDownloadService.this.progress();}
            public void verifying(){main.post(()->{if(!destroyed&&!paused&&!cancelled){state(UpdateDownloadService.this,VERIFYING,"Checking SHA-256 and APK signing certificate…");notifyLatest();}});}
        });
        engine=job;
        VerifiedUpdateTransfer.Result result=job.run();
        main.post(()->{
            worker=null;engine=null;
            if(destroyed)return;
            if(cancelled){finishStopped();return;}
            if(paused&&resumeRequested){startWorker();return;}
            if(paused){state(this,PAUSED,"Paused. Downloaded bytes are kept.");finishTransfer(true);}
            else{state(this,result.phase,result.message);finishTransfer(true);}
        });
    }
    private void progress(){
        long now=SystemClock.uptimeMillis();
        if(now-lastNotice<500)return;
        lastNotice=now;main.post(()->{if(!destroyed&&!paused&&!cancelled){changed();notifyLatest();}});
    }
    private void finishStopped(){
        partial(this).delete();verified(this).delete();prefs(this).edit().clear().commit();changed();
        finishTransfer(false);
    }
    private void finishTransfer(boolean retain){
        if(pendingShutdown!=null){main.removeCallbacks(pendingShutdown);pendingShutdown=null;}
        final int finishedStartId=latestStartId;
        stopForeground(retain?STOP_FOREGROUND_DETACH:STOP_FOREGROUND_REMOVE);
        if(retain){
            // Post an ordinary paused/ready notification after detaching.
            // Android may defer a foreground notification that was just started.
            notifyLatest();
            ensurePausedNotice();
            // Debounce service destruction: an immediate Resume can be queued
            // between the worker's completion and Android's onDestroy.
            pendingShutdown=()->{
                pendingShutdown=null;
                if(!destroyed&&worker==null&&latestStartId==finishedStartId)
                    stopSelfResult(finishedStartId);
            };
            main.postDelayed(pendingShutdown,IDLE_STOP_DELAY_MS);
        }else{
            if(notifications!=null)notifications.cancel(NOTICE);
            pendingShutdown=()->{
                pendingShutdown=null;
                if(!destroyed&&worker==null&&latestStartId==finishedStartId)stopSelfResult(finishedStartId);
            };
            main.postDelayed(pendingShutdown,IDLE_STOP_DELAY_MS);
        }
    }
    private Notification notice(String phase){return notice(this,phase);}
    static Notification notice(Context context,String phase){
        SharedPreferences p=prefs(context);
        long total=p.getLong("size",0),given=READY.equals(phase)?total:partial(context).length();
        int progress=total>0?(int)Math.min(100,given*100/total):0;
        Intent open=new Intent(context,UpdateActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent view=PendingIntent.getActivity(context,87,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b=new Notification.Builder(context,CHANNEL).setSmallIcon(R.drawable.ic_status)
                .setContentTitle("EdgeSwitch update · "+phase).setContentText(p.getString("message",phase))
                .setSubText(progress+"%").setContentIntent(view).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setProgress(100,progress,VERIFYING.equals(phase)).setOngoing(DOWNLOADING.equals(phase)||VERIFYING.equals(phase)||STOPPING.equals(phase));
        if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        if(DOWNLOADING.equals(phase))b.addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause,"Pause",control(context,PAUSE,1)).build());
        else if(PAUSED.equals(phase)||FAILED.equals(phase)||UpdateAutoDownloadJob.WAITING.equals(phase))b.addAction(new Notification.Action.Builder(android.R.drawable.ic_media_play,"Resume",control(context,RESUME,2)).build());
        if(!STOPPING.equals(phase)&&!INSTALLING.equals(phase))b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Stop",control(context,STOP,3)).build());
        if(READY.equals(phase))b.addAction(new Notification.Action.Builder(android.R.drawable.ic_input_add,"Install update",view).build());
        return b.build();
    }
    private static PendingIntent control(Context context,String action,int code){
        String token=prefs(context).getString("token","");
        Intent i=new Intent(context,UpdateCommandReceiver.class).setAction(action)
                .setData(android.net.Uri.parse("edgeswitch-update:"+token)).putExtra("token",token);
        return PendingIntent.getBroadcast(context,code,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private void notifyLatest(){if(notifications!=null)notifications.notify(NOTICE,notice(prefs(this).getString("phase",PAUSED)));}
    /** Android may suppress rapid updates to the foreground notification. Repost
     * a paused notification once after its rate-limit window, even if the old
     * service detached. Never overwrite a newer download or stopped state. */
    private void ensurePausedNotice(){
        if(pausedNotice!=null){main.removeCallbacks(pausedNotice);pausedNotice=null;}
        SharedPreferences p=prefs(this);
        if(!PAUSED.equals(p.getString("phase","")))return;
        final String expected=p.getString("token","");
        if(expected.isEmpty())return;
        pausedNotice=()->{
            pausedNotice=null;
            SharedPreferences current=prefs(this);
            if((live==null||live==this)&&expected.equals(current.getString("token",""))
                    &&PAUSED.equals(current.getString("phase","")))notifyLatest();
        };
        main.postDelayed(pausedNotice,1500L);
    }
    @Override public void onTimeout(int startId,int type){
        paused=true;resumeRequested=false;disconnect();
        state(this,PAUSED,"Android paused this long-running download. Tap Resume.");
        if(pendingShutdown!=null){main.removeCallbacks(pendingShutdown);pendingShutdown=null;}
        stopForeground(STOP_FOREGROUND_DETACH);notifyLatest();ensurePausedNotice();stopSelfResult(startId);
    }
    @Override public void onDestroy(){
        destroyed=true;paused=true;disconnect();
        if(pendingShutdown!=null){main.removeCallbacks(pendingShutdown);pendingShutdown=null;}
        if(live==this){
            live=null;
            if(token!=null&&token.equals(prefs(this).getString("token",""))&&!prefs(this).getBoolean("automatic",false)
                    &&(DOWNLOADING.equals(prefs(this).getString("phase",""))||VERIFYING.equals(prefs(this).getString("phase","")))){
                state(this,PAUSED,"Interrupted. Tap Resume to continue.");notifyLatest();ensurePausedNotice();
            }
        }
        super.onDestroy();
    }
}
