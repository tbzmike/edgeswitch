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
    static final String VOLUME="storage_volume_id";
    static Intent choose(Context context,String volume){return launch(context).putExtra(VOLUME,volume);}
    static Intent storage(Context context) {
        return launch(context).putExtra("storage",true);
    }
    static Intent floating(Context context,boolean storage,Bundle state){
        return launch(context).putExtra("storage",storage).putExtra(FilesActivity.FLOATING,true)
                .putExtra(FilePanel.STATE,state);
    }
    static Intent storageSettings(Context context){
        return new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                android.net.Uri.fromParts("package",context.getPackageName(),null));
    }
    static Bundle selected(Context context) {
        Bundle state=new Bundle();
        android.net.Uri tree=FilesFolders.current(context);
        if(tree!=null)state.putString("tree",tree.toString());
        return state;
    }
    static Intent picker(Context context,String volume) {
        if(volume!=null&&android.os.Build.VERSION.SDK_INT>=29)try {
            android.os.storage.StorageManager manager=context.getSystemService(android.os.storage.StorageManager.class);
            if(manager!=null)for(android.os.storage.StorageVolume candidate:manager.getStorageVolumes()){
                String id=candidate.isPrimary()?"primary":candidate.getUuid();
                if(volume.equals(id))return candidate.createOpenDocumentTreeIntent().addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            }
        }catch(RuntimeException unavailable){}
        return picker();
    }
    static Intent picker() {
        return new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if(state==null) {
            try { startActivityForResult(getIntent().getBooleanExtra("storage",false)?storageSettings(this):picker(this,getIntent().getStringExtra(VOLUME)),TREE); }
            catch (RuntimeException unavailable) {
                Toast.makeText(this,"Android’s folder picker is unavailable.",Toast.LENGTH_SHORT).show();
                returnToFiles(false);
            }
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request!=TREE)return;
        boolean storage=getIntent().getBooleanExtra("storage",false);
        boolean accepted=!storage&&result==RESULT_OK&&FilesFolders.accept(this,data);
        if(!storage&&result==RESULT_OK&&!accepted)
            Toast.makeText(this,"Android didn’t grant read access to that folder.",Toast.LENGTH_SHORT).show();
        returnToFiles(accepted);
    }
    private void returnToFiles(boolean useSelected){
        if(Settings.canDrawOverlays(this)) try {
            startForegroundService(new Intent(this,SidebarService.class).setAction(SidebarService.OPEN_FILES)
                    .putExtra(FilesActivity.FLOATING,getIntent().getBooleanExtra(FilesActivity.FLOATING,false))
                    .putExtra(FilePanel.STATE,useSelected?selected(this):getIntent().getBundleExtra(FilePanel.STATE)));
        } catch (RuntimeException unavailable) { /* The handle can reopen it. */ }
        finish();
    }
}
