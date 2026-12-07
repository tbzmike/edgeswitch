package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.ActionMode;
import android.view.WindowManager;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import android.widget.Toast;

/** The optional fullscreen host. The default archive is a child of the sidebar panel. */
public final class NotificationArchiveActivity extends Activity {
    static final String EXTRA_VIEW_STATE="za.co.edgeswitch.sidebar.ARCHIVE_VIEW_STATE";
    private NotificationArchiveView archive;
    private ActionMode selection;
    private OnBackInvokedCallback archiveBack;
    private boolean returning;

    static Intent panelTaskIntent(Context context) {
        return panelTaskIntent(context,null);
    }

    static Intent panelTaskIntent(Context context, Bundle state) {
        Intent intent=new Intent(context,NotificationArchiveActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if(state!=null)intent.putExtra(EXTRA_VIEW_STATE,state);
        return intent;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if(Build.VERSION.SDK_INT>=33){
            archiveBack=this::returnToPanel;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,archiveBack);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        showArchive(state==null?getIntent().getBundleExtra(EXTRA_VIEW_STATE):state.getBundle(EXTRA_VIEW_STATE));
    }

    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        setIntent(intent);
        if(intent.hasExtra(EXTRA_VIEW_STATE))showArchive(intent.getBundleExtra(EXTRA_VIEW_STATE));
    }

    private void showArchive(Bundle state){
        if(archive!=null)archive.dispose();
        archive=new NotificationArchiveView(this,false,state,new NotificationArchiveView.Host() {
            @Override public void switchMode(Bundle saved){showFloating(saved);}
            @Override public void closeArchive(){returnToPanel();}
            @Override public void launchExternal(Intent intent){startActivity(intent);}
            @Override public void launchExternal(IntentSender sender) throws IntentSender.SendIntentException{
                startIntentSender(sender,null,0,0,0);
            }
        });
        setContentView(archive);
        archive.requestFocus();
    }

    @Override public void onBackPressed(){returnToPanel();}

    @Override public void onActionModeStarted(ActionMode mode){
        super.onActionModeStarted(mode);
        selection=mode;
    }

    @Override public void onActionModeFinished(ActionMode mode){
        if(selection==mode)selection=null;
        super.onActionModeFinished(mode);
    }

    private void returnToPanel() {
        if(returning||isFinishing())return;
        if(selection!=null){
            selection.finish();
            return;
        }
        if(archive!=null&&archive.consumeBack())return;
        showFloating(archive==null?null:archive.saveState());
    }

    private void showFloating(Bundle state){
        if(returning||isFinishing())return;
        if(!Settings.canDrawOverlays(this)){
            Toast.makeText(this,"Allow display over other apps to return to the floating archive.",
                    Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        returning=true;
        try{
            // Start while the full-screen host is foreground, before closing its task.
            startForegroundService(new Intent(this,SidebarService.class)
                    .setAction(SidebarService.OPEN_FROM_ARCHIVE).putExtra(EXTRA_VIEW_STATE,state));
        }catch(RuntimeException blocked){
            returning=false;
            Toast.makeText(this,"Couldn’t reopen the floating archive.",Toast.LENGTH_SHORT).show();
            return;
        }
        finish();
    }

    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        if(archive!=null)state.putBundle(EXTRA_VIEW_STATE,archive.saveState());
    }

    @Override protected void onDestroy(){
        if(Build.VERSION.SDK_INT>=33&&archiveBack!=null)
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(archiveBack);
        if(archive!=null)archive.dispose();
        super.onDestroy();
    }
}
