package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.concurrent.TimeUnit;
import rikka.shizuku.Shizuku;

public final class EnableActivity extends Activity {
    static final String TARGET = "target";
    private ComponentName target;
    private SearchAction shortcut;
    private FilesOpener.File chosenFile;
    private FilesOpener.Choice chosenOpener;
    private ShareRouting.Payload chosenShare;
    private java.net.URI chosenLink, chosenMail;
    private String incomingEntry;

    static Intent forFile(android.content.Context context,FilesOpener.File file,
                          FilesOpener.Choice opener,boolean remember) {
        Intent intent=new Intent(context,EnableActivity.class).setData(file.uri)
                .putExtra(TARGET,opener.component.flattenToString())
                .putExtra("file_title",file.title).putExtra("file_mime",file.mime)
                .putExtra("opener_mime",opener.mime).putExtra("keep_opener",remember)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if(file.external) {
            intent.putExtra(FilesOpener.RECEIVED_FILE,true).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(android.content.ClipData.newRawUri("Read-only file",file.uri));
        }
        return intent;
    }

    static Intent forShortcut(android.content.Context c,String key,int mode) {
        return new Intent(c,EnableActivity.class).putExtra("saved_shortcut",key)
                .putExtra(FloatActivity.MODE,mode).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    private String targetPackage() { return shortcut!=null?shortcut.packageName:target.getPackageName(); }
    private TextView note, root, manual, shizuku;
    private ShizukuEnable shizukuJob;
    private boolean askingShizuku;
    private static final int REQUEST_SHIZUKU = 710;
    private final Shizuku.OnRequestPermissionResultListener shizukuPermission = (code, grant) -> {
        if (code != REQUEST_SHIZUKU || !askingShizuku || isFinishing() || isDestroyed()) return;
        askingShizuku = false;
        setWorking(false);
        if (grant == PackageManager.PERMISSION_GRANTED && ShizukuEnable.allowed()) {
            Ui.prefs(this).edit().putBoolean(ShizukuEnable.OPT_IN,true).apply();
            runShizuku();
        } else note.setText("Shizuku permission was not granted. You can use root or Android Settings.");
    };
    private boolean waitingForSettings, working, finished;
    private Thread worker;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        String value = getIntent().getStringExtra(TARGET);
        if (value != null) target = ComponentName.unflattenFromString(value);
        String saved=getIntent().getStringExtra("saved_shortcut");
        if(saved!=null) shortcut=SavedShortcuts.find(this,saved);
        if ((target==null&&shortcut==null)||getPackageName().equals(targetPackage())) { finish(); return; }
        incomingEntry=getIntent().getStringExtra("incoming_route_entry");
        if(!routeStillAllowed()){finish();return;}
        if(getIntent().getBooleanExtra(MailLinkRouting.PRIVATE_REQUEST,false)){
            if(target==null||saved!=null||!Intent.ACTION_SENDTO.equals(getIntent().getAction())){finish();return;}
            chosenMail=RouteInput.mail(getIntent().getDataString());
            if(chosenMail==null||MailLinkRouting.find(this,chosenMail,target)==null){finish();return;}
        } else if(getIntent().getBooleanExtra(WebLinkRouting.PRIVATE_REQUEST,false)){
            if(target==null||saved!=null||!Intent.ACTION_VIEW.equals(getIntent().getAction())
                    ||getIntent().getData()==null){finish();return;}
            chosenLink=SharedWebLinks.parse(getIntent().getData().toString(),false);
            if(chosenLink==null||WebLinkRouting.find(this,chosenLink,target)==null){finish();return;}
        } else if(getIntent().getBooleanExtra(ShareRouting.PRIVATE_REQUEST,false)) {
            if(target==null||saved!=null) {finish();return;}
            chosenShare=ShareRouting.inspect(this,getIntent(),false);
            if(chosenShare==null||ShareRouting.find(this,chosenShare,target)==null) {finish();return;}
        } else if(getIntent().getData()!=null) {
            if(target==null||saved!=null) {finish();return;}
            chosenFile=FilesOpener.inspectEnable(this,getIntent());
            if(chosenFile!=null)for(FilesOpener.Choice choice:FilesOpener.choices(this,chosenFile))
                if(target.equals(choice.component)&&choice.mime.equals(getIntent().getStringExtra("opener_mime"))) {
                    chosenOpener=choice;
                    break;
                }
            if(chosenOpener==null) {finish();return;}
        }
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        int inset = Ui.dp(this,24);
        screen.setPadding(inset,inset,inset,inset);
        screen.setOnApplyWindowInsetsListener((v,w) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                screen.setPadding(inset+bars.left,inset+bars.top,inset+bars.right,inset+bars.bottom);
            }
            return w;
        });
        if (Build.VERSION.SDK_INT < 35) screen.setFitsSystemWindows(true);
        Ui.Palette p = new Ui.Palette(this);
        screen.setBackgroundColor(p.bg);
        String label;
        try {
            ApplicationInfo app = getPackageManager().getApplicationInfo(targetPackage(),AppLaunch.MATCH_INACTIVE);
            label = app.loadLabel(getPackageManager()).toString();
        } catch (PackageManager.NameNotFoundException ex) { label = targetPackage(); }
        Ui.place(this,screen,Ui.label(this,"Enable " + label,27,p.text),14);
        note = Ui.label(this,"Android only lets a privileged app enable another app automatically.",15,p.sub);
        Ui.place(this,screen,note,12);
        shizuku = Ui.action(this,"Allow one-tap enable with Shizuku",true,p);
        shizuku.setOnClickListener(v -> askShizuku());
        Ui.place(this,screen,shizuku,14);
        root = Ui.action(this,"Allow one-tap enable with root",true,p);
        root.setOnClickListener(v -> runRoot(true));
        Ui.place(this,screen,root,20);
        manual = Ui.action(this,"Enable manually in Android Settings",false,p);
        manual.setOnClickListener(v -> openAppInfo());
        Ui.place(this,screen,manual,8);
        TextView cancel = Ui.action(this,"Cancel",false,p);
        cancel.setOnClickListener(v -> finish());
        Ui.place(this,screen,cancel,8);
        setContentView(screen);
        Shizuku.addRequestPermissionResultListener(shizukuPermission);
        waitingForSettings = b != null && b.getBoolean("waitingSettings");
        if (!waitingForSettings && !openIfReady()) {
            if(DhizukuFreezer.owns(this,targetPackage())){
                defrostWithDhizuku();
            } else if (Ui.prefs(this).getBoolean(ShizukuEnable.OPT_IN,false) && ShizukuEnable.allowed()) {
                runShizuku();
            } else if (Ui.prefs(this).getBoolean(AppLaunch.ROOT_OPT_IN,false)) {
                runRoot(false);
            }
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (waitingForSettings) {
            waitingForSettings = false;
            if (!openIfReady()) note.setText("Still disabled. Tap Enable in Android Settings, then return here.");
        }
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("waitingSettings",waitingForSettings);
    }

    private boolean openIfReady() {
        if (finished || (target==null&&shortcut==null)) return finished;
        if(DhizukuFreezer.owns(this,targetPackage()))return false;
        if(!routeStillAllowed()){finished=true;finish();return true;}
        PackageManager pm = getPackageManager();
        try {
            ApplicationInfo app = pm.getApplicationInfo(targetPackage(),AppLaunch.MATCH_INACTIVE);
            if (AppLaunch.isDisabled(pm,app)) return false;
            if(chosenMail!=null){
                if(!MailLinkRouting.open(this,chosenMail,getIntent(),target)){
                    note.setText("Enabled, but this app can no longer compose the email.");
                    return true;
                }
                finished=true;setResult(RESULT_OK);finish();return true;
            }
            if(chosenLink!=null){
                if(!WebLinkRouting.open(this,chosenLink,target)){
                    note.setText("Enabled, but this app can no longer open the selected link.");
                    return true;
                }
                finished=true;setResult(RESULT_OK);finish();return true;
            }
            if(chosenShare!=null) {
                if(!ShareRouting.launch(this,chosenShare,target)){
                    note.setText("Enabled, but this app can no longer receive the share.");
                    return true;
                }
                if(getIntent().getBooleanExtra("keep_share_app",false))
                    ShareRouting.remember(this,chosenShare,target);
                finished=true;
                setResult(RESULT_OK);
                finish();
                return true;
            }
            if(chosenFile!=null) {
                if(!FilesOpener.launch(this,chosenFile,chosenOpener)) {
                    note.setText("Enabled, but this app can no longer open the selected file.");
                    return true;
                }
                if(getIntent().getBooleanExtra("keep_opener",false))
                    FilesOpener.remember(this,chosenFile,chosenOpener);
                finished=true;
                finish();
                return true;
            }
            int mode=getIntent().getIntExtra(FloatActivity.MODE,FloatActivity.NORMAL);
            if(shortcut!=null) {
                if(mode==FloatActivity.NORMAL) {
                    if(!shortcut.open(this)) {
                        finished=true;
                        startActivity(ShortcutCaptureActivity.repairIntent(this,shortcut.key));
                        finish();
                        return true;
                    }
                    AppLaunch.remember(this,shortcut.key,shortcut.packageName);
                } else {
                    Intent handoff=FloatActivity.actionIntent(this,shortcut,null,shortcut.key,mode);
                    if(handoff==null||!FloatActivity.supported(this)) {
                        note.setText("Enabled. Floating is unavailable. Open the saved shortcut normally.");
                        return true;
                    }
                    startActivity(handoff);
                }
                finished=true;
                finish();
                return true;
            }
            Intent intent = AppLaunch.enabledIntent(pm,target);
            if (intent == null) {
                note.setText("Enabled, but Android found no launchable screen for this app.");
                return true;
            }
            if (mode!=FloatActivity.NORMAL || FloatActivity.manages(intent.getComponent())) {
                if (!FloatActivity.supported(this)) {
                    note.setText("Enabled. Floating is unavailable. Tap the app normally to open it.");
                    return true;
                }
                startActivity(FloatActivity.intent(this,intent.getComponent(),mode));
            } else {
                startActivity(intent);
                AppLaunch.remember(this,intent.getComponent());
            }
            finished = true;
            finish();
            return true;
        } catch (PackageManager.NameNotFoundException ex) {
            note.setText("This app is no longer installed for the current profile.");
            return true;
        } catch (RuntimeException ex) {
            Log.w("EdgeSwitch","Could not open re-enabled app",ex);
            note.setText("Android did not let EdgeSwitch open this app.");
            return true;
        }
    }

    private void openAppInfo() {
        if (working) return;
        try {
            waitingForSettings = true;
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package",targetPackage(),null)));
        } catch (RuntimeException ex) {
            waitingForSettings = false;
            note.setText("Could not open App info. Enable the app from Android Settings.");
        }
    }

    private void setWorking(boolean busy) {
        working = busy;
        root.setEnabled(!busy);
        manual.setEnabled(!busy);
        shizuku.setEnabled(!busy);
    }

    private void defrostWithDhizuku(){
        setWorking(true);
        note.setText("Defrosting with Dhizuku…");
        final String pkg=targetPackage();
        worker=new Thread(()->{
            boolean changed=DhizukuFreezer.change(this,pkg,null,false,
                    ()->ManualData.interactive(this)&&!Thread.currentThread().isInterrupted());
            if(changed)AutoFreeze.rememberChanged(pkg);
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                worker=null;
                setWorking(false);
                if(!openIfReady())note.setText("Couldn’t defrost this app. Check your connection in Dhizuku freezer.");
            });
        },"EdgeSwitch Dhizuku defrost");
        worker.start();
    }

    private void askShizuku() {
        if (working || finished || openIfReady() || !fileStillAvailable()) return;
        if (!ShizukuEnable.available()) {
            note.setText("Start Shizuku v13 or newer first, then tap this button again.");
            return;
        }
        try {
            if (ShizukuEnable.allowed()) {
                Ui.prefs(this).edit().putBoolean(ShizukuEnable.OPT_IN,true).apply();
                runShizuku();
            } else if (Shizuku.shouldShowRequestPermissionRationale()) {
                note.setText("Allow EdgeSwitch in Shizuku’s authorized apps, then try again.");
            } else {
                askingShizuku = true;
                setWorking(true);
                note.setText("Approve EdgeSwitch in Shizuku to enable only apps you tap.");
                Shizuku.requestPermission(REQUEST_SHIZUKU);
                shizuku.postDelayed(() -> {
                    if (!askingShizuku || isFinishing() || isDestroyed()) return;
                    askingShizuku = false;
                    setWorking(false);
                    note.setText("No response from Shizuku. Check its authorization or use Android Settings.");
                },30000);
            }
        } catch (RuntimeException ex) {
            askingShizuku = false;
            setWorking(false);
            note.setText("Shizuku disconnected. Restart it or use another option.");
        }
    }

    private boolean routeStillAllowed(){
        return incomingEntry==null||((RoutePrefs.WEB.equals(incomingEntry)||RoutePrefs.MAIL.equals(incomingEntry))
                &&RoutePrefs.enabled(this,incomingEntry));
    }

    private boolean fileStillAvailable() {
        if(!routeStillAllowed())return false;
        if(chosenMail!=null){
            if(MailLinkRouting.find(this,chosenMail,target)!=null)return true;
            note.setText("This app no longer handles this email link.");
            return false;
        }
        if(chosenLink!=null){
            if(WebLinkRouting.find(this,chosenLink,target)!=null)return true;
            note.setText("This app no longer handles the selected link.");
            return false;
        }
        if(chosenShare!=null) {
            if(ShareRouting.find(this,chosenShare,target)!=null)return true;
            note.setText("The original share or compatible app is no longer available.");
            return false;
        }
        if(chosenFile==null||FilesOpener.canEnableReceived(this,chosenFile,chosenOpener))return true;
        note.setText("The original file or compatible viewer is no longer available.");
        return false;
    }

    private void runShizuku() {
        if (working || finished || openIfReady() || !fileStillAvailable()) return;
        setWorking(true);
        note.setText("Enabling with Shizuku…");
        shizukuJob = new ShizukuEnable(this,targetPackage(),enabled -> {
            shizukuJob = null;
            if (isFinishing() || isDestroyed()) return;
            setWorking(false);
            if (openIfReady()) return;
            if (!enabled && Ui.prefs(this).getBoolean(AppLaunch.ROOT_OPT_IN,false)) runRoot(false);
            else note.setText("Android did not enable this app with Shizuku. Check Shizuku or use another option.");
        });
        shizukuJob.start();
    }

    private void runRoot(boolean saveOnSuccess) {
        if (working || finished || openIfReady() || !fileStillAvailable()) return;
        final String[] command;
        try { command = EnableCommand.forPackage(targetPackage(),android.os.Process.myUid()); }
        catch (IllegalArgumentException ex) { note.setText("Cannot enable this package."); return; }
        setWorking(true);
        note.setText("Waiting for your root manager. Approve only if you want EdgeSwitch to enable apps you tap.");
        worker = new Thread(() -> {
            boolean success = false;
            java.lang.Process process = null;
            try {
                process = new ProcessBuilder(command).redirectErrorStream(true).start();
                success = process.waitFor(30,TimeUnit.SECONDS) && process.exitValue() == 0;
            } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
            catch (java.io.IOException ex) { Log.i("EdgeSwitch","Root command unavailable"); }
            finally { if (process != null) process.destroyForcibly(); }
            final boolean authorized = success;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                setWorking(false);
                if (authorized && saveOnSuccess) Ui.prefs(this).edit().putBoolean(AppLaunch.ROOT_OPT_IN,true).apply();
                if (!openIfReady()) note.setText("Could not enable with root. Use Android Settings or check your root manager.");
            });
        },"EdgeSwitch enable");
        worker.start();
    }

    @Override protected void onDestroy() {
        Shizuku.removeRequestPermissionResultListener(shizukuPermission);
        if (shizukuJob != null) shizukuJob.close();
        if (worker != null) worker.interrupt();
        super.onDestroy();
    }
}
