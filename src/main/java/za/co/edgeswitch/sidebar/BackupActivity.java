package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Backup and restore using only user-selected Storage Access Framework documents. */
public final class BackupActivity extends Activity {
    static final int SAVE = 225, OPEN = 226;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private TextView exportButton, importButton;
    private AlertDialog confirmation;
    private BackupDocument pendingDocument;
    private boolean busy;
    private final FreezerDeviceAuth lockAuth=new FreezerDeviceAuth(this);
    private static final String SCOPE =
            "The backup includes your EdgeSwitch settings, pins, tags, recents, icon pack, saved window layouts and saved notification archive. "
          + "It does not contain other apps or their data, active windows, or Android permissions. "
          + "Some saved shortcuts may need to be added again after reinstalling or switching phones. "
          + "It is not encrypted and can contain private notification text and other personal data. Save it only somewhere you trust.";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.Palette colors=new Ui.Palette(this);
        ScrollView page=new ScrollView(this);
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackgroundColor(colors.bg);
        int pad=Ui.dp(this,22);
        content.setPadding(pad,pad,pad,pad);
        if(Build.VERSION.SDK_INT>=30) content.setOnApplyWindowInsetsListener((v,w)->{
            android.graphics.Insets a=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            content.setPadding(pad+a.left,pad+a.top,pad+a.right,pad+a.bottom);
            return w;
        });
        else page.setFitsSystemWindows(true);
        page.setFillViewport(true);
        page.addView(content);
        TextView title=Ui.label(this,"Backup and restore",27,colors.text);
        title.setAccessibilityHeading(true);
        Ui.place(this,content,title,6);
        Ui.place(this,content,Ui.label(this,SCOPE,15,colors.sub),10);
        exportButton=Ui.action(this,"Create backup",true,colors);
        exportButton.setOnClickListener(v->confirmation=new AlertDialog.Builder(this)
                .setTitle("Back up private notification text?")
                .setMessage("The backup includes your saved notifications. The file is not encrypted. Choose a trusted location, and don’t share it unless you mean to share that information.")
                .setNegativeButton("Cancel",null).setPositiveButton("Choose location",(d,w)->withAppLockAuth("Authenticate to export backup",()->choose(SAVE))).show());
        Ui.place(this,content,exportButton,16);
        importButton=Ui.action(this,"Restore from backup",false,colors);
        importButton.setOnClickListener(v->withAppLockAuth("Authenticate to restore backup",()->choose(OPEN)));
        Ui.place(this,content,importButton,8);
        setContentView(page);
        SettingsFinder.reveal(this,page);
    }

    private void withAppLockAuth(String reason,Runnable work){
        if(!AppLockConfig.enabled(this)){work.run();return;}
        lockAuth.start(reason,ok->{if(ok&&lockAuth.ready()&&alive())work.run();});
    }

    private void choose(int request) {
        if(busy) return;
        Intent i=new Intent(request==SAVE?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE);
        if(request==SAVE) {
            i.setType("application/zip");
            i.putExtra(Intent.EXTRA_TITLE,"EdgeSwitch-backup.zip");
        } else {
            // Document providers can label JSON as text/plain or application/octet-stream.
            // The contents, not the supplied type or file name, are fully validated before restore.
            i.setType("*/*");
        }
        try { startActivityForResult(i,request); }
        catch(ActivityNotFoundException unavailable) { toast("Android’s document picker is not available."); }
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        lockAuth.result(request,result);
        if(result!=RESULT_OK||data==null||busy||(request!=SAVE&&request!=OPEN)) return;
        Uri uri=data.getData();
        if(uri==null||!"content".equals(uri.getScheme())) {toast("Choose a file from Android’s document picker.");return;}
        withAppLockAuth(request==SAVE?"Confirm backup export":"Confirm backup import",()->{
            if(request==SAVE)write(uri);else read(uri);
        });
    }

    private void write(Uri selected) {
        setBusy(true);
        Context app=getApplicationContext();
        IO.execute(()->{
            boolean ok=false;
            try {
                try(OutputStream out=app.getContentResolver().openOutputStream(selected,"wt")) {
                    if(out==null) throw new IOException("No output stream");
                    BackupDocument.write(app,out);
                }
                ok=true;
            }catch(IOException|RuntimeException ignored) {}
            String message=ok?"EdgeSwitch backup saved.":"Could not save the backup. Choose another location and retry.";
            runOnUiThread(()->{ if(alive()){setBusy(false);toast(message);} });
        });
    }

    private void read(Uri selected) {
        setBusy(true);
        Context app=getApplicationContext();
        IO.execute(()->{
            BackupDocument backup=null;
            try(InputStream in=app.getContentResolver().openInputStream(selected)) { backup=BackupDocument.read(app,in); }
            catch(IOException|RuntimeException ignored) {}
            BackupDocument loaded=backup;
            runOnUiThread(()->{
                if(!alive()) {if(loaded!=null)loaded.close();return;}
                setBusy(false);
                if(loaded==null) { toast("This file is not a supported EdgeSwitch backup, or could not be read.");return; }
                pendingDocument=loaded;
                String notifications=loaded.archivedCount==0?"Your current notification archive won’t be changed."
                        :"The backup includes "+loaded.archivedCount+" archived notifications. Entries within 30 days merge with your archive without replacing saved notifications or adding duplicates.";
                confirmation=new AlertDialog.Builder(this).setTitle("Restore EdgeSwitch?")
                        .setMessage("This replaces your current EdgeSwitch settings, pins, tags, recents and saved layouts with the ones in this backup. "
                                +notifications)
                        .setPositiveButton("Restore",(dialog,which)->{
                            pendingDocument=null;
                            apply(loaded);
                        })
                        .setNegativeButton("Cancel",null).create();
                confirmation.setOnDismissListener(dialog->{
                    if(pendingDocument==loaded){pendingDocument=null;loaded.close();}
                });
                confirmation.show();
            });
        });
    }

    private void apply(BackupDocument loaded) {
        setBusy(true);
        Context app=getApplicationContext();
        IO.execute(()->{
            int added=-1;
            try(BackupDocument backup=loaded){added=backup.restore(app);}
            catch(IOException|RuntimeException ignored) {}
            final int restored=added;
            runOnUiThread(()->{
                if(!alive()) return;
                setBusy(false);
                if(restored>=0) {
                    toast(restored==0?"EdgeSwitch backup restored.":"EdgeSwitch backup restored. "+restored+" archived notifications added.");
                    setResult(RESULT_OK);
                    finish();
                } else toast("Could not finish restoring. Reopen EdgeSwitch before trying again.");
            });
        });
    }

    static void recoverInterruptedRestore(Context c) {
        // Only reads from disk after an interrupted restore. Called before Settings reflects state.
        try { BackupData.recoverPending(c); }
        catch(IOException|RuntimeException ignored) {
            Toast.makeText(c,"An interrupted EdgeSwitch restore could not be rolled back.",Toast.LENGTH_LONG).show();
        }
    }

    private boolean alive() {return !isFinishing()&&!isDestroyed();}
    private void toast(String message) {Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    private void setBusy(boolean value) {
        busy=value;
        exportButton.setEnabled(!value);
        importButton.setEnabled(!value);
    }
    @Override protected void onDestroy() {
        if(confirmation!=null) confirmation.dismiss();
        if(pendingDocument!=null){pendingDocument.close();pendingDocument=null;}
        lockAuth.destroy();
        super.onDestroy();
    }
}
