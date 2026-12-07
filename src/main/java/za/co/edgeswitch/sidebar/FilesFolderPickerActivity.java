package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

/** Only the system-provided folder permission prompt leaves the floating panel. */
public final class FilesFolderPickerActivity extends Activity {
    private static final int TREE=508;
    static Intent launch(Context context) {
        return new Intent(context,FilesFolderPickerActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
    static Intent picker() {
        return new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if(state==null) {
            try { startActivityForResult(picker(),TREE); }
            catch (RuntimeException unavailable) {
                Toast.makeText(this,"Android’s folder picker is unavailable.",Toast.LENGTH_SHORT).show();
                returnToFiles();
            }
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request!=TREE)return;
        if(result==RESULT_OK&&!FilesFolders.accept(this,data))
            Toast.makeText(this,"Android didn’t grant read access to that folder.",Toast.LENGTH_SHORT).show();
        returnToFiles();
    }
    private void returnToFiles(){
        if(Settings.canDrawOverlays(this)) try {
            startForegroundService(new Intent(this,SidebarService.class).setAction(SidebarService.OPEN_FILES));
        } catch (RuntimeException unavailable) { /* The handle can reopen it. */ }
        finish();
    }
}
