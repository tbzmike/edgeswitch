package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.widget.Toast;

/** Optional legacy Android Device Admin. No device policies, owner provisioning or background work. */
public final class EdgeSwitchAdmin extends DeviceAdminReceiver {
    private static ComponentName component(Context context) {
        return new ComponentName(context, EdgeSwitchAdmin.class);
    }

    static boolean active(Context context) {
        DevicePolicyManager policy=context.getSystemService(DevicePolicyManager.class);
        return policy!=null&&policy.isAdminActive(component(context));
    }

    static void manage(Activity activity) {
        if(active(activity)){
            new AlertDialog.Builder(activity).setTitle("EdgeSwitch Device Admin")
                    .setMessage("Device Admin is active. Android may prevent ordinary force-stop or uninstall while it is active. "
                            +"You can deactivate it here or in Android's Device admin apps. No password, lock, wipe, or other device policy is requested.")
                    .setNegativeButton("Cancel",null)
                    .setNeutralButton("Android security settings",(dialog,which)->openSecurity(activity))
                    .setPositiveButton("Deactivate Device Admin",(dialog,which)->{
                        try{
                            DevicePolicyManager manager=activity.getSystemService(DevicePolicyManager.class);
                            if(manager!=null) manager.removeActiveAdmin(component(activity));
                            // The platform removes the admin asynchronously. Refresh after the
                            // explicit owner action; nothing runs periodically.
                            activity.getWindow().getDecorView().postDelayed(()->{
                                if(!activity.isFinishing()&&!activity.isDestroyed())announce(activity);
                            },1500);
                            Toast.makeText(activity,"Device Admin deactivation requested. Return to settings to check its status.",Toast.LENGTH_LONG).show();
                        }catch(RuntimeException ex){openSecurity(activity);}
                    }).show();
            return;
        }
        try{
            activity.startActivity(new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN,component(activity))
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                            "Optional protection from accidental stopping and uninstalling. No device policies are requested. You can deactivate EdgeSwitch at any time."));
        }catch(RuntimeException ex){
            Toast.makeText(activity,"Android Device Admin is unavailable on this device.",Toast.LENGTH_LONG).show();
        }
    }

    private static void openSecurity(Activity activity){
        try{activity.startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));}
        catch(RuntimeException ex){Toast.makeText(activity,"Open Android Settings and search Device admin apps.",Toast.LENGTH_LONG).show();}
    }

    @Override public void onEnabled(Context context,Intent intent){announce(context);}
    @Override public void onDisabled(Context context,Intent intent){announce(context);}
    private static void announce(Context context){
        context.sendBroadcast(new Intent(SidebarService.STATE).setPackage(context.getPackageName()));
    }
}
