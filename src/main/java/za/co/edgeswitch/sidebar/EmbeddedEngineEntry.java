package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Intent;
import android.widget.Toast;

/** EdgeSwitch can still build and run with its existing external privilege backends. */
final class EmbeddedEngineEntry {
    private static final String DASHBOARD="eu.darken.porter.manager.EdgeSwitchEngineEntry";
    static boolean included() {
        try { Class.forName(DASHBOARD,false,EmbeddedEngineEntry.class.getClassLoader());return true; }
        catch(ClassNotFoundException | LinkageError ex){return false;}
    }
    static boolean enabled(android.content.Context context){
        return included()&&new java.io.File(context.createDeviceProtectedStorageContext().getFilesDir(),
                "edgeswitch_engine_enabled").isFile();
    }
    static void recovery(Activity activity){
        if(!enabled(activity)){open(activity);return;}
        if(rikka.shizuku.Shizuku.pingBinder()&&!EmbeddedShizukuProvider.isEmbedded()){
            new android.app.AlertDialog.Builder(activity).setTitle("External Shizuku is running")
                    .setMessage("Configure recovery in your external Shizuku manager. EdgeSwitch will not replace it.")
                    .setPositiveButton("OK",null).show();
            return;
        }
        activity.startActivity(new Intent().setClassName(activity.getPackageName(),DASHBOARD)
                .setAction("za.co.edgeswitch.sidebar.ENGINE_RECOVERY"));
    }
    static void disable(Activity activity){
        if(!included())return;
        java.io.File marker=new java.io.File(activity.createDeviceProtectedStorageContext().getFilesDir(),"edgeswitch_engine_enabled");
        if(!marker.isFile()){
            Toast.makeText(activity,"Built-in engine is already off.",Toast.LENGTH_SHORT).show();
            return;
        }
        new android.app.AlertDialog.Builder(activity).setTitle("Disable built-in engine?")
            .setMessage("Stop the built-in engine and its background services. Any apps using it will lose access until you enable it again. External Shizuku, direct root and the EdgeSwitch sidebar are not stopped.")
            .setPositiveButton("Disable",(d,w)->activity.startActivity(new Intent()
                .setClassName(activity.getPackageName(),DASHBOARD)
                .setAction("za.co.edgeswitch.sidebar.DISABLE_ENGINE")
                .putExtra("boundInSidebar",EmbeddedShizukuProvider.isEmbedded())))
            .setNegativeButton("Cancel",null).show();
    }
    static void open(Activity activity){
        if (!included()) { Toast.makeText(activity,"Built-in engine is not included in this build.",Toast.LENGTH_SHORT).show();return; }
        if (rikka.shizuku.Shizuku.pingBinder() && !EmbeddedShizukuProvider.isEmbedded()) {
            new android.app.AlertDialog.Builder(activity).setTitle("External Shizuku is running")
                    .setMessage("Keep using it, or stop its service yourself before starting the built-in engine. EdgeSwitch will not stop or uninstall your other manager.")
                    .setPositiveButton("OK",null).show();
            return;
        }
        activity.startActivity(new Intent().setClassName(activity.getPackageName(),DASHBOARD));
    }
}
