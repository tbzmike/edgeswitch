package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

/** Native permission screens are separate; resolving them returns to the floating usage viewer. */
public final class UsageAccessHandoffActivity extends Activity {
    private static final int USAGE_SETTINGS=720;
    static Intent open(Context context,Bundle state){
        return new Intent(context,UsageAccessHandoffActivity.class).putExtra(AppUsageView.STATE,state)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if(state==null) try {
            startActivityForResult(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),USAGE_SETTINGS);
        } catch(RuntimeException unavailable) {
            Toast.makeText(this,"Open Android Settings and search for Usage access.",Toast.LENGTH_LONG).show();
            returnToUsage();
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==USAGE_SETTINGS)returnToUsage();
    }
    private void returnToUsage(){
        if(Settings.canDrawOverlays(this))try {
            startForegroundService(new Intent(this,SidebarService.class).setAction(SidebarService.OPEN_USAGE)
                    .putExtra(AppUsageView.STATE,getIntent().getBundleExtra(AppUsageView.STATE)));
        } catch(RuntimeException unavailable){ /* The chart button is still available on the panel. */ }
        finish();
    }
}
