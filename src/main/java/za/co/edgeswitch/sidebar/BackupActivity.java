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
    private boolean busy;
    private static final String SCOPE =
            "The backup includes your EdgeSwitch settings, pins, tags, recents, icon pack selection and saved window layouts. "
          + "It does not contain other apps or their data, active windows, or Android permissions. "
          + "Some saved shortcuts may need to be added again after reinstalling or switching phones. "
          + "The file can contain private shortcut names, tags and recent activity; keep it somewhere you trust.";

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
        exportButton.setOnClickListener(v->choose(SAVE));
        Ui.place(this,content,exportButton,16);
        importButton=Ui.action(this,"Restore from backup",false,colors);
        importButton.setOnClickListener(v->choose(OPEN));
        Ui.place(this,content,importButton,8);
        setContentView(page);
    }

    private void choose(int request) {
        if(busy) return;
        Intent i=new Intent(request==SAVE?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE);
        if(request==SAVE) {
            i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE,"EdgeSwitch-backup.json");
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
        if(result!=RESULT_OK||data==null||busy||(request!=SAVE&&request!=OPEN)) return;
        Uri uri=data.getData();
        if(uri==null||!"content".equals(uri.getScheme())) {toast("Choose a file from Android’s document picker.");return;}
        if(request==SAVE) write(uri);
        else read(uri);
    }

    private void write(Uri selected) {
        setBusy(true);
        Context app=getApplicationContext();
        IO.execute(()->{
            boolean ok=false;
            try {
                BackupData.recoverPending(app);
                byte[] data=BackupData.encode(BackupData.readCurrent(app));
                try(OutputStream out=app.getContentResolver().openOutputStream(selected,"wt")) {
                    if(out==null) throw new IOException("No output stream");
                    out.write(data);
                    out.flush();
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
            BackupData.Snapshot backup=null;
            try(InputStream in=app.getContentResolver().openInputStream(selected)) { backup=BackupData.decode(in); }
            catch(IOException|RuntimeException ignored) {}
            BackupData.Snapshot loaded=backup;
            runOnUiThread(()->{
                if(!alive()) return;
                setBusy(false);
                if(loaded==null) { toast("This file is not a supported EdgeSwitch backup, or could not be read.");return; }
                confirmation=new AlertDialog.Builder(this).setTitle("Restore EdgeSwitch?")
                        .setMessage("This replaces your current EdgeSwitch settings, pins, tags, recents and saved layouts with the ones in this backup. "
                                +"Create a backup first if you want to keep your current setup.")
                        .setPositiveButton("Restore",(dialog,which)->apply(loaded))
                        .setNegativeButton("Cancel",null).show();
            });
        });
    }

    private void apply(BackupData.Snapshot loaded) {
        setBusy(true);
        Context app=getApplicationContext();
        IO.execute(()->{
            boolean ok=false;
            try { BackupData.restore(app,loaded);ok=true; }
            catch(IOException|RuntimeException ignored) {}
            boolean restored=ok;
            runOnUiThread(()->{
                if(!alive()) return;
                setBusy(false);
                if(restored) {
                    toast("EdgeSwitch backup restored.");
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
        super.onDestroy();
    }
}
