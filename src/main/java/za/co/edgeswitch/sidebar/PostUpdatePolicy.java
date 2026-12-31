package za.co.edgeswitch.sidebar;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Build;

/** Deliberate restart only after a package replacement, not an independent watcher. */
final class PostUpdatePolicy {
    private PostUpdatePolicy(){}
    static boolean permits(Context c,long lastStarted){
        try{
            if((c.getPackageManager().getApplicationInfo(c.getPackageName(),0).flags&ApplicationInfo.FLAG_STOPPED)!=0)return false;
            if(Build.VERSION.SDK_INT>=30&&lastStarted>0){
                ActivityManager manager=c.getSystemService(ActivityManager.class);
                if(manager==null)return false;
                for(ApplicationExitInfo exit:manager.getHistoricalProcessExitReasons(c.getPackageName(),0,12)){
                    if(!c.getPackageName().equals(exit.getProcessName()))continue;
                    if(exit.getTimestamp()<lastStarted)break;
                    // A package update is its own Android 14+ exit reason. A
                    // deliberate app stop is not permission to resume later.
                    int reason=exit.getReason();
                    return reason!=ApplicationExitInfo.REASON_USER_REQUESTED&&reason!=ApplicationExitInfo.REASON_USER_STOPPED;
                }
            }
            return true;
        }catch(android.content.pm.PackageManager.NameNotFoundException|RuntimeException denied){return false;}
    }
}
