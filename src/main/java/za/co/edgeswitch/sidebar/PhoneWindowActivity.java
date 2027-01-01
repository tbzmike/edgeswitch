package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Toast;

/** A manual handoff where a phone offers its own controls but does not expose automatic launch. */
public final class PhoneWindowActivity extends Activity {
    private static final String FIRST="first", SECOND="second", POPUP="popup";
    static Intent intent(Context c,ComponentName first,ComponentName second,boolean popup){
        return new Intent(c,PhoneWindowActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(FIRST,first).putExtra(SECOND,second).putExtra(POPUP,popup);
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        ComponentName first=getIntent().getParcelableExtra(FIRST);
        ComponentName second=getIntent().getParcelableExtra(SECOND);
        boolean popup=getIntent().getBooleanExtra(POPUP,false);
        if(!SavedAppPairs.activeLauncher(this,first)||!popup&&!SavedAppPairs.activeLauncher(this,second)){finish();return;}
        if(AppLockController.suppressPreview(this,first.getPackageName())||
                second!=null&&AppLockController.suppressPreview(this,second.getPackageName())){
            AppLockController.noticeWindow(this);finish();return;
        }
        String firstLabel=label(first);
        String message=popup?"Open "+firstLabel+", then open your phone’s Recents. Look for a floating or pop-up window option on the app card. If it’s missing, this phone or app may not offer one."
                :"Open "+firstLabel+", then open your phone’s Recents. Choose Split screen on that app’s card (some phones put it under the app icon or menu), then select "+label(second)+". If the option is missing, this phone or app may not offer split screen.";
        AlertDialog.Builder builder=new AlertDialog.Builder(this)
                .setTitle(popup?"Use your phone’s pop-up view":"Use your phone’s split screen")
                .setMessage(message).setNegativeButton("Cancel",(d,w)->finish())
                .setPositiveButton("Open "+firstLabel,(d,w)->{
                    try{if(SavedAppPairs.activeLauncher(this,first))startActivity(AppLaunch.fromSidebar(first));}
                    catch(RuntimeException unavailable){Toast.makeText(this,"This app couldn’t be opened.",Toast.LENGTH_SHORT).show();}
                    finish();
                }).setOnCancelListener(d->finish());
        if(!popup)builder.setNeutralButton("Save pair",(d,w)->{
            if(SavedAppPairs.save(this,first,second))Toast.makeText(this,"App pair saved.",Toast.LENGTH_SHORT).show();
            finish();
        });
        builder.show();
    }
    private String label(ComponentName c){
        try{
            PackageManager pm=getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(c.getPackageName(),0)).toString();
        }catch(PackageManager.NameNotFoundException|RuntimeException ignored){return c.getPackageName();}
    }
}
