package za.co.edgeswitch.sidebar;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
/** One bounded verification after boot or EdgeSwitch replacement, no service or alarm. */
public final class AccessibilityKeepAliveReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){
        if(i==null||!AccessibilityKeepAlive.enabled(c)||!(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())||Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())))return;
        Context app=c.getApplicationContext();PendingResult pending=goAsync();
        new Thread(()->{try{AccessibilityKeepAlive.verifyNow(app);AccessibilityKeepAlive.start(app);}finally{pending.finish();}},"EdgeSwitch accessibility startup check").start();
    }
}
