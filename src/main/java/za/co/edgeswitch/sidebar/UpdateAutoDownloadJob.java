package za.co.edgeswitch.sidebar;

import android.app.NotificationManager;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/** An OS-scheduled, persisted, unmetered-only transfer; no resident worker and
 * no attempt to start a foreground service from a background check. */
public final class UpdateAutoDownloadJob extends JobService {
    static final int JOB=0x45535544;
    static final String WAITING="Waiting for Wi-Fi";
    static final String ENABLED="automatic_download", SUPPRESSED="automatic_download_suppressed";
    private static UpdateAutoDownloadJob live;
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile JobParameters running;
    private volatile VerifiedUpdateTransfer engine;
    private volatile boolean cancelled;
    private String token;
    private long lastProgress;
    private volatile long lastNetworkCheck;
    private volatile boolean networkAllowed;
    private String operation;
    static boolean active(){return live!=null&&live.running!=null;}
    static boolean enabled(Context c){
        return UpdateAlerts.enabled(c)&&UpdateAlerts.prefs(c).getBoolean(ENABLED,true);
    }
    static void setEnabled(Context c,boolean enabled){
        UpdateAlerts.prefs(c).edit().putBoolean(ENABLED,enabled).commit();
        if(!enabled)cancelQueue(c,true);
    }
    static void suppress(Context c,String tag){
        if(tag!=null&&!tag.isEmpty())UpdateAlerts.prefs(c).edit().putString(SUPPRESSED,tag).commit();
    }
    static boolean eligible(Context c,ReleaseUpdater.Result result){
        if(!enabled(c)||!UpdateAlerts.canNotify(c)||result==null||!result.downloadable()||UpdateDownloadService.active())return false;
        SharedPreferences p=UpdateDownloadService.prefs(c);
        if(!p.getString("tag","").isEmpty())return false; // Preserve all existing manual/ready/paused transfers.
        try{
            String declined=UpdateAlerts.prefs(c).getString(SUPPRESSED,"");
            return ReleasePolicy.compare(result.tag,ReleaseUpdater.installed(c))>0
                    &&(declined.isEmpty()||ReleasePolicy.compare(result.tag,declined)>0);
        }catch(Exception invalid){return false;}
    }
    static boolean offer(Context c,ReleaseUpdater.Result release){
        UpdateDownloadService.cleanupInstalled(c);
        if(!eligible(c,release))return false;
        UpdateDownloadService.prepare(c,release,true);
        if(!schedule(c)){
            UpdateDownloadService.prefs(c).edit().clear().commit();
            return false;
        }
        notifyState(c);
        UpdateDownloadService.changed();
        return true;
    }
    static boolean schedule(Context c){
        JobScheduler scheduler=c.getSystemService(JobScheduler.class);
        if(scheduler==null)return false;
        try{
            JobInfo existing=scheduler.getPendingJob(JOB);
            if(existing!=null)return true;
            return scheduler.schedule(new JobInfo.Builder(JOB,new ComponentName(c,UpdateAutoDownloadJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                    .setRequiresBatteryNotLow(true).setRequiresStorageNotLow(true).setPersisted(true)
                    .setBackoffCriteria(30*60*1000L,JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                    .build())==JobScheduler.RESULT_SUCCESS;
        }catch(RuntimeException unavailable){return false;}
    }
    static void recover(Context c){
        SharedPreferences p=UpdateDownloadService.prefs(c);
        if(!p.getBoolean("automatic",false)||p.getString("tag","").isEmpty()||active())return;
        if(!enabled(c)||!UpdateAlerts.canNotify(c)){cancelQueue(c,true);return;}
        if(!schedule(c)){
            p.edit().putBoolean("automatic",false).commit();
            UpdateDownloadService.state(c,UpdateDownloadService.PAUSED,"Automatic transfer could not be scheduled. Tap Resume.");
            notifyState(c);
        }
    }
    static void cancelQueue(Context c,boolean keep){
        SharedPreferences p=UpdateDownloadService.prefs(c);
        if(!p.getBoolean("automatic",false))return;
        if(active()){
            live.control(keep?UpdateDownloadService.PAUSE:UpdateDownloadService.STOP);
            return;
        }
        p.edit().putBoolean("automatic",false).commit();
        JobScheduler scheduler=c.getSystemService(JobScheduler.class);
        if(scheduler!=null)scheduler.cancel(JOB);
        if(keep){
            UpdateDownloadService.state(c,UpdateDownloadService.PAUSED,"Automatic download paused. Tap Resume to download manually.");
            notifyState(c);
        }
    }
    static boolean handle(Context c,String action){
        SharedPreferences p=UpdateDownloadService.prefs(c);
        if(!p.getBoolean("automatic",false))return false;
        if(active()){
            if(UpdateDownloadService.PAUSE.equals(action)||UpdateDownloadService.STOP.equals(action))live.control(action);
            return true;
        }
        String tag=p.getString("tag","");
        cancelQueue(c,true);
        if(UpdateDownloadService.STOP.equals(action)){
            suppress(c,tag);
            erase(c);
            return true;
        }
        if(UpdateDownloadService.PAUSE.equals(action)){suppress(c,tag);return true;}
        // User-initiated Resume uses the ordinary manual foreground service.
        return false;
    }
    private static void erase(Context c){
        UpdateDownloadService.partial(c).delete();
        UpdateDownloadService.verified(c).delete();
        UpdateDownloadService.prefs(c).edit().clear().commit();
        NotificationManager m=c.getSystemService(NotificationManager.class);
        if(m!=null)m.cancel(UpdateDownloadService.NOTICE);
        UpdateDownloadService.changed();
    }
    static void notifyState(Context c){
        if(!UpdateAlerts.canNotify(c))return;
        UpdateDownloadService.channel(c);
        NotificationManager m=c.getSystemService(NotificationManager.class);
        if(m!=null)m.notify(UpdateDownloadService.NOTICE,
                UpdateDownloadService.notice(c,UpdateDownloadService.prefs(c).getString("phase",WAITING)));
    }
    private static boolean unmetered(Context c,Network network){
        try{
            ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
            NetworkCapabilities n=cm==null||network==null?null:cm.getNetworkCapabilities(network);
            return n!=null&&n.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    &&n.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                    &&n.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        }catch(RuntimeException unavailable){return false;}
    }
    @Override public boolean onStartJob(JobParameters params){
        SharedPreferences p=UpdateDownloadService.prefs(this);
        if(!p.getBoolean("automatic",false)||!enabled(this)||!UpdateAlerts.canNotify(this)
                ||UpdateDownloadService.manualActive())return false;
        try{
            if(ReleasePolicy.compare(p.getString("tag",""),ReleaseUpdater.installed(this))<=0){
                UpdateDownloadService.cleanupInstalled(this);return false;
            }
        }catch(Exception invalid){return false;}
        if(running!=null)return false;
        Network network=params.getNetwork();
        if(network==null){
            ConnectivityManager manager=getSystemService(ConnectivityManager.class);
            network=manager==null?null:manager.getActiveNetwork();
        }
        if(!unmetered(this,network)){
            // No socket is opened. Defer through Android's existing constraints.
            main.post(()->jobFinished(params,true));return true;
        }
        final Network bound=network;
        running=params;live=this;cancelled=false;operation=null;lastNetworkCheck=0;networkAllowed=true;
        token=p.getString("token","");
        UpdateDownloadService.state(this,UpdateDownloadService.DOWNLOADING,"Downloading automatically on an unmetered network…");
        notifyState(this);
        VerifiedUpdateTransfer task=new VerifiedUpdateTransfer(this,bound,token,new VerifiedUpdateTransfer.Callback(){
            public boolean allowed(){
                if(running!=params||cancelled||!enabled(UpdateAutoDownloadJob.this))return false;
                long now=SystemClock.uptimeMillis();
                if(now-lastNetworkCheck>=500){
                    lastNetworkCheck=now;
                    networkAllowed=UpdateAlerts.canNotify(UpdateAutoDownloadJob.this)&&unmetered(UpdateAutoDownloadJob.this,bound);
                }
                return networkAllowed;
            }
            public void progress(){
                long now=SystemClock.uptimeMillis();
                if(now-lastProgress<500)return;
                lastProgress=now;
                main.post(()->{if(running==params&&!cancelled){UpdateDownloadService.changed();notifyState(UpdateAutoDownloadJob.this);}});
            }
            public void verifying(){main.post(()->{if(running==params&&!cancelled){
                UpdateDownloadService.state(UpdateAutoDownloadJob.this,UpdateDownloadService.VERIFYING,"Checking SHA-256 and APK signing certificate…");
                notifyState(UpdateAutoDownloadJob.this);
            }});}
        });
        engine=task;
        new Thread(()->{
            VerifiedUpdateTransfer.Result result=task.run();
            main.post(()->complete(params,result));
        },"EdgeSwitch scheduled update download").start();
        return true;
    }
    private void control(String action){
        if(UpdateDownloadService.VERIFYING.equals(UpdateDownloadService.prefs(this).getString("phase",""))
                &&UpdateDownloadService.PAUSE.equals(action))return;
        operation=action;cancelled=true;
        suppress(this,UpdateDownloadService.prefs(this).getString("tag",""));
        if(engine!=null)engine.cancel();
        if(UpdateDownloadService.STOP.equals(action))UpdateDownloadService.state(this,UpdateDownloadService.STOPPING,"Stopping and deleting the partial update.");
        else UpdateDownloadService.state(this,UpdateDownloadService.PAUSED,"Paused. Downloaded bytes are kept.");
        notifyState(this);
    }
    private void complete(JobParameters params,VerifiedUpdateTransfer.Result result){
        if(running!=params)return;
        SharedPreferences p=UpdateDownloadService.prefs(this);
        String action=operation;
        running=null;engine=null;live=null;operation=null;
        if(!token.equals(p.getString("token",""))){jobFinished(params,false);return;}
        if(UpdateDownloadService.STOP.equals(action))erase(this);
        else if(UpdateDownloadService.PAUSE.equals(action)||!enabled(this)||!UpdateAlerts.canNotify(this)){
            p.edit().putBoolean("automatic",false).commit();
            UpdateDownloadService.state(this,UpdateDownloadService.PAUSED,"Paused. Downloaded bytes are kept.");
            notifyState(this);
        }else {
            // Do not repeatedly retry a damaged or unsigned release. The user can
            // retry manually; Android constraint loss uses onStopJob rescheduling.
            p.edit().putBoolean("automatic",false).commit();
            UpdateDownloadService.state(this,result.phase,result.message);
            notifyState(this);
        }
        jobFinished(params,false);
    }
    @Override public boolean onStopJob(JobParameters params){
        if(running!=params)return false;
        cancelled=true;
        if(engine!=null)engine.cancel();
        running=null;engine=null;live=null;
        SharedPreferences p=UpdateDownloadService.prefs(this);
        if(!token.equals(p.getString("token","")))return false;
        if(UpdateDownloadService.STOP.equals(operation)){
            // Worker may still have an open descriptor. Delete only after it
            // releases the common transfer lock.
            String expected=token;
            new Thread(()->{synchronized(VerifiedUpdateTransfer.LOCK){
                main.post(()->{if(expected.equals(UpdateDownloadService.prefs(this).getString("token","")))erase(this);});
            }},"EdgeSwitch stopped update cleanup").start();
            return false;
        }
        boolean retry=operation==null&&enabled(this)&&UpdateAlerts.canNotify(this)&&p.getBoolean("automatic",false);
        if(!retry)p.edit().putBoolean("automatic",false).commit();
        UpdateDownloadService.state(this,retry?WAITING:UpdateDownloadService.PAUSED,
                retry?"Waiting for unmetered network, battery and storage.":"Paused. Downloaded bytes are kept.");
        notifyState(this);
        return retry;
    }
    @Override public void onDestroy(){
        if(running!=null)onStopJob(running);
        super.onDestroy();
    }
}
