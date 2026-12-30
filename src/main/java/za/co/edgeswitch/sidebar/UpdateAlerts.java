package za.co.edgeswitch.sidebar;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;

/** One OS-scheduled, bounded metadata check. Automatic download uses a separate constrained job. */
final class UpdateAlerts {
    static final int JOB=0x45535543, NOTICE=18202;
    static final String CHANNEL="release_availability", STORE="edge_update_alerts";
    static final String ENABLED="enabled", LAST="last_notified";
    private UpdateAlerts(){}
    static SharedPreferences prefs(Context c){return c.getSharedPreferences(STORE,Context.MODE_PRIVATE);}
    static boolean enabled(Context c){return prefs(c).getBoolean(ENABLED,true);}
    static boolean setEnabled(Context c,boolean on){
        prefs(c).edit().putBoolean(ENABLED,on).commit();
        return sync(c);
    }

    static void clear(Context c){
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        if(manager!=null)manager.cancel(NOTICE);
    }
    private static void channel(Context c){
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        if(manager!=null)manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                "EdgeSwitch update availability",NotificationManager.IMPORTANCE_DEFAULT));
    }
    static boolean canNotify(Context c){
        if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            return false;
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        if(manager==null||!manager.areNotificationsEnabled())return false;
        NotificationChannel channel=manager.getNotificationChannel(CHANNEL);
        return channel==null||channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    static boolean online(Context c){
        ConnectivityManager m=c.getSystemService(ConnectivityManager.class);
        try{
            NetworkCapabilities n=m==null?null:m.getNetworkCapabilities(m.getActiveNetwork());
            return n!=null&&n.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        }catch(RuntimeException unavailable){return false;}
    }

    static boolean sync(Context c){
        JobScheduler scheduler=c.getSystemService(JobScheduler.class);
        if(scheduler==null)return false;
        if(!enabled(c)){
            scheduler.cancel(JOB);UpdateAutoDownloadJob.cancelQueue(c,true);clear(c);return true;
        }
        try{
            channel(c);UpdateAutoDownloadJob.recover(c);
            JobInfo pending=scheduler.getPendingJob(JOB);
            if(pending!=null&&pending.isPeriodic()&&pending.isPersisted()
                    &&pending.getIntervalMillis()==UpdateAlertPolicy.DAY&&pending.getFlexMillis()==UpdateAlertPolicy.FLEX
                    &&pending.getNetworkType()==JobInfo.NETWORK_TYPE_ANY&&pending.isRequireBatteryNotLow())return true;
            return scheduler.schedule(new JobInfo.Builder(JOB,new ComponentName(c,UpdateCheckJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setRequiresBatteryNotLow(true)
                    .setPersisted(true).setPeriodic(UpdateAlertPolicy.DAY,UpdateAlertPolicy.FLEX).build())==JobScheduler.RESULT_SUCCESS;
        }catch(RuntimeException unavailable){return false;}
    }

    // Called for a reviewed official-release response only. Recheck the current
    // installed version, opt-out, permission and pending download at delivery time.
    static synchronized boolean deliver(Context c,ReleaseUpdater.Result result){
        if(result==null||!result.downloadable()||!enabled(c)||!canNotify(c))return false;
        try{
            String installed=ReleaseUpdater.installed(c),last=prefs(c).getString(LAST,"");
            String pending=UpdateDownloadService.prefs(c).getString("tag","");
            if(!UpdateAlertPolicy.shouldNotify(installed,result.tag,last,pending,true))return false;
            channel(c);
            if(!canNotify(c))return false;
            NotificationManager manager=c.getSystemService(NotificationManager.class);
            String version=ReleasePolicy.displayVersion(result.tag);
            PendingIntent open=PendingIntent.getActivity(c,NOTICE,new Intent(c,UpdateActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            manager.notify(NOTICE,new Notification.Builder(c,CHANNEL)
                    .setSmallIcon(R.drawable.ic_status).setContentTitle("EdgeSwitch "+version+" update available")
                    .setContentText("Tap to review and download the verified update.")
                    .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true).build());
            prefs(c).edit().putString(LAST,version).commit();
            return true;
        }catch(Exception unavailable){return false;}
    }
}
