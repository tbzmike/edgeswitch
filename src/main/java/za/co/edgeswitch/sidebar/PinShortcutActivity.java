package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Toast;

/** Explicitly confirms only a real, OS-issued pin request for the current profile. */
public final class PinShortcutActivity extends Activity {
    private AlertDialog confirmation;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if(!LauncherApps.ACTION_CONFIRM_PIN_SHORTCUT.equals(getIntent().getAction())||
                !Ui.prefs(this).getBoolean(ShortcutCaptureActivity.SESSION,false)||
                !ShortcutCaptureActivity.isHome(this)) { finish();return; }
        try {
            LauncherApps launcher=getSystemService(LauncherApps.class);
            LauncherApps.PinItemRequest pin=launcher==null?null:launcher.getPinItemRequest(getIntent());
            if(pin==null||!pin.isValid()||pin.getRequestType()!=LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
                finish();return;
            }
            SavedShortcuts.Item item=SavedShortcuts.of(pin.getShortcutInfo());
            if(item==null||getPackageName().equals(item.pkg)) {finish();return;}
            PackageManager pm=getPackageManager();
            String owner=item.pkg;
            try {owner=pm.getApplicationInfo(item.pkg,0).loadLabel(pm).toString();}
            catch(PackageManager.NameNotFoundException ignored){}
            confirmation=new AlertDialog.Builder(this)
                    .setTitle("Save shortcut in EdgeSwitch?")
                    .setMessage(item.label+"\n"+owner+"\n\nIt will appear in search and Pinned. Existing home-screen icons are not changed.")
                    .setNegativeButton("Cancel",(d,w)->finish())
                    .setOnCancelListener(d->finish())
                    .setPositiveButton("Save shortcut",(d,w)->save(pin,item))
                    .show();
        } catch(RuntimeException malformed) { finish(); }
    }

    @Override protected void onDestroy() {
        if(confirmation!=null) confirmation.dismiss();
        super.onDestroy();
    }

    private void save(LauncherApps.PinItemRequest pin,SavedShortcuts.Item item) {
        try {
            if(SavedShortcuts.canSave(this,item)&&pin.isValid()&&pin.accept()&&SavedShortcuts.put(this,item)) {
                Toast.makeText(this,"Saved. Use Restore Home on the capture screen when done.",Toast.LENGTH_LONG).show();
            } else Toast.makeText(this,"Could not save. Retry or remove a saved shortcut if the list is full.",Toast.LENGTH_LONG).show();
        } catch(RuntimeException rejected) {
            Toast.makeText(this,"Android no longer accepts this request. Create the shortcut again.",Toast.LENGTH_LONG).show();
        }
        finish();
    }
}
