package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

/** Optional full-screen host for the same content shown in the floating panel. */
public final class AppUsageActivity extends Activity {
    private static final String PANEL="return_to_usage_panel";
    static final String RETURN_ACTION=SidebarService.OPEN_USAGE;
    private AppUsageView viewer;
    private boolean returning;

    static Intent fullscreenIntent(Context context,Bundle state) {
        return new Intent(context,AppUsageActivity.class).putExtra(PANEL,true)
                .putExtra(AppUsageView.STATE,state).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    // Kept for callers that explicitly ask for the full-screen viewer.
    static Intent panelIntent(Context context) { return fullscreenIntent(context,null); }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::backOrExit);
        Bundle state=saved==null?getIntent().getBundleExtra(AppUsageView.STATE)
                :saved.getBundle(AppUsageView.STATE);
        viewer=new AppUsageView(this,new AppUsageView.Host(){
            @Override public void closeUsage(){exitViewer();}
            @Override public void fullscreenUsage(Bundle ignored){}
            @Override public void requestUsageAccess(){launchUsageAccess(AppUsageActivity.this);}
            @Override public boolean returnsToFloating(){return getIntent().getBooleanExtra(PANEL,false);}
        },state,true);
        setContentView(viewer);
        if(Build.VERSION.SDK_INT>=30) {
            viewer.setOnApplyWindowInsetsListener((view,insets)->{
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()
                        |WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                view.setPadding(bars.left,bars.top,bars.right,bars.bottom);
                return insets;
            });
            viewer.requestApplyInsets();
        }
    }

    @Override protected void onResume(){super.onResume();viewer.onHostResumed();}
    @Override protected void onStop(){viewer.onHostStopped();super.onStop();}
    @Override protected void onDestroy(){if(viewer!=null)viewer.close();super.onDestroy();}

    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        if(!returning)state.putBundle(AppUsageView.STATE,viewer.handoff());
    }

    @Override public void onBackPressed(){backOrExit();}
    private void backOrExit(){if(!viewer.back())exitViewer();}
    private void exitViewer() {
        if(returning||isFinishing())return;
        returning=true;
        if(getIntent().getBooleanExtra(PANEL,false) && Settings.canDrawOverlays(this)) {
            try {
                startForegroundService(new Intent(this,SidebarService.class)
                        .setAction(RETURN_ACTION).putExtra(AppUsageView.STATE,viewer.handoff()));
            } catch(RuntimeException unavailable) {
                Toast.makeText(this,"Couldn’t reopen floating App usage.",Toast.LENGTH_SHORT).show();
            }
        }
        finish();
    }

    static boolean launchUsageAccess(Context context) {
        try {
            Intent intent=new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
            if(!(context instanceof Activity))intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch(RuntimeException unavailable) {
            Toast.makeText(context,"Open Android Settings and search for Usage access.",Toast.LENGTH_LONG).show();
            return false;
        }
    }
}
