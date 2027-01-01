package za.co.edgeswitch.sidebar;

import android.app.*;
import android.content.*;
import android.content.pm.PackageInstaller;
import android.os.Build;

/** Receives only callbacks for our own single installation session. */
public final class UpdateInstallReceiver extends BroadcastReceiver {
    private static Intent pending;
    static Intent takeConfirmation(){Intent result=pending;pending=null;return result;}
    @Override public void onReceive(Context c,Intent i){
        if(!"edgeswitch.update.INSTALL_STATUS".equals(i.getAction()))return;
        SharedPreferences p=UpdateDownloadService.prefs(c);
        int id=p.getInt("session",-1);
        if(id<0||id!=i.getIntExtra("local_session",-2)||id!=i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID,-3))return;
        int status=i.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        UpdateDownloadService.channel(c);
        if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
            Intent confirm=Build.VERSION.SDK_INT>=33?i.getParcelableExtra(Intent.EXTRA_INTENT,Intent.class):i.getParcelableExtra(Intent.EXTRA_INTENT);
            if(confirm==null){UpdateDownloadService.state(c,UpdateDownloadService.READY,"Android did not return an installation confirmation.");return;}
            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            pending=confirm;
            PendingIntent go=PendingIntent.getActivity(c,id,confirm,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            if(nm!=null)nm.notify(UpdateDownloadService.NOTICE,new Notification.Builder(c,UpdateDownloadService.CHANNEL)
                    .setSmallIcon(R.drawable.ic_status).setContentTitle("Confirm EdgeSwitch update")
                    .setContentText("Tap to approve installation in Android.").setContentIntent(go)
                    .addAction(new Notification.Action.Builder(android.R.drawable.ic_input_add,"Confirm install",go).build())
                    .setAutoCancel(true).build());
            UpdateDownloadService.state(c,UpdateDownloadService.INSTALLING,"Waiting for Android installation confirmation.");
        }else{
            pending=null;p.edit().remove("session").commit();
            if(status==PackageInstaller.STATUS_SUCCESS){
                UpdateDownloadService.verified(c).delete();UpdateDownloadService.partial(c).delete();p.edit().clear().apply();
                if(nm!=null)nm.cancel(UpdateDownloadService.NOTICE);
                UpdateDownloadService.changed();
            }else{
                String message=i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                UpdateDownloadService.state(c,UpdateDownloadService.READY,"Installation not completed: "+(message==null?"Android declined the update.":message));
                if(nm!=null)nm.cancel(UpdateDownloadService.NOTICE);
            }
        }
    }
}
