package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.concurrent.TimeUnit;
import rikka.shizuku.Shizuku;

public final class EnableActivity extends Activity {
    static final String TARGET = "target";
    private static final int ASK=0, SHIZUKU=1, ROOT=2;
    static final String[] METHODS={"Ask when opening a frozen app","Shizuku","Root"};

    static int method(android.content.Context context) {
        android.content.SharedPreferences prefs=Ui.prefs(context);
        if(prefs.getBoolean(ShizukuEnable.OPT_IN,false))return SHIZUKU;
        return prefs.getBoolean(AppLaunch.ROOT_OPT_IN,false)?ROOT:ASK;
    }

    static void saveMethod(android.content.Context context,int method) {
        Ui.prefs(context).edit().putBoolean(ShizukuEnable.OPT_IN,method==SHIZUKU)
                .putBoolean(AppLaunch.ROOT_OPT_IN,method==ROOT).apply();
    }

    private ComponentName target;
    private SearchAction shortcut;
    private FilesOpener.File chosenFile;
    private FilesOpener.Choice chosenOpener;
    private ShareRouting.Payload chosenShare;
    private java.net.URI chosenLink, chosenMail;
    private WebSearchPolicy.Engine searchEngine;
    private String browserQuery;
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
    private static final int REQUEST_SHIZUKU = 710, REQUEST_FILE_VIEWER = 711;
    private final Shizuku.OnRequestPermissionResultListener shizukuPermission = (code, grant) -> {
        if (code != REQUEST_SHIZUKU || !askingShizuku || isFinishing() || isDestroyed()) return;
        askingShizuku = false;
        setWorking(false);
        if (grant == PackageManager.PERMISSION_GRANTED && ShizukuEnable.allowed()) {
            saveMethod(this,SHIZUKU);
            runShizuku();
        } else failure("Shizuku permission was not granted. You can use root or Android Settings.");
    };
    private boolean waitingForSettings, waitingForFileViewer, working, finished;
    private Thread worker;
    private EnableRuleRun handoffRule;
    private boolean handoffChecked;
    private String handoffRuleSnapshot;

    /** Private chooser continuation: only thaw and revalidate; its original
     * URI/Intent owner dispatches the requested window after receiving RESULT_OK. */
    static final String WINDOW_THAW="chooser_window_thaw_only";
    private boolean externalHandoff(){
        return chosenLink!=null||chosenMail!=null||chosenShare!=null
                ||(chosenFile!=null&&chosenFile.external);
    }

    private boolean handoffMayProceed(){
        android.app.KeyguardManager guard=getSystemService(android.app.KeyguardManager.class);
        return ManualData.interactive(this)&&(guard==null||!guard.isKeyguardLocked());
    }

    // Reuse the existing authorized helper runner; never infer helpers from the incoming payload.
    private boolean awaitHandoffHelpers(){
        if(!externalHandoff())return false;
        if(!handoffMayProceed()){
            finish();
            return true;
        }
        if(handoffRule!=null)return true;
        String pkg=targetPackage();
        String rule=EnableRules.prefs(this).getString(pkg,"");
        if(handoffChecked){
            if(rule.equals(handoffRuleSnapshot))return false;
            android.widget.Toast.makeText(this,"The enable rule changed. Choose the app again.",
                    android.widget.Toast.LENGTH_SHORT).show();
            finish();
            return true;
        }
        if(!EnableRules.configured(this,pkg))return false;
        if(!fileStillAvailable()){finish();return true;}
        handoffRuleSnapshot=rule;
        handoffRule=EnableRuleRun.forRule(this,pkg,AccessibilityDemand.route(target,shortcut),EnableRuleReport.HANDOFF,failures->{
            handoffRule=null;
            if(isFinishing()||isDestroyed())return;
            if(failures>0){
                EnableRuleRun.showBlocked(this);
                setResult(RESULT_CANCELED,HandoffReport.resultData(HandoffReport.Outcome.HELPER_BLOCKED));
                finish();
                return;
            }
            handoffChecked=true;
            if(!openIfReady()){failure("The selected app is no longer enabled.");finish();}
        });
        if(handoffRule==null){handoffChecked=true;return false;}
        setWorking(true);
        LinearLayout progress=new LinearLayout(this);
        progress.setOrientation(LinearLayout.VERTICAL);
        int inset=Ui.dp(this,24);
        progress.setPadding(inset,inset,inset,inset);
        Ui.Palette palette=new Ui.Palette(this);
        progress.setBackgroundColor(palette.bg);
        Ui.place(this,progress,Ui.label(this,"Running configured launch rules…",18,palette.text),12);
        TextView cancel=Ui.action(this,"Cancel",false,palette);
        cancel.setOnClickListener(v->finish());
        Ui.place(this,progress,cancel,8);
        setContentView(progress);
        handoffRule.start();
        return true;
    }

    private final Handler main=new Handler(Looper.getMainLooper());
    private boolean watchingPackage, watchingLauncher;
    private android.content.pm.LauncherApps launcherApps;
    private long packageReadySignal;
    private Runnable pendingLaunch;
    // Only the foreground web handoff waits. A PACKAGE_CHANGED notification
    // can precede a usable domain resolver and the frozen process cleanup.
    // Do not wake a frozen app's launcher or start background monitoring.
    private long linkSettleUntil,linkNativeUntil,packageReadyUntil,fileSettleUntil;
    private final Runnable deliverLaunch=this::deliverPending;
    private void deliverPending(){
        if(pendingLaunch==null||isFinishing()||isDestroyed())return;
        long now=android.os.SystemClock.uptimeMillis();
        // A successful pm enable can precede Android's queued process
        // teardown and launcher/shortcut registry update. Opening before
        // that transition completes can kill the newly launched activity.
        // Wait for the exact publisher's *enabled* launcher callback, not
        // a blind fixed sleep. OEMs that omit the callback have a bounded
        // fallback, and the package state is checked again before opening.
        long quiet=chosenFile==null?160:800;
        if(packageReadyUntil>now&&(SearchAction.frozen(this,targetPackage())
                ||packageReadySignal==0||now-packageReadySignal<quiet)){
            main.removeCallbacks(deliverLaunch);
            main.postDelayed(deliverLaunch,80);
            return;
        }
        // URI grants can be removed during the newly enabled package's queued
        // process/grant cleanup. Give only an actual file thaw a short quiet
        // interval; the already-enabled route remains immediate.
        if(fileSettleUntil>now){
            main.removeCallbacks(deliverLaunch);
            main.postAtTime(deliverLaunch,fileSettleUntil);
            return;
        }
        if(linkSettleUntil>0){
            if(!routeStillAllowed()||!handoffMayProceed()){
                stopWatchingPackage();finish();return;
            }
            if(now<linkSettleUntil){
                main.removeCallbacks(deliverLaunch);
                main.postAtTime(deliverLaunch,linkSettleUntil);
                return;
            }
            boolean approved=WebLinkRouting.approval(this,chosenLink,targetPackage())>0
                    ||SignedSiteAssociations.matches(getPackageManager(),chosenLink,targetPackage());
            if(approved&&now<linkNativeUntil&&!WebLinkRouting.nativeReady(this,chosenLink,target,
                    getIntent().getBooleanExtra(WebLinkRouting.BROWSABLE_REQUEST,true))){
                main.removeCallbacks(deliverLaunch);
                main.postDelayed(deliverLaunch,250);
                return;
            }
        }
        Runnable launch=pendingLaunch;
        stopWatchingPackage();
        launch.run();
    }
    private void enabledPublisherReady(String pkg,android.os.UserHandle user){
        if(pkg==null||!targetPackage().equals(pkg)||!android.os.Process.myUserHandle().equals(user)
                ||SearchAction.frozen(this,pkg))return;
        packageReadySignal=android.os.SystemClock.uptimeMillis();
        if(pendingLaunch!=null)deliverLaunch.run();
    }
    private final android.content.pm.LauncherApps.Callback launcherChange=
            new android.content.pm.LauncherApps.Callback(){
        @Override public void onPackageAdded(String pkg,android.os.UserHandle user){enabledPublisherReady(pkg,user);}
        @Override public void onPackageChanged(String pkg,android.os.UserHandle user){enabledPublisherReady(pkg,user);}
        @Override public void onPackageRemoved(String pkg,android.os.UserHandle user){}
        @Override public void onPackagesAvailable(String[] pkgs,android.os.UserHandle user,boolean replacing){
            if(pkgs!=null)for(String pkg:pkgs)enabledPublisherReady(pkg,user);
        }
        @Override public void onPackagesUnavailable(String[] pkgs,android.os.UserHandle user,boolean replacing){}
    };
    private final BroadcastReceiver packageChange=new BroadcastReceiver() {
        @Override public void onReceive(Context context,Intent intent) {
            if(intent.getData()==null||!targetPackage().equals(intent.getData().getSchemeSpecificPart()))return;
            // LauncherApps receives package-index changes after the process
            // teardown. Only use ordinary broadcast readiness when the
            // launcher callback could not be registered on this ROM.
            if(!watchingLauncher)enabledPublisherReady(intent.getData().getSchemeSpecificPart(),android.os.Process.myUserHandle());
        }
    };

    private void watchPackage() {
        packageReadySignal=0;
        try{
            launcherApps=getSystemService(android.content.pm.LauncherApps.class);
            if(launcherApps!=null){launcherApps.registerCallback(launcherChange,main);watchingLauncher=true;}
        }catch(RuntimeException unavailable){watchingLauncher=false;}
        IntentFilter filter=new IntentFilter(Intent.ACTION_PACKAGE_CHANGED);
        filter.addDataScheme("package");
        if(Build.VERSION.SDK_INT>=33)registerReceiver(packageChange,filter,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(packageChange,filter);
        watchingPackage=true;
    }

    private void stopWatchingPackage() {
        main.removeCallbacks(deliverLaunch);
        if(watchingPackage)unregisterReceiver(packageChange);
        watchingPackage=false;
        if(watchingLauncher&&launcherApps!=null){try{launcherApps.unregisterCallback(launcherChange);}catch(RuntimeException ignored){}}
        watchingLauncher=false;launcherApps=null;packageReadySignal=0;
        pendingLaunch=null;
        linkSettleUntil=0;linkNativeUntil=0;packageReadyUntil=0;fileSettleUntil=0;
    }

    private void finishEnable(boolean enabled,String message) {
        pendingLaunch=()->{
            setWorking(false);
            if(enabled&&!SearchAction.frozen(this,targetPackage()))AutoFreeze.rememberChanged(this,targetPackage());
            if(!openIfReady()){
                if(externalHandoff())setResult(RESULT_CANCELED,HandoffReport.resultData(HandoffReport.Outcome.ENABLE_FAILED));
                failure(message);
            }
        };
        if(enabled){
            long now=android.os.SystemClock.uptimeMillis();
            packageReadyUntil=now+(chosenFile==null?3200L:4000L);
            if(chosenFile!=null)fileSettleUntil=now+2000L;
        }
        // A first-tap site link should behave like the same tap when the app
        // is already enabled. Wait a bounded interval after enable completion,
        // even if PACKAGE_CHANGED arrived early, then re-resolve the deep link.
        if(enabled&&chosenLink!=null&&getIntent().getBooleanExtra(WebLinkRouting.REQUIRE_SITE_MATCH,false)){
            long now=android.os.SystemClock.uptimeMillis();
            linkSettleUntil=now+1800L;
            linkNativeUntil=now+4500L;
            status("Preparing the original link…");
            main.postAtTime(deliverLaunch,linkSettleUntil);
        }else deliverLaunch.run();
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        AccessibilityKeepAlive.verify(this);
        String value = getIntent().getStringExtra(TARGET);
        if (value != null) target = ComponentName.unflattenFromString(value);
        String saved=getIntent().getStringExtra("saved_shortcut");
        if(saved!=null) shortcut=SavedShortcuts.find(this,saved);
        if ((target==null&&shortcut==null)||getPackageName().equals(targetPackage())) { finish(); return; }
        incomingEntry=getIntent().getStringExtra("incoming_route_entry");
        if(!routeStillAllowed()){finish();return;}
        if(getIntent().hasExtra(WebBrowserPickerActivity.QUERY)){
            if(target==null||saved!=null||getIntent().getData()!=null){finish();return;}
            browserQuery=WebSearchPolicy.query(getIntent().getStringExtra(WebBrowserPickerActivity.QUERY));
            searchEngine=WebSearchPolicy.Engine.from(getIntent().getStringExtra(WebBrowserPickerActivity.ENGINE));
            if(WebSearchPolicy.resultUrl(searchEngine,browserQuery)==null||!browserStillAvailable()){
                finish();return;
            }
        } else if(getIntent().getBooleanExtra(MailLinkRouting.PRIVATE_REQUEST,false)){
            if(target==null||saved!=null||!Intent.ACTION_SENDTO.equals(getIntent().getAction())){finish();return;}
            chosenMail=RouteInput.mail(getIntent().getDataString());
            if(chosenMail==null||MailLinkRouting.find(this,chosenMail,target)==null){finish();return;}
        } else if(getIntent().getBooleanExtra(WebLinkRouting.PRIVATE_REQUEST,false)){
            if(target==null||saved!=null||!Intent.ACTION_VIEW.equals(getIntent().getAction())
                    ||getIntent().getData()==null){finish();return;}
            chosenLink=SharedWebLinks.parse(getIntent().getData().toString(),false);
            if(chosenLink==null||!approvedAutomaticLink()
                    ||!compatibleWebLink()){finish();return;}
        } else if(getIntent().getBooleanExtra(ShareRouting.PRIVATE_REQUEST,false)) {
            if(target==null||saved!=null) {finish();return;}
            chosenShare=ShareRouting.inspect(this,getIntent(),false,getIntent().getBooleanExtra(ShareRouting.INTERNAL_BATCH,false));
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
        if(externalHandoff())getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        waitingForFileViewer=b!=null&&b.getBoolean("waitingFileViewer");
        if(waitingForFileViewer){finished=true;return;}
        waitingForSettings=b!=null&&b.getBoolean("waitingSettings");
        if(waitingForSettings) {
            showChooser();
            return;
        }
        if(openIfReady())return;
        if(DhizukuFreezer.owns(this,targetPackage()))defrostWithDhizuku();
        else switch(method(this)) {
            case SHIZUKU:
                if(ShizukuEnable.allowed())runShizuku();
                else waitForSavedShizuku();
                break;
            case ROOT: runRoot(false); break;
            default: showChooser();
        }
    }

    // The binder and permission reply can arrive just after a cold app start.
    // Wait briefly for the saved choice, then keep the exact request open
    // with the normal permission/manual controls instead of dismissing it.
    private void retryThawedShortcut(long until) {
        // PackageManager can already report enabled while Android's
        // ShortcutService is still processing the publisher's state change.
        main.postDelayed(()->{
            if(isFinishing()||isDestroyed())return;
            try {
                if(!SearchAction.frozen(this,shortcut.packageName)&&shortcut.open(this)){
                    SavedShortcuts.opened(this,shortcut);
                    AppLaunch.remember(this,shortcut.key,shortcut.packageName);
                    finish();
                    return;
                }
            }catch(RuntimeException unavailable){/* Revalidate the same shortcut on the next bounded retry. */}
            if(android.os.SystemClock.uptimeMillis()<until)retryThawedShortcut(until);
            else ShortcutMenuRequest.openOrRepair(this,shortcut);
        },650);
    }

    private void waitForSavedShizuku() {
        long until=android.os.SystemClock.uptimeMillis()+(EmbeddedEngineEntry.enabled(this)?5000:2500);
        main.post(new Runnable(){
            @Override public void run(){
                if(isFinishing()||isDestroyed()||finished||working)return;
                if(ShizukuEnable.allowed()){runShizuku();return;}
                if(android.os.SystemClock.uptimeMillis()<until){main.postDelayed(this,175);return;}
                showChooser();
                if(externalHandoff()){
                    setResult(RESULT_CANCELED,HandoffReport.resultData(HandoffReport.Outcome.SHIZUKU_UNAVAILABLE));
                    status("Shizuku is not ready. Start or authorize it, then retry. The original request will be kept.");
                }else status("Shizuku is not ready. Start or authorize it, then retry. The selected shortcut will be kept.");
            }
        });
    }

    private void showChooser() {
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
        root = Ui.action(this,"Allow one-tap enable with root",false,p);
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
    }

    @Override protected void onResume() {
        super.onResume();
        if (waitingForSettings) {
            waitingForSettings = false;
            if(chosenFile!=null){
                // PackageManager can report enabled before Android has
                // completed the package change and made URI delivery stable.
                // Reuse the exact same bounded gate as privileged enables.
                // A recreated Settings handoff may have missed the callback.
                watchManualFilePackage();
                setWorking(true);
                status("Preparing the original file…");
                finishEnable(true,"Still disabled. Tap Enable in Android Settings, then return here.");
            }else if (!openIfReady()) failure("Still disabled. Tap Enable in Android Settings, then return here.");
        }
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("waitingSettings",waitingForSettings);
        out.putBoolean("waitingFileViewer",waitingForFileViewer);
    }

    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==REQUEST_FILE_VIEWER&&waitingForFileViewer){
            waitingForFileViewer=false;
            finished=true;
            setResult(RESULT_OK);
            finish();
        }
    }

    private boolean openIfReady() {
        if (finished || (target==null&&shortcut==null)) return finished;
        if(DhizukuFreezer.owns(this,targetPackage()))return false;
        if(!routeStillAllowed()){finished=true;finish();return true;}
        PackageManager pm = getPackageManager();
        try {
            ApplicationInfo app = pm.getApplicationInfo(targetPackage(),AppLaunch.MATCH_INACTIVE);
            if (AppLaunch.isDisabled(pm,app)) return false;
            if(awaitHandoffHelpers())return true;
            ComponentName lockTarget=target;
            String pkg=targetPackage();
            String lockClass=shortcut!=null?AppLockController.componentClass(this,shortcut):
                    lockTarget!=null?lockTarget.getClassName():null;
            int requestedMode=getIntent().getIntExtra(FloatActivity.MODE,FloatActivity.NORMAL);
            boolean internalWindow=(shortcut!=null||!externalHandoff()&&browserQuery==null)
                    &&(requestedMode!=FloatActivity.NORMAL||target!=null&&FloatActivity.manages(target));
            if(getIntent().getBooleanExtra(WINDOW_THAW,false)){
                if(shortcut!=null||!externalHandoff()&&browserQuery==null||!fileStillAvailable())return false;
                finished=true;setResult(RESULT_OK);finish();return true;
            }
            if(!internalWindow&&!(chosenFile!=null&&chosenFile.external)
                    &&AppLockController.intercept(this,pkg,lockClass,()->{
                        if(!isFinishing()&&!isDestroyed())openIfReady();
                    },this::finish))return true;
            if(browserQuery!=null){
                boolean accounts=Ui.prefs(this).getBoolean(WebSearch.ACCOUNT_SESSION,false);
                if(!WebSearch.openBrowser(this,WebSearchPolicy.resultUrl(searchEngine,browserQuery),targetPackage(),accounts)){
                    failure("Enabled, but this browser cannot open the search in the selected mode.");
                    return true;
                }
                if(getIntent().getBooleanExtra(WebBrowserPickerActivity.REMEMBER,false))
                    WebSearch.setBrowserDefault(this,targetPackage());
                WebRecents.remember(this,searchEngine,browserQuery,System.currentTimeMillis());
                finished=true;setResult(RESULT_OK);finish();return true;
            }
            if(chosenMail!=null){
                if(!MailLinkRouting.open(this,chosenMail,getIntent(),target)){
                    failure("Enabled, but this app can no longer compose the email.");
                    return true;
                }
                finished=true;setResult(RESULT_OK);finish();return true;
            }
            if(chosenLink!=null){
                if(!approvedAutomaticLink()||!WebLinkRouting.open(this,chosenLink,target,getIntent().getBooleanExtra(WebLinkRouting.REQUIRE_SITE_MATCH,false),
                        getIntent().getBooleanExtra(WebLinkRouting.BROWSABLE_REQUEST,true))){
                    failure("Enabled, but this app can no longer open the selected link.");
                    return true;
                }
                finished=true;setResult(RESULT_OK);finish();return true;
            }
            if(chosenShare!=null) {
                if(!ShareRouting.launch(this,chosenShare,target)){
                    failure("Enabled, but this app can no longer receive the share.");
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
                if(chosenFile.external){
                    // Only thaw here. The picker owns the original URI grant and
                    // must perform the final delivery after receiving RESULT_OK.
                    finished=true;
                    setResult(RESULT_OK);
                    finish();
                    return true;
                }
                // Do not start a separate existing viewer task or finish the
                // grant-delivering Activity immediately. This fresh receiver
                // Activity owns the exact read-only URI until it returns.
                waitingForFileViewer=true;
                if(!FilesOpener.launchThawed(this,chosenFile,chosenOpener,REQUEST_FILE_VIEWER)) {
                    waitingForFileViewer=false;
                    failure("Enabled, but this app can no longer open the selected file.");
                    return true;
                }
                if(getIntent().getBooleanExtra("keep_opener",false))
                    FilesOpener.remember(this,chosenFile,chosenOpener);
                finished=true;
                return true;
            }
            int mode=getIntent().getIntExtra(FloatActivity.MODE,FloatActivity.NORMAL);
            if(shortcut!=null) {
                if(mode==FloatActivity.NORMAL) {
                    boolean opened=false;
                    try{opened=shortcut.open(this);}
                    catch(RuntimeException unavailable){/* wait for the same exact publisher route */}
                    if(!opened) {
                        finished=true;
                        retryThawedShortcut(android.os.SystemClock.uptimeMillis()+2400);
                        return true;
                    }
                    SavedShortcuts.opened(this,shortcut);
                    AppLaunch.remember(this,shortcut.key,shortcut.packageName);
                } else {
                    Intent handoff=FloatActivity.actionIntent(this,shortcut,null,shortcut.key,mode);
                    if(handoff==null||!FloatActivity.supported(this)) {
                        failure("Enabled. Floating is unavailable. Open the saved shortcut normally.");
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
                failure("Enabled, but Android found no launchable screen for this app.");
                return true;
            }
            if (mode!=FloatActivity.NORMAL || FloatActivity.manages(intent.getComponent())) {
                if (!FloatActivity.supported(this)) {
                    failure("Enabled. Floating is unavailable. Tap the app normally to open it.");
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
            failure("This app is no longer installed for the current profile.");
            return true;
        } catch (RuntimeException ex) {
            Log.w("EdgeSwitch","Could not open re-enabled app",ex);
            failure("Android did not let EdgeSwitch open this app.");
            return true;
        }
    }

    private void watchManualFilePackage(){
        if(chosenFile==null||watchingPackage)return;
        try{watchPackage();}
        catch(RuntimeException unavailable){
            // Android Settings must remain available even if this ROM omits
            // watcher registration. The normal bounded gate still applies.
            stopWatchingPackage();
        }
    }

    private void openAppInfo() {
        if (working) return;
        try {
            // Register before the user can enable the exact viewer. On
            // foreground return, an already-settled callback avoids a delay.
            watchManualFilePackage();
            waitingForSettings = true;
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package",targetPackage(),null)));
        } catch (RuntimeException ex) {
            waitingForSettings = false;
            if(chosenFile!=null)stopWatchingPackage();
            failure("Could not open App info. Enable the app from Android Settings.");
        }
    }

    private void setWorking(boolean busy) {
        working = busy;
        if(note==null)return;
        root.setEnabled(!busy);
        manual.setEnabled(!busy);
        shizuku.setEnabled(!busy);
    }

    private void status(String message) {
        if(note!=null)note.setText(message);
    }

    private void failure(String message) {
        if(note!=null)note.setText(message);
        else {
            android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    private void defrostWithDhizuku(){
        setWorking(true);
        status("Defrosting with Dhizuku…");
        watchPackage();
        final String pkg=targetPackage();
        worker=new Thread(()->{
            boolean changed=DhizukuFreezer.change(this,pkg,null,false,
                    ()->ManualData.interactive(this)&&!Thread.currentThread().isInterrupted());
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                worker=null;
                finishEnable(changed,"Couldn’t defrost this app. Check your connection in Dhizuku freezer.");
            });
        },"EdgeSwitch Dhizuku defrost");
        worker.start();
    }

    private void askShizuku() {
        if (working || finished || openIfReady() || !fileStillAvailable()) return;
        if (!ShizukuEnable.available()) {
            failure("Start Shizuku v13 or newer first, then tap this button again.");
            return;
        }
        try {
            if (ShizukuEnable.allowed()) {
                saveMethod(this,SHIZUKU);
                runShizuku();
            } else if (Shizuku.shouldShowRequestPermissionRationale()) {
                failure("Allow EdgeSwitch in Shizuku’s authorized apps, then try again.");
            } else {
                askingShizuku = true;
                setWorking(true);
                status("Approve EdgeSwitch in Shizuku to enable only apps you tap.");
                Shizuku.requestPermission(REQUEST_SHIZUKU);
                shizuku.postDelayed(() -> {
                    if (!askingShizuku || isFinishing() || isDestroyed()) return;
                    askingShizuku = false;
                    setWorking(false);
                    failure("No response from Shizuku. Check its authorization or use Android Settings.");
                },30000);
            }
        } catch (RuntimeException ex) {
            askingShizuku = false;
            setWorking(false);
            failure("Shizuku disconnected. Restart it or use another option.");
        }
    }

    private boolean compatibleWebLink(){
        WebLinkRouting.Choice live=WebLinkRouting.find(this,chosenLink,target);
        return live!=null&&(!getIntent().getBooleanExtra(WebLinkRouting.REQUIRE_SITE_MATCH,false)||live.website);
    }

    private boolean approvedAutomaticLink(){
        return !getIntent().getBooleanExtra(WebLinkRouting.REQUIRE_SITE_APPROVAL,false)
                ||RoutePrefs.autoSite(this)&&WebLinkRouting.approval(this,chosenLink,targetPackage())>0;
    }

    private boolean routeStillAllowed(){
        return incomingEntry==null||((RoutePrefs.WEB.equals(incomingEntry)||RoutePrefs.MAIL.equals(incomingEntry))
                &&RoutePrefs.enabled(this,incomingEntry));
    }

    private boolean browserStillAvailable(){
        WebSearch.Browser browser=WebSearch.browser(this,targetPackage());
        return browser!=null&&(browser.privateTabs||Ui.prefs(this).getBoolean(WebSearch.ACCOUNT_SESSION,false));
    }

    private boolean fileStillAvailable() {
        if(!routeStillAllowed()){
            finish();
            return false;
        }
        if(browserQuery!=null){
            if(browserStillAvailable())return true;
            failure("This browser can no longer open the search in the selected mode.");
            return false;
        }
        if(chosenMail!=null){
            if(MailLinkRouting.find(this,chosenMail,target)!=null)return true;
            failure("This app no longer handles this email link.");
            return false;
        }
        if(chosenLink!=null){
            if(approvedAutomaticLink()&&compatibleWebLink())return true;
            failure("This app no longer handles the selected link.");
            return false;
        }
        if(chosenShare!=null) {
            if(ShareRouting.find(this,chosenShare,target)!=null)return true;
            failure("The original share or compatible app is no longer available.");
            return false;
        }
        if(chosenFile==null||FilesOpener.canEnableReceived(this,chosenFile,chosenOpener))return true;
        failure("The original file or compatible viewer is no longer available.");
        return false;
    }

    private void runShizuku() {
        if (working || finished || openIfReady() || !fileStillAvailable()) return;
        setWorking(true);
        status("Enabling with Shizuku…");
        watchPackage();
        shizukuJob = new ShizukuEnable(this,targetPackage(),enabled -> {
            shizukuJob = null;
            if (isFinishing() || isDestroyed()) return;
            finishEnable(enabled,"Could not enable with Shizuku. Check Shizuku or change the method in EdgeSwitch Settings.");
        });
        shizukuJob.start();
    }

    private void runRoot(boolean saveOnSuccess) {
        if (working || finished || openIfReady() || !fileStillAvailable()) return;
        final String[] command;
        try { command = EnableCommand.forPackage(targetPackage(),android.os.Process.myUid()); }
        catch (IllegalArgumentException ex) { failure("Cannot enable this package."); return; }
        setWorking(true);
        status("Waiting for your root manager. Approve only if you want EdgeSwitch to enable apps you tap.");
        watchPackage();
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
                if (authorized && saveOnSuccess) saveMethod(this,ROOT);
                finishEnable(authorized,"Could not enable with root. Check your root manager or change the method in EdgeSwitch Settings.");
            });
        },"EdgeSwitch enable");
        worker.start();
    }

    @Override protected void onStop(){
        if(handoffRule!=null){
            handoffRule.close();
            handoffRule=null;
            finish();
        }
        super.onStop();
    }

    @Override protected void onDestroy() {
        if(handoffRule!=null)handoffRule.close();
        stopWatchingPackage();
        if(note!=null)Shizuku.removeRequestPermissionResultListener(shizukuPermission);
        if (shizukuJob != null) shizukuJob.close();
        if (worker != null) worker.interrupt();
        super.onDestroy();
    }
}
