package za.co.edgeswitch.sidebar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.util.Log;

/** Restores only the visible sidebar when explicitly enabled; never starts search or indexing. */
public final class SidebarStartupReceiver extends BroadcastReceiver {
    static final String OPT_IN = "start_sidebar_after_restart";
    static final String UPDATE_OPT_IN="resume_sidebar_after_update";

    @Override public void onReceive(Context context, Intent intent) {
        if(intent==null)return;
        boolean update=Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction());
        if(update){
            if(!Ui.prefs(context).getBoolean(UPDATE_OPT_IN,true)||!HonorSidebarRecovery.wanted(context)
                    ||!PostUpdatePolicy.permits(context,HonorSidebarRecovery.lastStarted(context)))return;
        }else if(!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())||!Ui.prefs(context).getBoolean(OPT_IN,false))return;
        if(!Settings.canDrawOverlays(context)||!HonorSidebarRecovery.permitsBoot(context)||SidebarService.running)return;
        try {
            context.startForegroundService(new Intent(context, SidebarService.class));
        } catch (RuntimeException denied) {
            Log.w("EdgeSwitch", "Android denied sidebar start after restart or app update", denied);
        }
    }
}
