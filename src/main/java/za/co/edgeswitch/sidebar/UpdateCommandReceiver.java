package za.co.edgeswitch.sidebar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Private immutable notification actions with same-token validation before
 * asking Android to launch foreground work. Stale actions never start a service. */
public final class UpdateCommandReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){
        if(i==null)return;
        String expected=UpdateDownloadService.prefs(c).getString("token",""),action=i.getAction();
        if(expected.isEmpty()||!expected.equals(i.getStringExtra("token")))return;
        if(!UpdateDownloadService.PAUSE.equals(action)&&!UpdateDownloadService.RESUME.equals(action)
                &&!UpdateDownloadService.STOP.equals(action))return;
        try{UpdateDownloadService.command(c,action);}
        catch(RuntimeException unavailable){
            UpdateDownloadService.state(c,UpdateDownloadService.PAUSED,"Open EdgeSwitch to resume or stop the update.");
            UpdateAutoDownloadJob.notifyState(c);
        }
    }
}
