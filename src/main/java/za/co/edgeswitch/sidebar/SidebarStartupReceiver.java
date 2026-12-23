package za.co.edgeswitch.sidebar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.util.Log;

/** Restores only the visible sidebar when explicitly enabled; never starts search or indexing. */
public final class SidebarStartupReceiver extends BroadcastReceiver {
    static final String OPT_IN = "start_sidebar_after_restart";

    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        if (!Ui.prefs(context).getBoolean(OPT_IN, false) || !Settings.canDrawOverlays(context)
                || !HonorSidebarRecovery.permitsBoot(context)) return;
        try {
            context.startForegroundService(new Intent(context, SidebarService.class));
        } catch (RuntimeException denied) {
            Log.w("EdgeSwitch", "Android denied sidebar start after restart", denied);
        }
    }
}
