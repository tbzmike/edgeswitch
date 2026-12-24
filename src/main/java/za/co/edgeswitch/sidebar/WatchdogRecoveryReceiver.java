package za.co.edgeswitch.sidebar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.util.Log;

/** Old-Android recovery token: private, package-scoped and excludes stopped
 * packages. Never launches when the feature is disabled or explicitly stopped. */
public final class WatchdogRecoveryReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent intent){
        if(Build.VERSION.SDK_INT<30||Build.VERSION.SDK_INT>=35
                ||!HonorWatchdog.ACTION.equals(intent.getAction())
                ||SidebarService.running||!HonorSidebarRecovery.watchdogRecoveryAllowed(c))return;
        try{
            ApplicationInfo app=c.getPackageManager().getApplicationInfo(c.getPackageName(),0);
            if((app.flags&ApplicationInfo.FLAG_STOPPED)!=0||!app.enabled)return;
            c.startForegroundService(new Intent(c,SidebarService.class).setAction(HonorWatchdog.ACTION));
        }catch(Exception unavailable){Log.w("EdgeHonorWatchdog","Recovery broadcast unavailable",unavailable);}
    }
}
