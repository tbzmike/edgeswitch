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
