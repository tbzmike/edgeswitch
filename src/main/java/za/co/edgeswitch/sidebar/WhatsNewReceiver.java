package za.co.edgeswitch.sidebar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Never launches activities from the background. Notifications require existing Android consent. */
public final class WhatsNewReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())){
            LegacyAppLockRemoval.retire(context);
            UpdateAlerts.clear(context);
            UpdateAlerts.sync(context);
            WhatsNew.notifyUpdate(context);
        }
    }
}
