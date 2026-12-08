package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;

public final class BackupTest extends Instrumentation {
    private Context context;
    private Activity backup;
    private Uri document;
    private SharedPreferences sidebar, tags, windows, presentation, folders;
    private static final String PIN = "captured:dGVzdC5maXh0dXJl:ZG93bmxvYWQ";
    private static final String PIN_DATA = "[{\"pkg\":\"test.fixture\",\"id\":\"download\",\"label\":\"Downloads\"}]";
    private static final String COMPONENT = "floating-layout:test.fixture/.Fixture";
    private static final String ROOT_PARENT_SETTING = AppLaunch.ROOT_OPT_IN;
    private static final String ARCHIVED="Saved fixture notification";
    private static final String NEWER="Newer fixture notification";

    @Override public void onCreate(Bundle state) {super.onCreate(state);start();}

    @Override public void onStart() {
        Bundle out=new Bundle();
        try {
            context=getTargetContext();
            sidebar=Ui.prefs(context);
            tags=context.getSharedPreferences("search_tags",0);
            windows=android.preference.PreferenceManager.getDefaultSharedPreferences(context);
            presentation=context.getSharedPreferences("floating-window-presentation",0);
            folders=context.getSharedPreferences("switch-folder-layouts",0);
            ContentValues v=new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME,"edgeswitch-backup-fixture-"+SystemClock.elapsedRealtime()+".zip");
            v.put(MediaStore.MediaColumns.MIME_TYPE,"application/zip");
            document=context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            require(document!=null,"Could not create test document");
            try(java.io.OutputStream outFile=context.getContentResolver().openOutputStream(document,"wt")) {
                require(outFile!=null,"Could not open test document for writing");
            }

            seed();
            seedNotification('a',ARCHIVED,System.currentTimeMillis()-60000,true);
            // Exercise Settings -> Backup/restore, then the exact buttons and results used with SAF.
            Activity main=startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            ActivityMonitor openBackup=addMonitor(BackupActivity.class.getName(),null,false);
            click(main,"Backup and restore");
            backup=openBackup.waitForActivityWithTimeout(20000);
            removeMonitor(openBackup);
            require(backup!=null,"Settings did not open backup screen");
            clickPicker("Create backup",Intent.ACTION_CREATE_DOCUMENT);
            await(()->length()>0,"Export did not create document content");
            // Do not reuse the external URI for simulation until export writer has closed.
            await(()->enabled("Create backup"),"Export did not finish");
            byte[] zipBytes;
            try(InputStream in=context.getContentResolver().openInputStream(document)) {zipBytes=readBytes(in);}
            try(BackupDocument saved=BackupDocument.read(context,new ByteArrayInputStream(zipBytes))){
                require(saved.archivedCount==1,"Saved archive did not reach the backup document");
            }
            byte[] bytes;
            try(java.util.zip.ZipInputStream zip=new java.util.zip.ZipInputStream(new ByteArrayInputStream(zipBytes))){
                require("settings.json".equals(zip.getNextEntry().getName()),"Settings entry missing");
                bytes=readBytes(zip);
                BackupData.decode(new ByteArrayInputStream(bytes));
            }
            try(BackupDocument old=BackupDocument.read(context,new ByteArrayInputStream(bytes))){
                require(old.archivedCount==0,"Legacy settings backup contains unexpected archive rows");
            }
            String json=new String(bytes,StandardCharsets.UTF_8);
            require(!json.contains(ROOT_PARENT_SETTING)&&!json.contains("shortcut_capture_active")
                    && !json.contains("root_consent"),"Permissions or Home state leaked into export");

            reject(json.replace("\"version\":1","\"version\":2"));
            reject(json.replace("\"version\":1","\"version\":1,\"version\":1"));
            reject(json.replace("\"left\":true","\"left\":\"true\""));
            reject(json.replace("\"left\":true","\"root_consent\":true"));
            reject(json.replace("\"panel_portrait_width\":332","\"panel_portrait_width\":0"));
            reject(json.replace("\"panel_landscape_x\":450","\"panel_landscape_x\":10001"));
            reject(json.replace("test.fixture","bad/pkg"));
            reject(json.replace("Downloads","Download\\\\u000AOther"));
            reject(json.replace("Downloads",""));
            reject(json+"{}");
            reject(json.substring(0,json.length()-1));
            expectInvalid(new byte[2 * 1024 * 1024+1]);

            // Simulate a process interruption part-way through writing preferences.
            java.io.File journal=new java.io.File(context.getNoBackupFilesDir(),"settings-restore-journal.json");
            try(java.io.FileOutputStream file=new java.io.FileOutputStream(journal)) {file.write(bytes);}
            clearExample();
            BackupData.recoverPending(context);
            require(!journal.exists()&&PIN.equals(sidebar.getString("pins",""))
                    && "folder".equals(tags.getString(PIN,"")),"Interrupted restore did not roll back");

            clearExample();
            NotificationArchiveStore.clear(context);
            seedNotification('b',NEWER,System.currentTimeMillis(),true);
            seedNotification('c',"Expired fixture",System.currentTimeMillis()-NotificationArchivePolicy.RETENTION_MS-60000,false);
            clickPicker("Restore from backup",Intent.ACTION_OPEN_DOCUMENT);
            await(()->dialogShowing(),"Snapshot replacement was not confirmed");
            require(sidebar.getString("pins","").isEmpty(),"Restore wrote before confirmation");
            choose(DialogInterface.BUTTON_NEGATIVE);
            require(sidebar.getString("pins","").isEmpty(),"Cancelling changed preferences");
            require(archiveTitles().equals(java.util.Collections.singletonList(NEWER)),"Cancelling changed the archive");

            clickPicker("Restore from backup",Intent.ACTION_OPEN_DOCUMENT);
            await(()->dialogShowing(),"Second restore confirmation missing");
            choose(DialogInterface.BUTTON_POSITIVE);
            await(()->sidebar.getString("pins","").equals(PIN)&&backup.isFinishing(),"Restore did not complete");
            require(PIN_DATA.equals(sidebar.getString(SavedShortcuts.PREF,"")),"Shortcut identity changed");
            require(PIN.equals(sidebar.getString("recent","")),"Recents missing");
            require("folder".equals(tags.getString(PIN,""))&&!tags.contains("added-after-export"),"Tags were not replaced");
            require("test.iconpack".equals(sidebar.getString("icon_pack","")),"Icon pack missing");
            require(sidebar.getBoolean(Ui.COMPACT_PANEL,false)&&sidebar.getBoolean(Ui.KEYBOARD_ON_LAUNCH,false)&&sidebar.getInt("handle_y",0)==444,"Sidebar settings missing");
            require(sidebar.getInt("panel_portrait_width",0)==332&&sidebar.getInt("panel_portrait_height",0)==508
                    &&sidebar.getInt("panel_landscape_x",0)==450,"Resized sidebar geometry missing");
            require("12 23 345 567".equals(windows.getString(COMPONENT,"")),"Window layout missing");
            require(!presentation.getBoolean("live_miniature",true)&&folders.getInt("windowsX",0)==55,"Bubble settings missing");
            require(!sidebar.getBoolean(ROOT_PARENT_SETTING,false)&&!sidebar.getBoolean("shortcut_capture_active",false),
                    "Restore changed saved privilege or Home session grants");
            require(!BackupData.hasPending(context),"Restore journal not cleaned up");
            require(archiveTitles().equals(java.util.Arrays.asList(NEWER,ARCHIVED)),"Archive restore did not safely merge");
            try(BackupDocument repeated=BackupDocument.read(context,new ByteArrayInputStream(zipBytes))){
                require(repeated.restore(context)==0,"Re-import duplicated notifications");
            }
            try(BackupDocument old=BackupDocument.read(context,new ByteArrayInputStream(bytes))){
                require(old.restore(context)==0&&archiveTitles().equals(java.util.Arrays.asList(NEWER,ARCHIVED)),
                        "Old backup changed existing notifications");
            }
            out.putString("stream","\nPASS: backup & restore buttons, SAF result contract, validation, interrupted restore recovery, confirmation, pins, tags, recents, layout, icon selection, archive merge and legacy compatibility.\n");
            finish(Activity.RESULT_OK,out);
        } catch(Throwable e) {
            out.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(e));
            finish(Activity.RESULT_CANCELED,out);
        } finally {
            if(document!=null) context.getContentResolver().delete(document,null,null);
        }
    }

    private void seedNotification(char key,String title,long stamp,boolean eligible)throws IOException{
        char[] stable=new char[64];
        java.util.Arrays.fill(stable,key);
        java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
        BackupArchive.Writer writer=new BackupArchive.Writer(bytes);
        writer.row(new BackupArchive.Row(new String(stable),stamp,"test.fixture",title,"Example body"));
        writer.finish();
        require(NotificationArchiveStore.mergeBackup(context,new ByteArrayInputStream(bytes.toByteArray()))==(eligible?1:0),
                "Wrong archive eligibility");
    }

    private java.util.List<String> archiveTitles(){
        java.util.ArrayList<String> titles=new java.util.ArrayList<>();
        for(NotificationArchiveWire.Row row:NotificationArchiveStore.page(context,0,""))titles.add(row.title);
        return titles;
    }

    private void seed() {
        require(sidebar.edit().putBoolean("left",true).putInt("handle_y",444).putInt("tab",4)
                .putInt("panel_portrait_width",332).putInt("panel_portrait_height",508)
                .putInt("panel_landscape_x",450)
                .putBoolean(Ui.KEYBOARD_ON_LAUNCH,true).putBoolean(Ui.COMPACT_PANEL,true).putString("pins",PIN).putString("recent",PIN)
                .putString(SavedShortcuts.PREF,PIN_DATA).putString("icon_pack","test.iconpack")
                .putBoolean(ROOT_PARENT_SETTING,true).putBoolean("shortcut_capture_active",true).commit(),"Unable to seed sidebar");
        require(tags.edit().putString(PIN,"folder").commit(),"Unable to seed tags");
        require(windows.edit().putString(COMPONENT,"12 23 345 567").commit(),"Unable to seed windows");
        require(presentation.edit().putBoolean("live_miniature",false).commit(),"Unable to seed presentation");
        require(folders.edit().putInt("windowsX",55).commit(),"Unable to seed folders");
    }

    private void clearExample() {
        sidebar.edit().remove("pins").remove("recent").remove(SavedShortcuts.PREF).remove("icon_pack")
                .remove("panel_portrait_width").remove("panel_portrait_height").remove("panel_landscape_x")
                .remove("left").remove("handle_y").remove(Ui.KEYBOARD_ON_LAUNCH).remove(Ui.COMPACT_PANEL)
                .putBoolean(ROOT_PARENT_SETTING,false).putBoolean("shortcut_capture_active",false).commit();
        tags.edit().remove(PIN).putString("added-after-export","temporary").commit();
        windows.edit().remove(COMPONENT).commit();
        presentation.edit().remove("live_miniature").commit();
        folders.edit().remove("windowsX").commit();
    }

    private void clickPicker(String label,String action) throws IntentFilter.MalformedMimeTypeException {
        // Return an app-owned MediaStore URI where Android's document picker returns the selected URI.
        ActivityResult result=new ActivityResult(Activity.RESULT_OK,new Intent().setData(document));
        IntentFilter filter=new IntentFilter(action);
        filter.addCategory(Intent.CATEGORY_OPENABLE);
        filter.addDataType("*/*");
        ActivityMonitor blockPicker=addMonitor(filter,result,true);
        click(backup,label);
        if(Intent.ACTION_CREATE_DOCUMENT.equals(action)){
            require(dialogShowing(),"Privacy warning did not appear");
            choose(DialogInterface.BUTTON_POSITIVE);
        }
        require(checkMonitorHit(blockPicker,1),"Picker did not request "+action);
    }

    private void click(Activity activity,String label) {
        runOnMainSync(()->{
            View view=find(activity.getWindow().getDecorView(),label);
            require(view!=null&&view.performClick(),"Missing "+label);
        });
    }

    private boolean enabled(String label) {
        final boolean[] state={false};
        runOnMainSync(()->{
            View v=find(backup.getWindow().getDecorView(),label);
            state[0]=v!=null&&v.isEnabled();
        });
        return state[0];
    }

    private AlertDialog dialog() {
        try {
            Field f=BackupActivity.class.getDeclaredField("confirmation");
            f.setAccessible(true);
            return (AlertDialog)f.get(backup);
        } catch(ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private boolean dialogShowing() {
        final boolean[] state={false};
        runOnMainSync(()->{AlertDialog d=dialog();state[0]=d!=null&&d.isShowing();});
        return state[0];
    }

    private void choose(int button) {
        runOnMainSync(()->require(dialog().getButton(button).performClick(),"Missing confirmation button"));
        waitForIdleSync();
    }

    private static View find(View v,String label) {
        if(v instanceof TextView&&label.contentEquals(((TextView)v).getText())) return v;
        if(v instanceof ViewGroup) for(int i=0;i<((ViewGroup)v).getChildCount();i++) {
            View hit=find(((ViewGroup)v).getChildAt(i),label);
            if(hit!=null) return hit;
        }
        return null;
    }

    private int length() throws IOException {
        try(InputStream in=context.getContentResolver().openInputStream(document)) {return readBytes(in).length;}
    }

    private static byte[] readBytes(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
        byte[] b=new byte[4096];
        for(int n;(n=in.read(b))!=-1;) out.write(b,0,n);
        return out.toByteArray();
    }

    private void reject(String input) throws IOException {expectInvalid(input.getBytes(StandardCharsets.UTF_8));}
    private void expectInvalid(byte[] input) throws IOException {
        try { BackupData.decode(new ByteArrayInputStream(input)); }
        catch(IOException ok) { return; }
        throw new AssertionError("Malformed backup was accepted");
    }
    private interface Check {boolean test() throws Exception;}
    private void await(Check check,String problem) throws Exception {
        long end=SystemClock.elapsedRealtime()+75000;
        do { if(check.test()) return;SystemClock.sleep(150); }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError(problem);
    }
    private static void require(boolean pass,String message) {if(!pass) throw new AssertionError(message);}
}
