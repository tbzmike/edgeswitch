package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/** An explicitly temporary Home surface, enabled only for shortcut capture. */
public final class ShortcutCaptureActivity extends Activity {
    static final String SESSION="shortcut_capture_active", RESTORE="shortcut_capture_restore";
    private static final String ORIGINAL="shortcut_capture_original_home";
    private static final String SOLID="pl.solidexplorer2";
    private static final int ROLE_REQUEST=91;
    private LinearLayout content;
    private Ui.Palette colors;
    private AlertDialog selectedShortcutDialog;
    private static final String REPAIR="repair_shortcut_key";
    private String repairMessage;
    private boolean reconnecting;
    private Thread catalogWorker;

    static Intent repairIntent(Activity activity,String key) {
        // Open above the current activity, not as the root intent of a task Android may reuse.
        return new Intent(activity,ShortcutCaptureActivity.class).putExtra(REPAIR,key);
    }

    private SavedShortcuts.Item repairTarget() {
        String key=getIntent().getStringExtra(REPAIR);
        if(key!=null) for(SavedShortcuts.Item item:SavedShortcuts.list(this)) {
            if(key.equals(item.key)) return item;
        }
        return null;
    }


    private ComponentName alias() { return new ComponentName(this,getPackageName()+".ShortcutCaptureHome"); }

    private void eligibility(boolean eligible) {
        getPackageManager().setComponentEnabledSetting(alias(),
                eligible?PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                PackageManager.DONT_KILL_APP);
    }

    static boolean isHome(Activity c) {
        if(Build.VERSION.SDK_INT>=29) {
            RoleManager service=c.getSystemService(RoleManager.class);
            if(service!=null&&service.isRoleAvailable(RoleManager.ROLE_HOME)) return service.isRoleHeld(RoleManager.ROLE_HOME);
        }
        ResolveInfo home=c.getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.MATCH_DEFAULT_ONLY);
        return home!=null&&home.activityInfo!=null&&c.getPackageName().equals(home.activityInfo.packageName);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        colors=new Ui.Palette(this);
        ScrollView page=new ScrollView(this);
        content=new LinearLayout(this);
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
        setContentView(page);
    }

    @Override public void onResume() {
        super.onResume();
        if(Ui.prefs(this).getBoolean(RESTORE,false)&&!isHome(this)) endCapture();
        draw();
    }

    private void draw() {
        content.removeAllViews();
        boolean home=isHome(this);
        SavedShortcuts.Item repair=repairTarget();
        if(repair!=null) {
            drawRepair(repair,home);
            return;
        }
        boolean active=Ui.prefs(this).getBoolean(SESSION,false);
        String original=Ui.prefs(this).getString(ORIGINAL,"your usual launcher");
        addText("Saved shortcuts",27);
        if(home) {
            addText("EdgeSwitch can now scan launcher shortcuts and save their exact Android bindings without adding icons to your home screen. You can also capture individual shortcuts created through Add to Home.",15);
            if(getPackageManager().getLaunchIntentForPackage(SOLID)!=null)
                button("Open Solid Explorer",()->openApp(SOLID));
            button("Open an app to create a shortcut",this::chooseApp);
            button("Index and save launcher shortcuts",()->{
                buttonBusy();
                int revision=ManualData.reserve();
                catalogWorker=new Thread(()->{
                    Thread task=Thread.currentThread();
                    SidebarService.Catalog catalog=SidebarService.buildCatalog(this);
                    int count=task.isInterrupted()?0:SavedShortcuts.bindCatalog(this);
                    runOnUiThread(()->{
                        if(catalogWorker!=task||isFinishing()||isDestroyed()) return;
                        catalogWorker=null;
                        ManualData.Snapshot prior=ManualData.current;
                        ManualData.commit(this,revision,new ManualData.Snapshot(catalog,prior.contacts,prior.iconKey,
                                prior.icons,prior.contactIssue));
                        Toast.makeText(this,count==0?"No available launcher shortcuts were connected."
                                : "Connected "+count+" launcher shortcut"+(count==1?"":"s")+".",
                                Toast.LENGTH_LONG).show();
                        draw();
                    });
                },"EdgeSwitch shortcut index");
                catalogWorker.start();
            });
            button("Reconnect all saved pins",()->{
                buttonBusy();
                new Thread(()->{
                    ShortcutSearch.refreshProtected(this);
                    int count=SavedShortcuts.bindPinned(this);
                    runOnUiThread(()->{
                        if(isFinishing()||isDestroyed()) return;
                        Toast.makeText(this,count==0?"No available saved pins to reconnect. Unfreeze their apps first."
                                : "Connected "+count+" available shortcut"+(count==1?"":"s")+".",
                                Toast.LENGTH_LONG).show();
                        draw();
                    });
                },"EdgeSwitch reconnect pins").start();
            });
            button("Restore "+original,this::restore);
        } else {
            addText("Published app shortcuts are searchable automatically. To scan more, Android requires temporary Home access for launcher-only shortcuts. Choose EdgeSwitch Shortcut Capture, tap Index and save launcher shortcuts, then restore your usual launcher. No root needed for discovery.",15);
            button(active?"Choose EdgeSwitch Shortcut Capture":"Start shortcut capture",this::requestCapture);
            if(active) button("Cancel capture",()->{endCapture();draw();});
        }
        List<String> pinned=AppOrder.decode(Ui.prefs(this).getString("pins",""));
        for(SavedShortcuts.Item item:SavedShortcuts.list(this)) {
            if(!item.captured&&!pinned.contains(item.key)) continue;
            String owner=ownerLabel(item.pkg);
            button(item.label+" · "+owner,()->selectedShortcutDialog=new AlertDialog.Builder(this)
                .setTitle(item.label).setMessage(owner)
                .setPositiveButton("Open",(d,w)->openItem(item))
                .setNeutralButton("Remove from EdgeSwitch",(d,w)->{SavedShortcuts.remove(this,item);draw();})
                .setNegativeButton("Cancel",null).show());
        }
        if(!home) button("Back to EdgeSwitch settings",this::finish);
        SettingsFinder.reveal(this,content);
    }

    private void drawRepair(SavedShortcuts.Item item,boolean home) {
        String owner=ownerLabel(item.pkg);
        addText(item.captured?"Reconnect saved shortcut":"App shortcut unavailable",27);
        addText(item.label+" · "+owner,18);
        addText(repairMessage!=null?repairMessage:
                item.captured?"EdgeSwitch kept this pin. Android can drop the connection when its app is frozen."
                :"Android could not open this exact published shortcut. Private shortcuts require access granted by Android to a launcher. You can choose EdgeSwitch temporarily or refresh the shortcut in its original app. Your Home app will not change automatically.",15);
        if(reconnecting) {
            addText("Checking this shortcut…",15);
            return;
        }
        button("Try opening this shortcut",()->openItem(item));
        if(home) {
            button("Reconnect this shortcut",()->reconnect(item));
            button("Open "+owner,()->openApp(item.pkg));
            addText("If the shortcut is not listed by Android, open its original app and recreate that same shortcut using Add to Home. Then restore your usual Home app.",15);
            button("Restore "+Ui.prefs(this).getString(ORIGINAL,"your usual launcher"),this::restore);
        } else {
            addText("If it still does not open, reconnect it using Android’s Home app chooser. EdgeSwitch will not switch your launcher without your approval.",15);
            button("Choose EdgeSwitch temporarily",this::requestCapture);
            button("Open "+owner+" to refresh its shortcuts",()->openApp(item.pkg));
            button("Back",this::finish);
        }
    }

    private void reconnect(SavedShortcuts.Item item) {
        reconnecting=true;
        draw();
        new Thread(()->{
            boolean connected=SavedShortcuts.bindOne(this,item.key);
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()) return;
                reconnecting=false;
                repairMessage=connected?"Android reconnected this exact shortcut. You can restore your usual launcher."
                        :"Android did not offer this shortcut. Open its original app and try reconnecting again. If the app no longer offers it, recreate it there.";
                draw();
            });
        },"EdgeSwitch reconnect one pin").start();
    }

    private void buttonBusy() {
        content.removeAllViews();
        addText("Reconnecting available saved shortcuts…",19);
    }

    private void addText(String label,int sp) { Ui.place(this,content,Ui.label(this,label,sp,colors.text),10); }
    private void button(String label,Runnable click) {
        TextView button=Ui.action(this,label,false,colors);
        button.setSingleLine(false);
        button.setOnClickListener(v->click.run());
        Ui.place(this,content,button,8);
    }

    private String ownerLabel(String pkg) {
        PackageManager pm=getPackageManager();
        try { return pm.getApplicationInfo(pkg,0).loadLabel(pm).toString(); }
        catch(PackageManager.NameNotFoundException ignored) { return pkg; }
    }

    private void chooseApp() {
        PackageManager pm=getPackageManager();
        List<ResolveInfo> matches=pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER),0);
        java.util.LinkedHashMap<String,String> labels=new java.util.LinkedHashMap<>();
        for(ResolveInfo entry:matches) if(entry.activityInfo!=null&&!getPackageName().equals(entry.activityInfo.packageName))
            labels.putIfAbsent(entry.activityInfo.packageName,entry.loadLabel(pm).toString());
        List<String> pkgs=new ArrayList<>(labels.keySet());
        pkgs.sort((a,b)->String.CASE_INSENSITIVE_ORDER.compare(labels.get(a),labels.get(b)));
        CharSequence[] names=new CharSequence[pkgs.size()];
        for(int i=0;i<pkgs.size();i++) names[i]=labels.get(pkgs.get(i));
        new AlertDialog.Builder(this).setTitle("Choose app").setItems(names,(d,i)->openApp(pkgs.get(i)))
                .setNegativeButton("Cancel",null).show();
    }

    private void openApp(String pkg) {
        try {
            Intent intent=getPackageManager().getLaunchIntentForPackage(pkg);
            if(intent==null) throw new ActivityNotFoundException();
            startActivity(intent);
        } catch(RuntimeException ex) {Toast.makeText(this,"Android could not open that app.",Toast.LENGTH_LONG).show();}
    }

    private void openItem(SavedShortcuts.Item item) {
        SearchAction a=SavedShortcuts.action(this,item,java.util.Collections.emptyMap());
        try {
            if(SearchAction.frozen(this,item.pkg)) {
                startActivity(EnableActivity.forShortcut(this,item.key,FloatActivity.NORMAL));
                return;
            }
            if(a.open(this)) {AppLaunch.remember(this,a.key,a.packageName);return;}
        }catch(RuntimeException ignored){}
        if(!item.captured){ShortcutMenuRequest.openOrRepair(this,a);return;}
        if(repairTarget()==null) startActivity(repairIntent(this,item.key));
        else {
            repairMessage="It still did not open. The saved pin has not been removed.";
            draw();
        }
    }

    private void requestCapture() {
        if(isHome(this)) {draw();return;}
        try {
            ResolveInfo home=getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY);
            String label=home==null||home.activityInfo==null||"android".equals(home.activityInfo.packageName)
                    ?"your usual launcher":home.loadLabel(getPackageManager()).toString();
            Ui.prefs(this).edit().putBoolean(SESSION,true).putBoolean(RESTORE,false).putString(ORIGINAL,label).commit();
            eligibility(true);
            if(Build.VERSION.SDK_INT>=29) {
                RoleManager roles=getSystemService(RoleManager.class);
                if(roles!=null&&roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME),ROLE_REQUEST);
                    return;
                }
            }
            startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
        }catch(RuntimeException e){
            endCapture();
            Toast.makeText(this,"This device did not offer a Home app chooser.",Toast.LENGTH_LONG).show();
            draw();
        }
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==ROLE_REQUEST&&!isHome(this)&&result!=RESULT_OK) endCapture();
        draw();
    }

    private void restore() {
        Ui.prefs(this).edit().putBoolean(RESTORE,true).apply();
        try {startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));}
        catch(RuntimeException ex) {
            Toast.makeText(this,"Open Android Settings → Default apps → Home app.",Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onStop() {
        if(catalogWorker!=null) {
            catalogWorker.interrupt();
            catalogWorker=null;
        }
        super.onStop();
    }

    @Override protected void onDestroy() {
        if(selectedShortcutDialog!=null) selectedShortcutDialog.dismiss();
        super.onDestroy();
    }

    private void endCapture() {
        if(isHome(this)) return;
        Ui.prefs(this).edit().remove(SESSION).remove(RESTORE).remove(ORIGINAL).apply();
        eligibility(false);
    }
}
