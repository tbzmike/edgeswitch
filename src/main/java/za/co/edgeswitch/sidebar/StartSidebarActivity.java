package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

/** A user-visible launcher action, never a background auto-start mechanism. */
public final class StartSidebarActivity extends Activity {
    static final String ACTION = "za.co.edgeswitch.sidebar.action.START_SIDEBAR";
    private static final int OVERLAY_PERMISSION = 63;
    private boolean dispatched;

    static Intent intent(android.content.Context c) {
        return new Intent(c,StartSidebarActivity.class).setAction(ACTION);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        dispatched=state!=null&&state.getBoolean("dispatched");
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("dispatched",dispatched);
        super.onSaveInstanceState(state);
    }

    @Override protected void onPostResume() {
        super.onPostResume();
        if(dispatched)return;
        dispatched=true;
        if(!allowedLaunch()){finish();return;}
        if(Settings.canDrawOverlays(this)){startAndFinish();return;}
        try{
            Intent permission=new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.fromParts("package",getPackageName(),null));
            if(permission.resolveActivity(getPackageManager())==null)permission.setData(null);
            Toast.makeText(this,"Allow display over other apps to start EdgeSwitch.",Toast.LENGTH_LONG).show();
            startActivityForResult(permission,OVERLAY_PERMISSION);
        }catch(RuntimeException unavailable){
            Toast.makeText(this,"Open EdgeSwitch settings to grant overlay permission.",Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==OVERLAY_PERMISSION){
            // Wait for the foreground lifecycle after the Android settings screen returns.
            getWindow().getDecorView().post(()->{
                if(!isFinishing()&&allowedLaunch()&&Settings.canDrawOverlays(this))startAndFinish();
                else finish();
            });
        }
    }

    private boolean allowedLaunch(){
        KeyguardManager lock=getSystemService(KeyguardManager.class);
        return ACTION.equals(getIntent().getAction())&&ManualData.interactive(this)
                &&(lock==null||!lock.isKeyguardLocked());
    }

    private void startAndFinish(){
        try{
            if(!SidebarService.running)startForegroundService(new Intent(this,SidebarService.class));
        }catch(RuntimeException unavailable){
            Toast.makeText(this,"Could not start EdgeSwitch. Try opening its settings.",Toast.LENGTH_LONG).show();
        }finally{finish();}
    }
}
