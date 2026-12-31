package za.co.edgeswitch.sidebar;
import android.content.*;
/** Restarts only the explicit opt-in guard; no permission or engine startup is requested. */
public final class KeepLocationReceiver extends BroadcastReceiver {
 @Override public void onReceive(Context c,Intent i){
  if(i!=null&&(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())||Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction()))&&KeepLocationService.enabledAny(c)&&PostUpdatePolicy.permits(c,KeepLocationService.prefs(c).getLong(KeepLocationService.LAST_STARTED,0)))KeepLocationService.startIfEnabled(c);
 }
}
