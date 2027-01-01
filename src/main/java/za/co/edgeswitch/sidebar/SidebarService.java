package za.co.edgeswitch.sidebar;

import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.os.Bundle;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ActivityInfo;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.OperationCanceledException;
import android.os.IBinder;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.ViewConfiguration;
import android.view.HapticFeedbackConstants;
import android.view.WindowManager;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import fr.neamar.kiss.freeform.FreeformOverlayService;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;

public final class SidebarService extends Service {
    static final String STATE = "za.co.edgeswitch.sidebar.STATE";
    static final String OPEN_USAGE = "za.co.edgeswitch.sidebar.OPEN_USAGE";
    static final String OPEN_FILES = "za.co.edgeswitch.sidebar.OPEN_FILES";
    static final String OPEN_FROM_ARCHIVE = "za.co.edgeswitch.sidebar.OPEN_FROM_ARCHIVE";
    private static final String STOP = "za.co.edgeswitch.sidebar.STOP";
    private static final String CHANNEL = "sidebar";
    static volatile boolean running;
    private static volatile java.lang.ref.WeakReference<SidebarService> presentationService=new java.lang.ref.WeakReference<>(null);
    private Context windowContext;
    private SharedPreferences prefs;
    private WindowManager wm;
    private AppOpsManager ops;
    private View handle;
    private Panel panel;
    private Ui.Palette colors;
    private RecentSwipeList list;
    private FilePanel filesPanel;
    private FloatingFilesWindow floatingFiles;
    private String pinnedFolderId;
    private AppUsageView usageViewer;
    private NotificationArchiveView archiveViewer;
    private int viewerHiddenMiniatures=View.GONE;
    private boolean viewerSecureWasSet;
    private TextView filesTab,pairsTab;
    private int previousHiddenVisibility=View.GONE;
    private EditText search;
    private android.widget.ScrollView webPane;
    private LinearLayout webRows;
    private String webQuery="";
    private WebSearchPolicy.Engine webEngine;
    private boolean webSuggest;
    private Runnable webDebounce;
    private Future<?> webFetch;
    private ExecutorService webWorker;
    private String archiveKey="";
    private android.os.CancellationSignal archiveQuery;
    private List<SearchArchive.Item> archiveMatches=java.util.Collections.emptyList();
    private int webEpoch;

    private String searchKey = "";
    private SmartSearchScope smartSearch=SmartSearchScope.parse("","");
    private boolean runningSearchRequested;
    private LinearLayout itemMenu;
    private int menuGeneration;
    private Future<?> menuLoad;
    private boolean menuLaunching,showingFreezeExplanation;
    private java.util.Map<String,Integer> recentTasks=java.util.Collections.emptyMap();
    private Future<?> recentTaskWork;
    private ShizukuRecents recentShizuku;
    private int recentTaskEpoch, unchangedRecentReads;
    private static long lastFullSearchRefresh=-1;
    private boolean watchingRecentTasks,recentSnapshotKnown;
    private final Runnable recentTaskRefresh=this::refreshRecentTasks;
    private ResultAvatars resultAvatars;
    private final Map<String,SearchAction> publisherRecents=new java.util.LinkedHashMap<>();
    private TextView recentSummary, recentUsageAccess, closeAllApps;
    private boolean probingWindows, triedWindowProbe, triedPixelProbe, windowFloatingReady, windowPopupReady, windowMiniatureReady, windowSplitReady;
    private TextView empty, allTab, recentTab, pinnedTab, disabledTab, settingsTab;
    private List<Entry> catalog;
    private static final int RUNNING_TAB=7;
    private static final String PANEL_SUBTAB="panel_subtab";
    private int selected, generation;
    private TextView runningTab;
    private boolean restoreRunning;
    private List<Entry> runningEntries=java.util.Collections.emptyList();
    private Entry splitFirst;
    private List<Entry> splitApps;
    private Future<?> splitLoad;
    private TextView splitCaption,splitDiagnostic;
    private int splitTicket;
    private EnableRuleRun splitEnableRun;
    private boolean splitLaunching, splitSaving, splitFromTray;
    private String previousSearch;
    private boolean savingHandlePosition;
    private HandleDrag handleDrag;
    private android.widget.ScrollView runningIconList;
    private FutureTask<Void> runningIconRead;
    private EnableRuleRun runningIconRule;
    private int runningIconEpoch;
    private boolean runningIconOwnsHome;
    private android.window.OnBackInvokedCallback runningIconBack;
    private long lastSidebarUse=-1;
    private boolean sidebarSleeping, idleCheckQueued, watchingPackages;
    private Thread idleProbe;
    private long idleScreenOffAt;
    private String lastIdleBlock;
    private long lastIdleBlockAt;
    private void rememberIdleBlock(String reason){
        if(reason==null||!FreezeControls.reasonsEnabled(this)){lastIdleBlock=null;lastIdleBlockAt=0;return;}
        if(reason.equals(lastIdleBlock))return;
        lastIdleBlock=reason;
        lastIdleBlockAt=System.currentTimeMillis();
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener idleFreezePrefs=(p,key)->{
        if(!AutoFreeze.LAST.equals(key)&&!FreezeRunReport.KEY.equals(key)&&!GoogleCacheMaintenance.LAST.equals(key)
                &&!NewAppEnrollment.SEEN.equals(key)&&!NewAppEnrollment.SINCE.equals(key)
                &&!NewAppEnrollment.AUTO_SELECTED.equals(key))reevaluateIdle();
    };
    private final Runnable idleCheck=this::checkIdle;
    private final Runnable refreshHandle=this::replaceHandle;
    private boolean screenRegistered, homeRegistered, watching, destroyed;
    private boolean initialRequested, searchOnly;
    private long launcherSearchId;
    private int lastStartId;
    private boolean archivePowerRegistered;
    private long archivePowerAttempt=-1;
    private final SharedPreferences.OnSharedPreferenceChangeListener archivePrefs=(p,key)->{
        if(destroyed)return;
        if(NotificationArchiveStore.POWER.equals(key)||NotificationArchiveStore.PAUSED.equals(key)) {
            if(!NotificationArchiveStore.powerEnabled(this))archivePowerAttempt=-1;
            listenForArchivePower();
        }
        if(NotificationArchiveStore.LAST.equals(key)&&panel!=null) {
            showArchiveTimestamp(panel.archiveTimestamp);
            panel.updateArchiveTimestampVisibility();
        }
    };
    private final BroadcastReceiver archivePowerReceiver=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent event) {
            if(event==null||!Intent.ACTION_POWER_CONNECTED.equals(event.getAction())||destroyed)return;
            final Context app=getApplicationContext();
            final long elapsed=android.os.SystemClock.elapsedRealtime();
            Intent battery=app.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int plugged=battery==null?0:battery.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED,0);
            if(!NotificationArchivePowerPolicy.mayRead(
                    NotificationArchiveStore.powerEnabled(app),
                    plugged,archivePowerAttempt,elapsed))return;
            archivePowerAttempt=elapsed;
            NotificationArchiveStore.WORK.execute(()->{
                Intent power=app.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if(power!=null&&power.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED,0)!=0)
                    NotificationArchiveStore.readOnPower(app);
            });
        }
    };
    private AppearanceSpec panelAppearance=AppearanceSpec.DEFAULT;
    private boolean panelAppearanceDirty;
    private final Runnable applyPanelAppearance=this::rethemePanel;
    private TextView refreshButton;
    private ExecutorService worker;
    private Future<?> query, iconTask, descriptionTask, recentDurationTask;
    private List<String> recentDurationRequest=java.util.Collections.emptyList();
    private Map<String,Long> recentDurations=java.util.Collections.emptyMap();
    private int recentDurationEpoch;
    private java.util.Map<String,String> descriptionIndex;
    private int descriptionEpoch;
    private SemanticSearchSession semanticSession;
    private String semanticQuery="";
    private java.util.List<String> semanticResults=java.util.Collections.emptyList();
    private java.util.Set<String> semanticOnly=java.util.Collections.emptySet();
    private CancellationSignal refreshSignal;
    private final Handler main = new Handler(android.os.Looper.getMainLooper());
    private final PanelMotion.Clock panelClock=new PanelMotion.Clock() {
        @Override public long now(){return SystemClock.uptimeMillis();}
        @Override public void postAt(Runnable task,long uptimeMs){main.postAtTime(task,uptimeMs);}
        @Override public void remove(Runnable task){main.removeCallbacks(task);}
    };
    private Tags tags;
    private EditText tagEditor;
    private boolean editingResultTags;
    private Entry tagChoicesParent, renameParent;
    private Bundle filesBeforeViewer;
    private Map<String,String> appNames=java.util.Collections.emptyMap();
    private IconPacks.Pack iconPack;
    private Map<String,List<String>> tagSnapshot=java.util.Collections.emptyMap();
    private List<ContactSearch.Result> contactMatches=java.util.Collections.emptyList();
    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener=(p,key)->{
        if(SidebarIdle.PREF.equals(key)){
            reevaluateIdle();
        } else if(SleepRadios.CONFIG.equals(key)||SleepRadios.WIFI_WAKE.equals(key)){
            SleepRadios.get(this).screenOrSleepChanged(sidebarSleeping);
        } else if(WindowControls.LAST_SCAN.equals(key)){
            if(panel!=null){
                refreshWindowFlags();
                if(list!=null&&list.getAdapter() instanceof Rows)((Rows)list.getAdapter()).notifyDataSetChanged();
            }
        } else if (AppearanceSpec.KEY.equals(key)||PanelButtonSize.PREF.equals(key)||PanelPreferences.isArrangement(key)) {
            invalidateAppearance();
        } else if (FreezeControls.CLEAR_REASONS.equals(key)) {
            rememberIdleBlock(null);
            if(panel!=null&&showingFreezeExplanation)dismissItemMenu();
        } else if (FreezeControls.REASONS.equals(key)||FreezeControls.DOT.equals(key)
                ||FreezeControls.USE_ONCE.equals(key)||FreezeControls.UNDO.equals(key)) {
            if(!FreezeControls.reasonsEnabled(this))rememberIdleBlock(null);
            if(panel!=null){dismissItemMenu();renderList();}
        } else if (RoutePrefs.AUTO_SITE.equals(key)) {
            if(panel!=null)panel.autoLinks.setChecked(RoutePrefs.autoSite(this));
        } else if (SavedShortcuts.FAILED.equals(key)) {
            clearQuickGroups();
            if(panel!=null){dismissItemMenu();renderList();}
        } else if (PanelPreferences.SHOW_APP_SHORTCUTS.equals(key)) {
            if(panel!=null){
                panel.updateShortcutVisibilityButton();
                dismissItemMenu();
                renderList();
            }
        } else if (PanelPreferences.isAppName(key)) {
            if(panel!=null) { appNames=PanelPreferences.names(p); renderList(); }
        } else if (HandleActionsPolicy.PREF.equals(key)) {
            // A changed action mask is not a geometry/style change. Read the
            // current choices on release and do not destroy an active touch surface.
            if(handle!=null)handle.setContentDescription(handleDescription(new HandleSettings(prefs)));
        } else if (HandleSettings.isHandleKey(key)) {
            if(running&&!savingHandlePosition&&ManualData.interactive(this)) {
                main.removeCallbacks(refreshHandle);
                main.post(refreshHandle);
            }
        } else if ((AppIconSize.PREF.equals(key)||PanelRowLayout.PREF.equals(key))&&panel!=null) {
            if(list!=null && list.getAdapter() instanceof Rows) {
                // Existing visible rows resize immediately in every mode; a
                // deferred/recycled adapter cannot retain the previous scale.
                if(AppIconSize.PREF.equals(key)){
                    int step=AppIconSize.step(windowContext);
                    for(int i=0;i<list.getChildCount();i++){
                        View child=list.getChildAt(i);
                        if(child instanceof Row)((Row)child).applyIconSize(step);
                    }
                    list.requestLayout();
                }
                ((Rows)list.getAdapter()).notifyDataSetChanged();
            }
        } else if ((Ui.COMPACT_PANEL.equals(key)||PanelModes.SIMPLE_PREF.equals(key)||PanelModes.HORIZONTAL_PREF.equals(key))&&panel!=null) {
            if(panel.simple!=PanelModes.simple(prefs)||panel.horizontalSimple!=PanelModes.horizontal(prefs)){
                invalidateAppearance();
                return;
            }
            WindowManager.LayoutParams lp=(WindowManager.LayoutParams)panel.getLayoutParams();
            if(lp!=null) panel.reflow(panel.wide,lp.width);
            if(!inSplitPicker()&&filesPanel==null&&!hasViewer()) {
                restoreMainTab(panel);
                updateContactSearch();
                renderList();
            }
        } else if (panel!=null&&(WebSearch.ENABLED.equals(key)||WebSearch.ENGINE.equals(key)
                ||WebSearch.SUGGEST_ENABLED.equals(key)||WebSearch.ACCOUNT_SESSION.equals(key)||WebRecents.ENABLED.equals(key))) {
            renderList();
        } else if (SearchArchive.PHONE_ENABLED.equals(key)||SearchArchive.WEB_ENABLED.equals(key)
                ||SearchArchive.CLEARED.equals(key)) {
            clearArchiveLookup();
            if(panel!=null)renderList();
        } else if (RecentLimit.PREF.equals(key)&&panel!=null) {
            updateContactSearch();
            renderList();
        } else if (ContactSearch.OPT_IN.equals(key)&&!ContactSearch.allowed(this)) {
            ManualData.clearContacts();
            if(resultAvatars!=null)resultAvatars.clear();
            if(panel!=null) {updateContactSearch();renderList();}
        } else if(AppDescriptions.MAIN_SEARCH.equals(key)||SemanticModels.ENABLE.equals(key)
                ||SemanticModels.FEATURES.equals(key)||SemanticModels.TAGS.equals(key)
                ||SemanticModels.MODE.equals(key)||SemanticModels.CHANGED.equals(key)||SemanticModels.PANEL.equals(key)) {
            clearDescriptionIndex();
            if(SemanticModels.CHANGED.equals(key)&&panel!=null){
                adoptSnapshot();tagSnapshot=tags.snapshot();updateContactSearch();
            }
            if(panel!=null){panel.updateAiButton();renderList();}
        } else if(RecentTaskSnapshot.ENABLED.equals(key)||RecentTaskSnapshot.ROOT_ALLOWED.equals(key)||RecentTaskSnapshot.SHIZUKU_ALLOWED.equals(key)){
            closeRunningIcons();
            reevaluateIdle();
            if(panel!=null)renderList();
        } else if (panel!=null&&("pins".equals(key)||(("recent".equals(key)||RecentLaunchTime.isKey(key))&&selected==1&&searchKey.isEmpty()))) {
            queueHistoryRowsRefresh();
        }
    };
    private final Runnable historyRowsRefresh=()->{
        if(panel!=null&&list!=null&&!destroyed){
            updateContactSearch();
            renderList();
        }
    };
    private void queueHistoryRowsRefresh(){
        main.removeCallbacks(historyRowsRefresh);
        main.post(historyRowsRefresh);
    }
    private final AppOpsManager.OnOpChangedListener opListener = (op,pkg) -> {
        if (getPackageName().equals(pkg)) getMainExecutorCompat(() -> {
            if (!destroyed && !Settings.canDrawOverlays(this)) { HonorSidebarRecovery.stopped(this); stopSelf(); }
        });
    };
    private final BroadcastReceiver homeReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            // Android sends this when the user presses Home. Never send it ourselves.
            if(!destroyed&&i!=null&&HomeDismiss.shouldClose(i.getAction(),i.getStringExtra("reason"))){
                if(panel!=null&&launcherSearchId==0)closePanel();
                else closeRunningIcons();
            }
        }
    };
    private final BroadcastReceiver iconPackageChange=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(i!=null&&!Intent.ACTION_PACKAGE_CHANGED.equals(i.getAction()))lastFullSearchRefresh=-1;
            if(i!=null&&i.getData()!=null){
                String pkg=i.getData().getSchemeSpecificPart();
                Context app=getApplicationContext();
                FreezeBatchUndo.observePackageChange(app,pkg);
                UseOnceSession.observePackageChange(app,pkg);
                invalidatePackagePresentation(pkg);
            }
            // Do not throw away every other app's decoded ConstantState when
            // a helper is enabled/frozen or a publisher package changes.
            cancelPanelIcons(false);
            if(i!=null&&i.getData()!=null)invalidatePackageIcons(i.getData().getSchemeSpecificPart());
            else nativeIconStates.evictAll();
            clearQuickGroups();
            if(!destroyed&&panel!=null&&!inSplitPicker()&&catalog!=null)queuePackageRowsRefresh();
        }
    };
    private final BroadcastReceiver screenReceiver=new BroadcastReceiver() {
        @Override public void onReceive(Context c,Intent i) {
            if(Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                main.removeCallbacks(retryHandle);
                handleRetryCount=0;
                detachFloatingFiles();
                closePanel();
                clearPanelReadCaches();
                detach(handle);
                handle=null;
                idleScreenOffAt=System.currentTimeMillis();
                if(running)AutoFreeze.arm(SidebarService.this);
                // Recheck foreground, media, power and Bluetooth exceptions at screen-off.
                if(running&&sidebarSleeping&&prefs.getInt(SleepRadios.CONFIG,0)!=0)wakeSidebar();
                else if(running)SleepRadios.get(SidebarService.this).screenOrSleepChanged(false);
                reevaluateIdle();
            } else if(Intent.ACTION_SCREEN_ON.equals(i.getAction())&&running) {
                idleScreenOffAt=0;
                SleepRadios.get(SidebarService.this).screenTurnedOn();
                AutoFreeze.cancel(SidebarService.this);
                reevaluateIdle();
                if(ManualData.interactive(SidebarService.this)&&!addHandle())handleRejected();
                if(HonorWatchdog.supported()&&HonorSidebarRecovery.watchdogEnabled(SidebarService.this))HonorWatchdog.sync(SidebarService.this);
            } else if(Intent.ACTION_POWER_CONNECTED.equals(i.getAction())
                    ||Intent.ACTION_POWER_DISCONNECTED.equals(i.getAction())){
                reevaluateIdle();
            }
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        AccessibilityKeepAlive.verify(this);
        BackupActivity.recoverInterruptedRestore(this);
        UpdateAlerts.sync(this);
        prefs = Ui.prefs(this);
        NewAppEnrollment.sync(this);
        tags = new Tags(this);
        if (Build.VERSION.SDK_INT >= 30) {
            android.hardware.display.DisplayManager displayManager = getSystemService(android.hardware.display.DisplayManager.class);
            android.view.Display display = displayManager.getDisplay(android.view.Display.DEFAULT_DISPLAY);
            windowContext = display == null ? this
                    : createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,null);
        } else windowContext = this;
        wm = windowContext.getSystemService(WindowManager.class);
        prefs.registerOnSharedPreferenceChangeListener(prefListener);
        AutoFreeze.prefs(this).registerOnSharedPreferenceChangeListener(idleFreezePrefs);
        NotificationArchiveStore.prefs(this).registerOnSharedPreferenceChangeListener(archivePrefs);
        AppLockController.observe(this,appLockChanged);
        listenForArchivePower();
        watchPackages(true);
        presentationService=new java.lang.ref.WeakReference<>(this);
    }

    private void watchPackages(boolean watch) {
        if(watchingPackages==watch)return;
        if(watch) {
            IntentFilter packages=new IntentFilter(Intent.ACTION_PACKAGE_CHANGED);
            packages.addAction(Intent.ACTION_PACKAGE_ADDED);
            packages.addAction(Intent.ACTION_PACKAGE_REMOVED);
            packages.addAction(Intent.ACTION_PACKAGE_REPLACED);
            packages.addDataScheme("package");
            registerLocal(iconPackageChange,packages);
        } else unregisterReceiver(iconPackageChange);
        watchingPackages=watch;
    }

    private int idleMinutes(){
        return prefs.getInt(SidebarIdle.PREF,SidebarIdle.DEFAULT_MINUTES);
    }

    private void noteSidebarUse(){
        if(!running||destroyed)return;
        lastSidebarUse=SystemClock.elapsedRealtime();
        if(sidebarSleeping)wakeSidebar();
        if(!idleCheckQueued)checkIdle();
    }

    private void wakeSidebar(){
        watchPackages(true);
        sidebarSleeping=false;
        SleepRadios.get(this).screenOrSleepChanged(false);
        Log.i("EdgeSwitch","Sidebar woke from idle sleep");
    }

    private void cancelIdleProbe(){
        if(idleProbe==null)return;
        idleProbe.interrupt();
        idleProbe=null;
    }

    private boolean linkedBluetooth(){
        return bluetoothRules!=null&&bluetoothRules.blocksSleep();
    }

    private void reevaluateIdle(){
        if(!running||destroyed)return;
        cancelIdleProbe();
        if(sidebarSleeping&&(idleMinutes()==0||linkedBluetooth()||!AutoFreeze.safeState(this)))wakeSidebar();
        checkIdle();
    }

    private void checkIdle(){
        main.removeCallbacks(idleCheck);
        idleCheckQueued=false;
        if(!running||destroyed||sidebarSleeping||idleProbe!=null)return;
        long remaining=SidebarIdle.remaining(idleMinutes(),lastSidebarUse,SystemClock.elapsedRealtime());
        if(remaining<0)return;
        if(remaining>0){
            // A handler message does not wake a suspended phone.
            idleCheckQueued=main.postDelayed(idleCheck,remaining);
            return;
        }
        // Wait for the power broadcast instead of polling while plugged in.
        if(linkedBluetooth()){rememberIdleBlock("A Bluetooth device with an active rule was connected.");return;}
        if(AutoFreeze.powerException(this)){rememberIdleBlock("Charging protection was on.");return;}
        // Run data/privilege queries off the UI thread and discard stale results on interaction.
        final long checkedUse=lastSidebarUse;
        final long foregroundAt=idleScreenOffAt>0?idleScreenOffAt:System.currentTimeMillis();
        idleProbe=new Thread(()->{
            final Thread probe=Thread.currentThread();
            String checkedReason=FreezeRunReport.Decision.STATE_UNKNOWN.text;
            try{checkedReason=AutoFreeze.idleBlockReason(this,foregroundAt);}
            catch(RuntimeException unavailable){Log.w("EdgeSwitch","Could not verify idle exceptions",unavailable);}
            final String blocked=checkedReason;
            main.post(()->finishIdleCheck(probe,checkedUse,blocked));
        },"EdgeSwitch idle exceptions");
        idleProbe.start();
    }

    private void finishIdleCheck(Thread probe,long checkedUse,String blocked){
        if(idleProbe!=probe)return;
        idleProbe=null;
        if(!running||destroyed||sidebarSleeping)return;
        if(lastSidebarUse!=checkedUse||SidebarIdle.remaining(idleMinutes(),lastSidebarUse,
                SystemClock.elapsedRealtime())!=0){
            checkIdle();
            return;
        }
        boolean bluetooth=linkedBluetooth();
        FreezeRunReport.Decision unsafe=AutoFreeze.safetyBlock(this);
        if(blocked!=null||bluetooth||unsafe!=null){
            rememberIdleBlock(bluetooth?"A Bluetooth device with an active rule was connected."
                    :unsafe!=null?unsafe.text:blocked);
            if(bluetooth||AutoFreeze.powerException(this))return;
            // One deferred retry, without an alarm or wakelock. The phone can suspend.
            // A power or screen transition reevaluates immediately.
            idleCheckQueued=main.postDelayed(idleCheck,SidebarIdle.BLOCKED_RECHECK_MS);
            return;
        }
        rememberIdleBlock(null);
        sidebarSleeping=true;
        detachFloatingFiles();
        if(panel!=null)closePanel();else closeRunningIcons();
        main.removeCallbacks(applyPanelAppearance);
        main.removeCallbacks(resizeOverlays);
        watchPackages(false);
        catalog=null;clearQuickGroups();clearPanelReadCaches();
        iconPack=null;
        tagSnapshot=java.util.Collections.emptyMap();
        initialRequested=false;
        lastFullSearchRefresh=-1;
        ManualData.releaseSnapshot();
        SleepRadios.get(this).screenOrSleepChanged(true);
        Log.i("EdgeSwitch","Sidebar entered idle sleep");
    }

    private int sidebarRestartMode() {
        return SidebarRecoveryPolicy.sticky(HonorSidebarRecovery.systemRecoveryEnabled(this),running,
                HonorSidebarRecovery.wanted(this)) ? START_STICKY : START_NOT_STICKY;
    }

    private boolean foregroundRecoveryDeferred;

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        lastStartId = startId;
        boolean watchdogRecovery = intent!=null&&HonorWatchdog.ACTION.equals(intent.getAction());
        if(watchdogRecovery&&!running&&!HonorSidebarRecovery.watchdogRecoveryAllowed(this)){
            stopSelf(startId);return START_NOT_STICKY;
        }
        boolean recovering = watchdogRecovery || intent == null;
        // The OS, not an independent watchdog, may recreate a previously started sidebar.
        if((intent==null && !HonorSidebarRecovery.canRecoverSystem(this))
                ||(watchdogRecovery && !HonorSidebarRecovery.canRecover(this))){
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        // Ignore obsolete notification Stop intents left by an older version.
        if (intent != null && STOP.equals(intent.getAction())) {
            if(!running&&!searchOnly)stopSelf(startId);
            return sidebarRestartMode();
        }
        boolean openSearch = intent != null && OpenSearchActivity.ACTION.equals(intent.getAction());
        boolean openGuideRecents=openSearch&&intent.getBooleanExtra(OpenSearchActivity.SHOW_RECENTS,false);
        boolean fromFiles = intent != null && OPEN_FILES.equals(intent.getAction());
        boolean fromArchive = intent != null && OPEN_FROM_ARCHIVE.equals(intent.getAction());
        boolean fromUsage = intent != null && OPEN_USAGE.equals(intent.getAction());
        Bundle usageState=fromUsage?intent.getBundleExtra(AppUsageView.STATE):null;
        Bundle archiveState=fromArchive?intent.getBundleExtra(NotificationArchiveActivity.EXTRA_VIEW_STATE):null;
        Bundle filesState=fromFiles?intent.getBundleExtra(FilePanel.STATE):null;
        boolean standaloneFiles=fromFiles&&intent.getBooleanExtra(FilesActivity.FLOATING,false);
        long searchId = openSearch ? intent.getLongExtra(OpenSearchActivity.SESSION_ID, 0) : 0;
        if ((fromArchive||fromFiles||fromUsage) && (running || searchOnly)) {
            if(standaloneFiles)openFloatingFiles(filesState);
            else showPanel(false);
            if(fromFiles&&!standaloneFiles) restoreFiles(filesState);
            if(fromArchive) {
                showArchive(archiveState);
                if(archiveViewer!=null)archiveViewer.revealSetting(intent.getStringExtra(SettingsFinder.TARGET));
            }
            if(fromUsage) showUsage(usageState);
            return sidebarRestartMode();
        }
        if (running || (searchOnly && openSearch)) {
            if (openSearch && attachLauncherSearch(searchId)) showLauncherPanel(openGuideRecents);
            else if (searchOnly && launcherSearchId == 0&&floatingFiles==null) stopSelfResult(startId);
            return sidebarRestartMode();
        }
        if (searchOnly) {
            searchOnly = false;
            unregisterReceiver(screenReceiver);
            screenRegistered = false;
            if (watching) ops.stopWatchingMode(opListener);
            watching = false;
        }
        try {
            searchOnly = openSearch || fromArchive || fromFiles || fromUsage;
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Sidebar control",NotificationManager.IMPORTANCE_LOW));
            PendingIntent settings = PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE);
            PendingIntent oldStop = PendingIntent.getService(this,2,new Intent(this,SidebarService.class).setAction(STOP),
                    PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_NO_CREATE);
            if(oldStop!=null)oldStop.cancel();
            Notification notification = new Notification.Builder(this,CHANNEL)
                    .setSmallIcon(R.drawable.ic_status).setContentTitle(searchOnly ? "EdgeSwitch search" : "EdgeSwitch is on")
                    .setContentText(searchOnly ? "Search is open." : "Tap for EdgeSwitch settings.").setContentIntent(settings)
                    .setOnlyAlertOnce(true).setOngoing(true).setVisibility(Notification.VISIBILITY_SECRET).build();
            if (Build.VERSION.SDK_INT >= 34) startForeground(10,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(10,notification);
            if (openSearch && !attachLauncherSearch(searchId)) {
                stopSelf(startId); return START_NOT_STICKY;
            }
            boolean initialHandleRejected = !searchOnly && ManualData.interactive(this) && !addHandle();
            if(!Settings.canDrawOverlays(this)||(searchOnly ? !ManualData.interactive(this)
                    : initialHandleRejected && !HonorSidebarRecovery.recoveryEnabled(this))) {
                HonorSidebarRecovery.stopped(this); stopSelf(); return START_NOT_STICKY;
            }
            IntentFilter screen=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            screen.addAction(Intent.ACTION_SCREEN_ON);
            screen.addAction(Intent.ACTION_POWER_CONNECTED);
            screen.addAction(Intent.ACTION_POWER_DISCONNECTED);
            registerLocal(screenReceiver,screen);
            screenRegistered=true;
            ops = getSystemService(AppOpsManager.class);
            if (ops != null) {
                ops.startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,getPackageName(),opListener);
                watching = true;
            }
            running = !searchOnly;
            if(running&&bluetoothRules==null)bluetoothRules=new BluetoothRuleReceiver(this,this::reevaluateIdle,this::onBluetoothPanelProfileChanged);
            if(!running&&bluetoothRules!=null){bluetoothRules.close();bluetoothRules=null;}
            if(running){
                ForegroundEnableService.observeHandle(this::updateHandleVisibility);
                SleepRadios.get(this).recoverOnScreen();
                idleScreenOffAt=ManualData.interactive(this)?0:System.currentTimeMillis();
                if(!ManualData.interactive(this))AutoFreeze.arm(this);
                noteSidebarUse();
            }
            if (searchOnly) {
                if(standaloneFiles)openFloatingFiles(filesState);
                else if(openSearch)showLauncherPanel(openGuideRecents);
                else showPanel(false);
                if(fromFiles&&!standaloneFiles) restoreFiles(filesState);
                if(fromArchive) {
                showArchive(archiveState);
                if(archiveViewer!=null)archiveViewer.revealSetting(intent.getStringExtra(SettingsFinder.TARGET));
            }
                if(fromUsage) showUsage(usageState);
            }
            else {
                HonorSidebarRecovery.ready(this,recovering);
                if(watchdogRecovery)HonorSidebarRecovery.watchdogRecovered(this);
                else if(recovering)Log.i("EdgeHonorWatchdog","System restored sidebar");
                HonorWatchdog.sync(this);
                if(initialHandleRejected)handleRejected();
                announce();
            }
        } catch (RuntimeException ex) {
            if (openSearch) OpenSearchActivity.SESSION.panelClosed(searchId);
            Log.w("EdgeSwitch","Cannot start sidebar",ex);
            // Android 12+ may reject a system-requested foreground restart.
            // Keep the previous explicit user intent, but stop this attempt.
            // Do not cancel a pre-existing authorized one-shot recovery token
            // in the newly created failing service; manual Stop still does.
            foregroundRecoveryDeferred=recovering&&Build.VERSION.SDK_INT>=31
                    &&ex instanceof android.app.ForegroundServiceStartNotAllowedException
                    &&HonorSidebarRecovery.canRecover(this);
            if(foregroundRecoveryDeferred){
                Log.i("EdgeHonorWatchdog","Android deferred sidebar foreground recovery; previous user intent retained");
            }else{
                Toast.makeText(this,"Could not show the sidebar on this device.",Toast.LENGTH_LONG).show();
                HonorSidebarRecovery.stopped(this);
            }
            stopSelf();
            return START_NOT_STICKY;
        }
        return sidebarRestartMode();
    }

    private boolean attachLauncherSearch(long id) {
        if (!OpenSearchActivity.SESSION.attachPanel(id, () -> {
            if (launcherSearchId == id && !destroyed) closePanel();
        })) return false;
        launcherSearchId = id;
        return true;
    }

    private void registerLocal(BroadcastReceiver receiver,IntentFilter filter) {
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver,filter,RECEIVER_NOT_EXPORTED);
        else registerReceiver(receiver,filter);
    }
    private void listenForArchivePower(){
        boolean want=!destroyed&&NotificationArchiveImport.supported()&&
                NotificationArchiveStore.powerEnabled(this);
        if(want==archivePowerRegistered)return;
        if(want){
            try{
                registerLocal(archivePowerReceiver,new IntentFilter(Intent.ACTION_POWER_CONNECTED));
                archivePowerRegistered=true;
            }catch(SecurityException blocked){archivePowerRegistered=false;}
        }else{
            unregisterReceiver(archivePowerReceiver);
            archivePowerRegistered=false;
        }
    }

    private void showArchiveTimestamp(TextView label){
        long last=NotificationArchiveStore.last(this);
        String text=last<=0?"Notifications last imported: Never":
                "Notifications last imported: "+java.text.DateFormat.getDateTimeInstance(
                        java.text.DateFormat.MEDIUM,java.text.DateFormat.SHORT).format(new java.util.Date(last));
        label.setText(text);
        label.setTooltipText(text);
    }

    private void getMainExecutorCompat(Runnable r) { new android.os.Handler(getMainLooper()).post(r); }
    private void announce() { sendBroadcast(new Intent(STATE).setPackage(getPackageName())); }
    private int panelPosition() {
        return SidebarPlacement.normalize(prefs.getInt(SidebarPlacement.PREF,SidebarPlacement.DEFAULT));
    }
    private static int panelGravity(int dock) {
        return dock==SidebarPlacement.LEFT ? Gravity.LEFT
                : dock==SidebarPlacement.CENTER ? Gravity.CENTER_HORIZONTAL : Gravity.RIGHT;
    }
    private void dockPanel(Panel owner,int dock,boolean save) {
        if(panel!=owner || !owner.isAttachedToWindow()) return;
        if(save) SettingsRollback.set(this,SidebarPlacement.PREF,dock);
        WindowManager.LayoutParams lp=(WindowManager.LayoutParams)owner.getLayoutParams();
        if(owner.customSize) {
            Point size=safeSize();
            WindowManager.LayoutParams base=new WindowManager.LayoutParams();
            base.copyFrom(lp);
            base.height=owner.normalHeight;
            SidebarResize.Frame current=panelFrame(base,size);
            setPanelFrame(lp,new SidebarResize.Frame(dockedLeft(dock,size.x-lp.width),current.top,
                    lp.width,lp.height));
            if(save) savePanelFrame(owner,lp,size);
        } else {
            lp.gravity=Gravity.CENTER_VERTICAL|panelGravity(dock);
            lp.x=dock==SidebarPlacement.CENTER?0:dp(9);
        }
        try {wm.updateViewLayout(owner,lp);}
        catch(IllegalArgumentException ignored) {return;}
        if(save) owner.announceForAccessibility(dock==SidebarPlacement.LEFT?"Panel on the left":
                dock==SidebarPlacement.CENTER?"Panel centred":"Panel on the right");
    }
    private int dp(int pixels) { return Ui.dp(windowContext,pixels); }

    private WindowManager.LayoutParams params(int width,int height,boolean isPanel) {
        int flags=WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        if (isPanel) flags|=WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        else flags|=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM;
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(width,height,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,flags,PixelFormat.TRANSLUCENT);
        int dock=panelPosition();
        p.gravity=isPanel?Gravity.CENTER_VERTICAL|panelGravity(dock):Gravity.TOP|Gravity.LEFT;
        p.x=isPanel&&dock!=SidebarPlacement.CENTER?dp(9):0;
        p.softInputMode=WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                |WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED;
        if(Build.VERSION.SDK_INT>=30) {
            p.setFitInsetsTypes(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()
                    |WindowInsets.Type.ime());
            p.setFitInsetsIgnoringVisibility(false);
        }
        p.setTitle(isPanel?"EdgeSwitch panel":"EdgeSwitch handle");
        return p;
    }

    private Rect handleSafeFrame(boolean keyboard) {
        if(Build.VERSION.SDK_INT>=30) {
            android.view.WindowMetrics metrics=wm.getCurrentWindowMetrics();
            WindowInsets wi=metrics.getWindowInsets();
            android.graphics.Insets bars=wi.getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            Rect bounds=new Rect(metrics.getBounds());
            bounds.left+=bars.left;bounds.right-=bars.right;bounds.top+=bars.top;
            int bottom=bars.bottom;
            if(keyboard) {
                bottom=Math.max(bottom,wi.getInsets(WindowInsets.Type.ime()).bottom);
                WindowInsets root=handle==null?null:handle.getRootWindowInsets();
                if(root!=null)bottom=Math.max(bottom,root.getInsets(WindowInsets.Type.ime()).bottom);
            }
            bounds.bottom-=bottom;
            return bounds;
        }
        Rect visible=new Rect();
        if(handle!=null)handle.getWindowVisibleDisplayFrame(visible);
        if(visible.isEmpty()) {
            android.graphics.Point size=safeSize();
            visible.set(0,0,size.x,size.y);
        }
        return visible;
    }

    private WindowManager.LayoutParams handleParams(HandleSettings options) {
        Rect safe=handleSafeFrame(false), visible=handleSafeFrame(true);
        int length=dp(Math.max(48,options.length+20)),thickness=dp(Math.max(32,options.thickness+16));
        int w=Math.max(1,Math.min(safe.width(),options.horizontal?length:thickness));
        int h=Math.max(1,Math.min(safe.height(),options.horizontal?thickness:length));
        WindowManager.LayoutParams layout=params(w,h,false);
        layout.x=options.placed&&!options.snap?HandlePosition.coordinate(options.x,safe.width(),w)
                :HandlePosition.dockX(options.left(),safe.width(),w,options.snap?0:dp(9));
        int y=HandlePosition.coordinate(options.y,safe.height(),h);
        layout.y=HandlePosition.fit(y,visible.height(),h);
        return layout;
    }

    private int handleRetryCount;
    private final Runnable retryHandle = () -> {
        if(destroyed||!running||!ManualData.interactive(this))return;
        if(!addHandle())handleRejected();else handleRetryCount=0;
    };
    private void handleRejected() {
        if(!HonorSidebarRecovery.recoveryEnabled(this)){
            stopSelf();
            return;
        }
        if(!Settings.canDrawOverlays(this)){
            HonorSidebarRecovery.stopped(this);
            stopSelf();
            return;
        }
        // Bounded retries for a transient screen/unlock overlay rejection, not a periodic task.
        main.removeCallbacks(retryHandle);
        if(handleRetryCount<3)main.postDelayed(retryHandle, new long[]{250,750,2000}[handleRetryCount++]);
        else Log.w("EdgeSwitch","Recovery handle rejected; wait for the next screen wake or foreground change");
    }

    private String handleDescription(HandleSettings options){
        return (options.swipe==HandleSettings.SWIPE_ONLY
                ?"Swipe to open EdgeSwitch sidebar. Hold and release to scan."
                :"Open EdgeSwitch sidebar. Hold and release to scan.")
                +(options.runningOnSwipeDown?" Swipe down for running apps.":"")
                +(options.upActions!=0?" Swipe up for quick actions.":"");
    }
    private boolean addHandle() {
        if(handle!=null)return true;
        if(!Settings.canDrawOverlays(this))return false;
        if(ForegroundEnableService.hideHandle())return true;
        HandleSettings options=new HandleSettings(prefs);
        android.widget.FrameLayout tap=new android.widget.FrameLayout(windowContext);
        HandleSettings.Mark mark=new HandleSettings.Mark(windowContext,options);
        tap.addView(mark,new android.widget.FrameLayout.LayoutParams(-1,-1));
        tap.setContentDescription(handleDescription(options));
        tap.setFocusable(true);
        tap.setOnClickListener(v->{
            KeyguardManager locks=getSystemService(KeyguardManager.class);
            if(locks!=null&&locks.isKeyguardLocked())return;
            if(panel==null)showPanel(false,true);else closePanel();
        });
        tap.setOnLongClickListener(v->{openBarcodeScanner();return true;});
        WindowManager.LayoutParams layout=handleParams(options);
        HandleDrag drag=new HandleDrag(tap,layout,options,mark);
        mark.placeHorizontally(layout.x,handleSafeFrame(false).width(),options.placed||options.snap);
        tap.setOnTouchListener(drag);
        if(Build.VERSION.SDK_INT>=30)tap.setOnApplyWindowInsetsListener((v,insets)->{
            v.removeCallbacks(fitHandle);
            v.post(fitHandle);
            return insets;
        });
        try {
            wm.addView(tap,layout);
            handle=tap;handleDrag=drag;
            return true;
        } catch(RuntimeException ex) {
            Log.w("EdgeSwitch","Overlay handle rejected",ex);
            return false;
        }
    }

    private void openBarcodeScanner() {
        KeyguardManager locks=getSystemService(KeyguardManager.class);
        if(locks!=null&&locks.isKeyguardLocked())return;
        try{
            startActivity(new Intent(this,BarcodeScannerActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP));
            if(panel!=null)closePanel();else closeRunningIcons();
        }catch(RuntimeException unavailable){
            Log.w("EdgeSwitch","Could not launch the handle scanner",unavailable);
            Toast.makeText(this,"Could not open the scanner.",Toast.LENGTH_SHORT).show();
        }
    }

    private void openHandleActions(){
        if(!HandleActionsActivity.unlocked(this))return;
        int[] choices=HandleActionsPolicy.selected(HandleActionsActivity.config(this));
        if(choices.length==0)return;
        if(choices.length==1&&choices[0]==HandleActionsPolicy.SEARCH){
            showPanel(true,true);
            return;
        }
        noteSidebarUse();
        if(HandleActionsActivity.launch(this,choices.length==1?choices[0]:0)){
            if(panel!=null)closePanel();else closeRunningIcons();
        }
    }

    private boolean runningIconsAvailable(){
        KeyguardManager locks=getSystemService(KeyguardManager.class);
        return !destroyed&&running&&handle!=null&&handle.isAttachedToWindow()
                &&prefs.getBoolean(HandleSettings.RUNNING,false)&&ManualData.interactive(this)
                &&(locks==null||!locks.isKeyguardLocked())
                &&RecentTaskSnapshot.enabled(this)&&RecentTaskSnapshot.allowed(this);
    }

    private void openRunningIcons(){
        if(runningIconList!=null||runningIconRead!=null)return;
        if(!runningIconsAvailable())return;
        if(panel!=null)closePanel();
        noteSidebarUse();
        final int request=++runningIconEpoch;
        final String packKey=IconPacks.selected(this);
        registerHomeReceiver();
        runningIconOwnsHome=true;
        runningIconRead=new FutureTask<>(()->{
            List<Entry> entries=new ArrayList<>();
            IconPacks.Pack pack=null;
            try {
                Map<String,Integer> snapshot=RecentTaskSnapshot.readRunningIcons(this);
                if(snapshot!=null&&!Thread.currentThread().isInterrupted()){
                    Set<String> added=new HashSet<>();
                    for(Entry entry:installedLauncherEntries(this,null,null)){
                        String pkg=entry.name.getPackageName();
                        if(!entry.disabled&&HandleSwipe.listBackground(
                                snapshot.getOrDefault(pkg,RecentTaskState.NOT_RUNNING))
                                &&added.add(pkg))entries.add(entry);
                    }
                    if(!entries.isEmpty()&&!Thread.currentThread().isInterrupted()
                            &&!packKey.isEmpty())pack=IconPacks.load(this,packKey);
                }
            }catch(RuntimeException unavailable){
                entries.clear();
                Log.w("EdgeSwitch","Running app icons unavailable",unavailable);
            }
            final IconPacks.Pack result=pack;
            if(!Thread.currentThread().isInterrupted())main.post(()->{
                if(request!=runningIconEpoch)return;
                runningIconRead=null;
                if(!runningIconsAvailable()||panel!=null||entries.isEmpty()){
                    closeRunningIcons();return;
                }
                showRunningIcons(entries,result);
            });
            return null;
        });
        new Thread(runningIconRead,"EdgeSwitch running icons snapshot").start();
    }

    private void showRunningIcons(List<Entry> entries,IconPacks.Pack pack){
        Rect safe=handleSafeFrame(true);
        int[] location=new int[2];
        handle.getLocationOnScreen(location);
        int w=Math.min(dp(62),safe.width());
        int h=Math.min(safe.height(),dp(8)+entries.size()*dp(50));
        if(w<dp(48)||h<dp(48)){closeRunningIcons();return;}
        android.widget.ScrollView tray=new android.widget.ScrollView(windowContext){
            @Override public boolean dispatchTouchEvent(MotionEvent event){
                if(event.getActionMasked()==MotionEvent.ACTION_OUTSIDE){closeRunningIcons();return false;}
                return super.dispatchTouchEvent(event);
            }
            @Override public boolean dispatchKeyEvent(KeyEvent event){
                if(event.getKeyCode()==KeyEvent.KEYCODE_BACK){
                    if(event.getAction()==KeyEvent.ACTION_UP)closeRunningIcons();
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }
        };
        tray.setAccessibilityPaneTitle("Running app icons");
        tray.setVerticalScrollBarEnabled(false);
        Ui.Palette palette=new Ui.Palette(windowContext,true,Ui.appearance(windowContext));
        tray.setBackground(Ui.styled(windowContext,palette.bg,16,palette.outline,0));
        LinearLayout icons=new LinearLayout(windowContext);
        icons.setOrientation(LinearLayout.VERTICAL);
        icons.setPadding(0,dp(4),0,dp(4));
        tray.addView(icons);
        Map<String,String> names=PanelPreferences.names(prefs);
        for(Entry entry:entries){
            android.widget.ImageButton icon=new android.widget.ImageButton(windowContext);
            Drawable image=pack==null?null:pack.resolve(entry.name.getPackageName(),entry.name.getClassName());
            icon.setImageDrawable(image==null?nativeIcon(entry):image);
            icon.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            icon.setPadding(dp(14),dp(8),dp(14),dp(8));
            icon.setBackground(Ui.styled(windowContext,palette.bg,12,0,0));
            icon.setContentDescription("Open "+names.getOrDefault(entry.name.getPackageName(),entry.label));
            icon.setOnClickListener(v->launchRunningIcon(tray,entry));
            icons.addView(icon,new LinearLayout.LayoutParams(-1,dp(50)));
        }
        WindowManager.LayoutParams lp=params(w,h,false);
        lp.flags=WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                |WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM;
        lp.x=HandleSwipe.beside(location[0]-safe.left,handle.getWidth(),safe.width(),w,dp(4));
        lp.y=HandlePosition.fit(location[1]-safe.top,safe.height(),h);
        lp.setTitle("EdgeSwitch running app icons");
        runningIconList=tray;
        try{
            wm.addView(tray,lp);
            if(Build.VERSION.SDK_INT>=33&&tray.findOnBackInvokedDispatcher()!=null){
                runningIconBack=this::closeRunningIcons;
                tray.findOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                        android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,runningIconBack);
            }
        }catch(RuntimeException rejected){closeRunningIcons();}
    }

    private void launchRunningIcon(View owner,Entry entry){
        if(owner!=runningIconList||runningIconRule!=null)return;
        Runnable launch=()->{
            if(runningIconList!=owner||!runningIconsAvailable()){closeRunningIcons();return;}
            closeRunningIcons();
            try {
                PackageManager pm=getPackageManager();
                String pkg=entry.name.getPackageName();
                if(DhizukuFreezer.owns(this,pkg)
                        ||AppLaunch.isDisabled(pm,pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE)))
                    throw new IllegalStateException("App is no longer enabled");
                Intent intent=AppLaunch.enabledIntent(pm,entry.name);
                if(intent==null)throw new android.content.ActivityNotFoundException();
                dispatchEnabledApp(intent,FloatActivity.NORMAL);
            }catch(RuntimeException|PackageManager.NameNotFoundException unavailable){
                Toast.makeText(this,"Could not open "+entry.label,Toast.LENGTH_SHORT).show();
            }
        };
        if(!runningIconsAvailable()){closeRunningIcons();return;}
        runningIconRule=EnableRuleRun.forLaunch(this,entry.name.getPackageName(),AccessibilityDemand.route(entry.name,null),failures->{
            runningIconRule=null;
            if(runningIconList!=owner)return;
            if(failures>0){EnableRuleRun.showBlocked(this);return;}
            launch.run();
        });
        if(runningIconRule==null)launch.run();
        else runningIconRule.start();
    }

    private void closeRunningIcons(){
        if(runningIconList==null&&runningIconRead==null&&runningIconRule==null
                &&!runningIconOwnsHome)return;
        ++runningIconEpoch;
        if(runningIconRead!=null){runningIconRead.cancel(true);runningIconRead=null;}
        if(runningIconRule!=null){runningIconRule.close();runningIconRule=null;}
        android.widget.ScrollView old=runningIconList;
        runningIconList=null;
        if(old!=null&&Build.VERSION.SDK_INT>=33&&runningIconBack!=null&&old.findOnBackInvokedDispatcher()!=null){
            try{old.findOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(runningIconBack);}
            catch(RuntimeException detached){/* Window was already closed. */}
        }
        runningIconBack=null;
        detach(old);
        runningIconOwnsHome=false;
        if(panel==null&&homeRegistered){unregisterReceiver(homeReceiver);homeRegistered=false;}
    }

    private final Runnable fitHandle=this::fitCurrentHandle;
    private void fitCurrentHandle() {
        if(handle==null||handleDrag==null||handleDrag.active||!handle.isAttachedToWindow())return;
        WindowManager.LayoutParams p=handleDrag.layout;
        WindowManager.LayoutParams desired=handleParams(handleDrag.options);
        handleDrag.mark.placeHorizontally(desired.x,handleSafeFrame(false).width(),
                handleDrag.options.placed||handleDrag.options.snap);
        if(p.x==desired.x&&p.y==desired.y&&p.width==desired.width&&p.height==desired.height)return;
        p.copyFrom(desired);
        try{wm.updateViewLayout(handle,p);}catch(IllegalArgumentException ignored){}
    }

    private android.graphics.Point safeSize() {
        if (Build.VERSION.SDK_INT>=30) {
            android.view.WindowMetrics metrics=wm.getCurrentWindowMetrics();
            android.graphics.Insets insets=metrics.getWindowInsets().getInsetsIgnoringVisibility(
                    android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());
            return new android.graphics.Point(metrics.getBounds().width()-insets.left-insets.right,
                    metrics.getBounds().height()-insets.top-insets.bottom);
        }
        android.util.DisplayMetrics m=windowContext.getResources().getDisplayMetrics();
        return new android.graphics.Point(m.widthPixels,m.heightPixels);
    }

    private final class HandleDrag implements View.OnTouchListener,View.OnAttachStateChangeListener {
        private final View view;
        private final WindowManager.LayoutParams layout;
        private final HandleSettings options;
        private final HandleSettings.Mark mark;
        private final int slop,holdSlop;
        private float downX,downY;
        private int originalX,originalY,startX,startY,currentX,currentY,width,height,visibleHeight;
        private boolean active,armed,moved,swiped,movedWhileLocked,tapExceededSlop;
        private final Runnable hold=this::beginDrag;

        HandleDrag(View view,WindowManager.LayoutParams layout,HandleSettings options,HandleSettings.Mark mark) {
            this.view=view;this.layout=layout;this.options=options;this.mark=mark;
            slop=ViewConfiguration.get(windowContext).getScaledTouchSlop();
            // Small movement during a long hold, including lifting off the glass, isn't a drag.
            holdSlop=dp(16);
            view.addOnAttachStateChangeListener(this);
        }
        private void beginDrag() {
            if(!active||armed||swiped||!view.isAttachedToWindow())return;
            KeyguardManager locks=getSystemService(KeyguardManager.class);
            if(locks!=null&&locks.isKeyguardLocked()){active=false;return;}
            armed=true;
            if(options.haptic)view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
        @Override public void onViewAttachedToWindow(View v) {}
        @Override public void onViewDetachedFromWindow(View v) {
            active=armed=false;
            v.removeCallbacks(hold);v.removeCallbacks(fitHandle);
        }

        @Override public boolean onTouch(View v,MotionEvent e) {
            switch(e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX=e.getRawX();downY=e.getRawY();
                    Rect safe=handleSafeFrame(false);
                    width=safe.width();height=safe.height();visibleHeight=handleSafeFrame(true).height();
                    originalX=layout.x;originalY=layout.y;
                    int[] location=new int[2];
                    view.getLocationOnScreen(location);
                    startX=HandlePosition.fit(location[0]-safe.left,width,layout.width);
                    startY=HandlePosition.fit(location[1]-safe.top,visibleHeight,layout.height);
                    active=true;armed=moved=swiped=movedWhileLocked=tapExceededSlop=false;
                    view.postDelayed(hold,ViewConfiguration.getLongPressTimeout());
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if(!active)return true;
                    int dx=Math.round(e.getRawX()-downX),dy=Math.round(e.getRawY()-downY);
                    tapExceededSlop|=Math.abs(dx)>slop||Math.abs(dy)>slop;
                    boolean beyond=HandleSwipe.beyondHold(dx,dy,slop,holdSlop);
                    if(!armed&&!swiped&&!beyond
                            &&e.getEventTime()-e.getDownTime()>=ViewConfiguration.getLongPressTimeout())beginDrag();
                    if(!armed) {
                        if(beyond){swiped=true;view.removeCallbacks(hold);}
                    } else if(options.locked) {
                        movedWhileLocked|=beyond;
                    } else if(moved||beyond) {
                        moved=true;
                        currentX=HandlePosition.fit(startX+dx,width,layout.width);
                        currentY=HandlePosition.fit(startY+dy,visibleHeight,layout.height);
                        move(currentX,currentY);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    view.removeCallbacks(hold);
                    if(active&&armed&&moved) {
                        boolean preferLeft=HandlePosition.docksLeft(currentX,width,layout.width);
                        if(options.snap)currentX=HandlePosition.dockX(preferLeft,width,layout.width,0);
                        savingHandlePosition=true;
                        try{
                            options.savePosition(prefs,HandlePosition.fraction(currentX,width,layout.width),
                                    Math.abs(e.getRawY()-downY)<=slop?options.y
                                    :HandlePosition.fraction(currentY,height,layout.height));
                        } finally {savingHandlePosition=false;}
                        active=armed=false;
                        // Keep an already-delivered gesture synchronous but rebuild only once.
                        main.removeCallbacks(refreshHandle);main.post(refreshHandle);
                    } else {
                        long elapsed=e.getEventTime()-e.getDownTime();
                        int timeout=ViewConfiguration.getLongPressTimeout();
                        float releasedX=e.getRawX()-downX,releasedY=e.getRawY()-downY;
                        boolean scan=active&&HandleSwipe.acceptHeldRelease(armed,swiped,moved,movedWhileLocked,
                                elapsed,timeout,HandleSwipe.beyondHold(releasedX,releasedY,slop,holdSlop));
                        boolean releasedSwipe=HandleSwipe.releasedSwipe(swiped,armed,elapsed,timeout,
                                releasedX,releasedY,dp(24));
                        boolean held=armed||!releasedSwipe&&elapsed>=timeout;
                        boolean click=active&&!held&&(!releasedSwipe?!tapExceededSlop&&options.swipe!=HandleSettings.SWIPE_ONLY
                                :options.swipe!=HandleSettings.TAP_ONLY
                                &&Math.max(Math.abs(releasedX),Math.abs(releasedY))>=dp(24));
                        boolean downForRunning=active&&!held&&HandleSwipe.running(options.runningOnSwipeDown,
                                releasedSwipe,releasedX,releasedY,dp(24));
                        boolean upForActions=active&&!held&&HandleSwipe.actions(HandleActionsActivity.config(SidebarService.this)!=0,
                                releasedSwipe,releasedX,releasedY,dp(24));
                        active=armed=false;
                        if(upForActions)openHandleActions();
                        else if(scan)openBarcodeScanner();
                        else if(downForRunning)openRunningIcons();
                        else if(click)view.performClick();else fitCurrentHandle();
                    }
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                case MotionEvent.ACTION_CANCEL:
                    view.removeCallbacks(hold);
                    if(armed&&moved)move(originalX,originalY);
                    active=armed=false;
                    fitCurrentHandle();
                    return true;
                default:return true;
            }
        }
        private void move(int x,int y) {
            if(!view.isAttachedToWindow())return;
            layout.x=x;layout.y=y;
            mark.placeHorizontally(x,width,true);
            try{wm.updateViewLayout(view,layout);}
            catch(IllegalArgumentException removed){active=armed=false;}
        }
    }

    private void updateHandleVisibility() {
        if(!running||destroyed||!ManualData.interactive(this))return;
        if(ForegroundEnableService.hideHandle()){
            if(handle!=null){
                closeRunningIcons();
                detach(handle);
                handle=null;handleDrag=null;
            }
        }else if(!addHandle())handleRejected();
    }

    private void replaceHandle() {
        if(!running||destroyed)return;
        closeRunningIcons();
        detach(handle);
        handle=null;handleDrag=null;
        if(ManualData.interactive(this)&&!addHandle())handleRejected();
    }

    private void invalidateAppearance() {
        if(panel==null)return;
        panelAppearanceDirty=true;
        main.removeCallbacks(applyPanelAppearance);
        main.post(applyPanelAppearance);
    }

    private void rethemePanel() {
        Panel current=panel;
        if(destroyed||!panelAppearanceDirty||current==null||!current.isAttachedToWindow()
                ||current.resizing||current.entrance!=null||hasPanelSubpage()||!ManualData.interactive(this))return;
        AppearanceSpec requested=Ui.appearance(windowContext);
        if(panelAppearance.encode().equals(requested.encode())&&colors.night==Ui.dark(windowContext)
                &&current.buttonSize==PanelButtonSize.selected(windowContext)
                &&current.simple==PanelModes.simple(prefs)
                &&current.horizontalSimple==PanelModes.horizontal(prefs)
                &&current.bottomUp==prefs.getBoolean(PanelPreferences.BOTTOM_UP,false)
                &&current.searchAtBottom==(current.simple||prefs.getBoolean(PanelPreferences.SEARCH_BOTTOM,false))
                &&current.buttonsAtTop==(!current.simple&&prefs.getBoolean(PanelPreferences.BUTTONS_TOP,false))){
            panelAppearanceDirty=false;
            return;
        }
        // Leave the service, launcher session, active queries and floating app windows alone.
        cancelPanelIcons(true);
        clearPackagePresentation();
        PanelCopy keep=new PanelCopy(current,list,search);
        // A mode switch replaces the window, so an in-flight refresh bound to
        // the old window cannot finish there. Cancel and resume in the new one.
        boolean restartRefresh=query!=null;
        if(restartRefresh){cancelRefresh();if(catalog==null)initialRequested=false;}
        clearArchiveLookup();clearWebFallback();clearDescriptionIndex();
        dismissGeneration++;closingBackgroundRecent=false;
        panel=null;
        detach(current);
        if(list!=null)list.setAdapter(null);
        showPanel(false,current.hiddenPanel!=null,keep);
        if(restartRefresh&&panel!=null&&catalog!=null)refreshData(true,true);
    }

    private static final class PanelCopy {
        final int row, rowOffset, cursor;
        final String query;
        final boolean keyboard, refreshed, runningFirst, bottomUp, simple, horizontalSimple;
        final int horizontalIndex;
        final UndoBanner undo;
        PanelCopy(Panel panel,ListView list,EditText search){
            row=list==null?0:list.getFirstVisiblePosition();
            View first=list==null?null:list.getChildAt(0);
            rowOffset=first==null?0:first.getTop();
            query=search==null?"":search.getText().toString();
            cursor=search==null?0:Math.max(0,search.getSelectionEnd());
            keyboard=search!=null&&(panel.pendingEditor==search||panel.finishKeyboard!=null
                    ||panel.hasWindowFocus()&&panel.keyboardVisible()&&search.hasFocus());
            refreshed=panel.refreshedForKeyboard;
            runningFirst=panel.runningFirst;
            bottomUp=panel.bottomUp;simple=panel.simple;horizontalSimple=panel.horizontalSimple;
            horizontalIndex=panel.carousel==null?0:panel.carousel.firstPosition();
            undo=panel.pinUndo;
        }
    }

    private void showLauncherPanel(boolean recents){
        showPanel(!recents);
        if(recents&&panel!=null){
            panel.suppressLaunchKeyboard=true;
            if(hasViewer())leaveViewer();
            if(filesPanel!=null)leaveFiles();
            if(recentTab!=null)recentTab.performClick();
            hideKeyboard();
            panel.requestFocus();
        }
    }

    private void showPanel(boolean forceKeyboard) { showPanel(forceKeyboard,false); }

    private void showPanel(boolean forceKeyboard, boolean fromHandle) {
        if(ManualData.interactive(this)&&Settings.canDrawOverlays(this))noteSidebarUse();
        if(panelAppearanceDirty)rethemePanel();
        showPanel(forceKeyboard,fromHandle,null);
    }

    private void showPanel(boolean forceKeyboard, boolean fromHandle,PanelCopy keep) {
        if(ScreenAiPrefs.enabled(this))ScreenAiController.cancel();
        closeRunningIcons();
        if (!ManualData.interactive(this) || !Settings.canDrawOverlays(this)) {
            if (launcherSearchId != 0 || searchOnly) closePanel();
            return;
        }
        if (panel != null) {
            if (forceKeyboard && search != null) {
                if(hasViewer()) leaveViewer();
                if(filesPanel!=null) leaveFiles();
                Panel current=panel;
                current.reveal(() -> {
                    if(panel==current&&search!=null)current.openKeyboardOnce(search);
                });
            }
            return;
        }
        AppearanceSpec requestedAppearance=Ui.appearance(windowContext);
        boolean changedAppearance=panelAppearance!=null&&(!panelAppearance.encode().equals(requestedAppearance.encode())
                ||colors!=null&&colors.night!=Ui.dark(windowContext));
        panelAppearance=requestedAppearance;
        panelAppearanceDirty=false;
        cancelPanelIcons(changedAppearance);
        colors = new Ui.Palette(windowContext,true,panelAppearance);
        int buttonHeight=PanelButtonSize.pixels(windowContext,48);
        Panel frame = new Panel(windowContext);
        frame.setOrientation(LinearLayout.VERTICAL);
        frame.setFocusableInTouchMode(true);
        frame.setBackground(Ui.panelSurface(windowContext,colors,panelAppearance,frame.simple));
        frame.setElevation(panelAppearance.floatingCards()?0:dp(8));
        frame.setPadding(dp(12),dp(10),dp(12),dp(12));
        LinearLayout bar = new LinearLayout(windowContext);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageView badge = new ImageView(windowContext);
        badge.setImageResource(R.drawable.ic_edge_glyph);
        badge.setImageTintList(android.content.res.ColorStateList.valueOf(colors.onContainer));
        badge.setBackground(Ui.shape(windowContext,colors.container,16));
        int badgeInset=PanelButtonSize.pixels(windowContext,39)/5;
        badge.setPadding(badgeInset,badgeInset,badgeInset,badgeInset);
        LinearLayout.LayoutParams badgeSize = new LinearLayout.LayoutParams(Math.min(dp(39),buttonHeight),Math.min(dp(39),buttonHeight));
        badgeSize.rightMargin = dp(6);
        bar.addView(badge,badgeSize);
        int sizeChoice=PanelButtonSize.selected(windowContext);
        TextView title = Ui.label(windowContext,"EdgeSwitch",18+2*sizeChoice,colors.text);
        Ui.emphasize(title);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(title,new LinearLayout.LayoutParams(0,buttonHeight,1));
        title.setGravity(Gravity.CENTER_VERTICAL);
        TextView close=PanelButtonSize.action(windowContext,"Refresh",false,colors);
        refreshButton=close;
        close.setSingleLine(true);
        close.setPadding(0,0,0,0);
        close.setContentDescription("Refresh EdgeSwitch data");
        close.setTooltipText("Refresh EdgeSwitch data");
        close.setOnClickListener(v->{if(filesPanel!=null)filesPanel.refresh();else refreshData(true);});
        Ui.pressMotion(close);
        ImageView archive=new ImageView(windowContext);
        archive.setImageResource(R.drawable.ic_sidebar_archive);
        archive.setImageTintList(android.content.res.ColorStateList.valueOf(colors.text));
        archive.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        archive.setContentDescription(getString(R.string.sidebar_archive));
        archive.setTooltipText(getString(R.string.sidebar_archive));
        archive.setFocusable(true);
        Ui.ripple(archive,Ui.shape(windowContext,colors.surface,18),colors.text);
        Ui.pressMotion(archive);
        archive.setOnClickListener(v->{if(frame==panel)showArchive(null);});
        LinearLayout.LayoutParams archiveSize=new LinearLayout.LayoutParams(buttonHeight,buttonHeight);
        archiveSize.setMarginEnd(dp(5));
        ImageView usage=new ImageView(windowContext);
        usage.setImageResource(R.drawable.ic_sidebar_usage);
        usage.setImageTintList(android.content.res.ColorStateList.valueOf(colors.text));
        usage.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        usage.setContentDescription(getString(R.string.sidebar_usage));
        usage.setTooltipText(getString(R.string.sidebar_usage));
        usage.setFocusable(true);
        Ui.ripple(usage,Ui.shape(windowContext,colors.surface,18),colors.text);
        Ui.pressMotion(usage);
        usage.setOnClickListener(v->{if(frame==panel)showUsage(null);});
        LinearLayout.LayoutParams usageSize=new LinearLayout.LayoutParams(buttonHeight,buttonHeight);
        usageSize.setMarginEnd(dp(5));
        ImageView freeze=new ImageView(windowContext);
        freeze.setImageResource(R.drawable.ic_sidebar_freeze);
        freeze.setImageTintList(android.content.res.ColorStateList.valueOf(colors.text));
        freeze.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        freeze.setContentDescription(getString(R.string.freezer_freeze_all));
        freeze.setTooltipText("Freeze selected apps");
        freeze.setFocusable(true);
        Ui.ripple(freeze,Ui.shape(windowContext,colors.surface,18),colors.text);
        Ui.pressMotion(freeze);
        freeze.setOnClickListener(v->{if(frame==panel)runQuickFreezer(FreezerBulkAction.FREEZE);});
        bar.addView(usage,usageSize);
        bar.addView(archive,archiveSize);
        bar.addView(freeze,new LinearLayout.LayoutParams(buttonHeight,buttonHeight));
        bar.addView(close,new LinearLayout.LayoutParams(dp(70),buttonHeight));
        LinearLayout searchBar = new LinearLayout(windowContext);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        TextView grip=PanelButtonSize.action(windowContext,"⠿",false,colors);
        grip.setContentDescription("Move EdgeSwitch panel. Drag left or right, or tap to change position.");
        grip.setPadding(0,0,0,0);
        grip.setOnClickListener(v -> dockPanel(frame,SidebarPlacement.next(panelPosition()),true));
        grip.setOnTouchListener(new PanelDrag(frame));
        LinearLayout.LayoutParams gripSize=new LinearLayout.LayoutParams(buttonHeight,buttonHeight);
        gripSize.rightMargin=dp(5);
        searchBar.addView(grip,gripSize);
        search = new EditText(windowContext);
        search.setSingleLine(true);
        search.setTextSize(14+sizeChoice);
        search.setTextColor(colors.text);
        search.setHintTextColor(colors.sub);
        search.setHint("Search phone");
        search.setContentDescription("Search apps & settings");
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(WebSearchPolicy.MAX_QUERY)});
        search.setPadding(dp(8+3*sizeChoice),0,dp(6+2*sizeChoice),0);
        search.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_search,0,0,0);
        search.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(colors.sub));
        search.setCompoundDrawablePadding(dp(5+sizeChoice));
        search.setBackground(Ui.styled(windowContext,colors.surface,panelAppearance.radius(28),
                colors.outline,panelAppearance.style));
        search.setOnFocusChangeListener((v, focused) -> v.setBackground(focused
                ? Ui.bordered(windowContext,colors.surface,panelAppearance.radius(28),colors.outline)
                : Ui.styled(windowContext,colors.surface,panelAppearance.radius(28),colors.outline,panelAppearance.style)));
        if (Build.VERSION.SDK_INT >= 29 && search.getTextCursorDrawable() != null) {
            Drawable cursor = search.getTextCursorDrawable().mutate();
            cursor.setTint(colors.accent);
            search.setTextCursorDrawable(cursor);
        }
        searchBar.addView(search,new LinearLayout.LayoutParams(0,buttonHeight,1));
        TextView clear = PanelButtonSize.action(windowContext,"Clear",false,colors);
        clear.setContentDescription("Clear search");
        Ui.pressMotion(clear);
        if(keep!=null){
            search.setText(keep.query);
            searchKey=SearchRank.key(keep.query);
            smartSearch=SmartSearchScope.parse(keep.query,searchKey);
            search.setSelection(Math.min(keep.cursor,search.length()));
            frame.refreshedForKeyboard=keep.refreshed;
            frame.runningFirst=keep.runningFirst;
        }
        clear.setVisibility(search.length()==0?View.GONE:View.VISIBLE);
        LinearLayout.LayoutParams clearLp = new LinearLayout.LayoutParams(dp(56),buttonHeight);
        clearLp.leftMargin = dp(5);
        searchBar.addView(clear,clearLp);
        clear.setOnClickListener(v -> { if (search != null) search.setText(""); });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) { }
            @Override public void onTextChanged(CharSequence s,int start,int before,int count) {
                if(panel==frame&&search!=null&&search.hasFocus())noteSidebarUse();
                clear.setVisibility(s.length()==0 ? View.GONE : View.VISIBLE);
                String raw=s.toString();
                String normalized=SearchRank.key(raw);
                SmartSearchScope scope=SmartSearchScope.parse(raw,normalized);
                if (!normalized.equals(searchKey)||!scope.equals(smartSearch)) {
                    dismissItemMenu();
                    if(scope.running()!=smartSearch.running())runningSearchRequested=false;
                    searchKey=normalized;
                    smartSearch=scope;
                    updateContactSearch();
                    renderList();
                } else if(webPane!=null&&webPane.getVisibility()==View.VISIBLE) {
                    syncWebFallback(list==null?0:list.getCount());
                }
            }
            @Override public void afterTextChanged(Editable e) { }
        });
        search.setOnEditorActionListener((v,id,event) -> {
            int decision=SearchSubmit.keyboard(id,event!=null,event==null?0:event.getKeyCode(),
                    event==null?0:event.getAction(),event!=null && event.isCanceled());
            if(decision==SearchSubmit.IGNORE) return false;
            if(decision==SearchSubmit.CONSUME) return true;
            submitPanelSearch();
            return true;
        });
        frame.header=new LinearLayout(windowContext);
        frame.header.setOrientation(LinearLayout.VERTICAL);
        frame.header.setGravity(Gravity.CENTER_VERTICAL);
        frame.brandBadge=badge;
        frame.brandTitle=title;
        frame.titleBar=bar;
        frame.headerActions=new View[]{usage,archive,freeze,close};
        frame.freezeButton=freeze;
        frame.searchBar=searchBar;
        frame.clearSearch=clear;
        Ui.place(windowContext,frame.header,bar,0);
        if(!frame.searchAtBottom)Ui.place(windowContext,frame.header,searchBar,7);
        frame.compactGrip=new View(windowContext);
        frame.compactGrip.setContentDescription(grip.getContentDescription());
        frame.compactGrip.setFocusable(true);
        frame.compactGrip.setOnClickListener(v->dockPanel(frame,SidebarPlacement.next(panelPosition()),true));
        frame.compactGrip.setOnTouchListener(new PanelDrag(frame));
        LinearLayout.LayoutParams compactGripSize=new LinearLayout.LayoutParams(dp(90),dp(14));
        compactGripSize.gravity=Gravity.CENTER_HORIZONTAL;
        frame.compactGrip.setVisibility(View.GONE);
        frame.addView(frame.compactGrip,compactGripSize);
        Ui.place(windowContext,frame,frame.header,0);
        frame.archiveTimestamp=Ui.label(windowContext,"",12,colors.sub);
        frame.archiveTimestamp.setSingleLine(true);
        frame.archiveTimestamp.setEllipsize(TextUtils.TruncateAt.END);
        frame.archiveTimestamp.setPadding(dp(3),0,dp(3),0);
        showArchiveTimestamp(frame.archiveTimestamp);
        Ui.place(windowContext,frame,frame.archiveTimestamp,panelAppearance.floatingCards()?5:3);
        if(panelAppearance.floatingCards()){
            // Each brand/control has its own surface, never a shared backing strip.
            title.setBackground(Ui.shape(windowContext,colors.panel,18));
            title.setPadding(dp(5),0,dp(5),0);
            title.setTextSize(16+sizeChoice);
            LinearLayout.LayoutParams brandSize=(LinearLayout.LayoutParams)title.getLayoutParams();
            brandSize.setMarginEnd(dp(5));
            title.setLayoutParams(brandSize);
            frame.archiveTimestamp.setBackground(Ui.shape(windowContext,colors.panel,12));
            frame.archiveTimestamp.setPadding(dp(8),dp(3),dp(8),dp(3));
        }
        List<FreeformOverlayService.HiddenMiniature> hidden = fromHandle
                ? FreeformOverlayService.listHiddenMiniatures() : java.util.Collections.emptyList();
        if (!hidden.isEmpty()) {
            frame.hiddenPanel = hiddenMiniaturesCard(hidden);
            Ui.place(windowContext,frame,frame.hiddenPanel,7);
        }
        splitCaption=Ui.label(windowContext,"",15,colors.onContainer);
        splitCaption.setSingleLine(true);
        splitCaption.setEllipsize(TextUtils.TruncateAt.END);
        splitCaption.setPadding(dp(12),dp(5),dp(12),dp(5));
        splitCaption.setBackground(Ui.shape(windowContext,colors.container,16));
        splitCaption.setVisibility(View.GONE);
        Ui.place(windowContext,frame,splitCaption,panelAppearance.floatingCards()?5:4);
        splitDiagnostic=Ui.label(windowContext,"",13,colors.onContainer);
        splitDiagnostic.setPadding(dp(12),dp(6),dp(12),dp(6));
        splitDiagnostic.setBackground(Ui.shape(windowContext,colors.container,12));
        splitDiagnostic.setVisibility(View.GONE);
        Ui.place(windowContext,frame,splitDiagnostic,3);
        itemMenu=new LinearLayout(windowContext);
        itemMenu.setOrientation(LinearLayout.VERTICAL);
        frame.actions=new ActionsScroll(windowContext);
        frame.actions.setVisibility(View.GONE);
        frame.actions.addView(itemMenu,new android.widget.ScrollView.LayoutParams(-1,-2));
        Ui.place(windowContext,frame,frame.actions,panelAppearance.floatingCards()?5:4);
        if(panelAppearance.floatingCards())frame.actions.setBackground(Ui.shape(windowContext,colors.panel,18));

        SidebarTabStrip tabs = new SidebarTabStrip(windowContext);
        tabs.setHorizontalSimple(frame.horizontalSimple);
        pinnedTab = tab(tabs,"Pinned",0);
        recentTab = tab(tabs,"Recent",1);
        runningTab = tab(tabs,"Running",RUNNING_TAB);
        runningTab.setVisibility(View.GONE);
        tabs.setExtraPrimary(runningTab);
        allTab = tab(tabs,"All apps",2);
        disabledTab = tab(tabs,"Disabled",3);
        settingsTab = tab(tabs,"Settings",4);
        filesTab = tab(tabs,"Files",5);
        pairsTab = tab(tabs,"Pairs",6);
        frame.tabs=tabs;
        Ui.place(windowContext,frame,tabs,7);
        frame.pinnedFolders=PanelButtonSize.action(windowContext,"Pinned folders",false,colors);
        frame.pinnedFolders.setOnClickListener(v->showPinnedFolders());
        frame.pinnedTools=new LinearLayout(windowContext);
        frame.pinnedTools.setVisibility(View.GONE);
        frame.pinnedFolders.setSingleLine(true);
        frame.pinnedFolders.setEllipsize(TextUtils.TruncateAt.END);
        frame.pinnedTools.addView(frame.pinnedFolders,new LinearLayout.LayoutParams(0,-2,1));
        TextView widgets=PanelButtonSize.action(windowContext,"Widgets",false,colors);
        widgets.setSingleLine(true);
        widgets.setOnClickListener(v->launchFileWindow(new Intent(this,SidebarWidgetsActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        LinearLayout.LayoutParams widgetSize=new LinearLayout.LayoutParams(-2,-2);
        widgetSize.setMarginStart(dp(panelAppearance.floatingCards()?5:4));
        frame.pinnedTools.addView(widgets,widgetSize);
        Ui.place(windowContext,frame,frame.pinnedTools,panelAppearance.floatingCards()?5:3);
        frame.compactTitle=Ui.label(windowContext,"Recents",17,colors.text);
        Ui.emphasize(frame.compactTitle);
        frame.compactTitle.setAccessibilityHeading(true);
        frame.compactTitle.setPadding(dp(12),0,dp(12),dp(4));
        frame.compactTitle.setVisibility(View.GONE);
        frame.quickLinks=new LinearLayout(windowContext);
        frame.quickLinks.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
        frame.quickLinks.setPadding(dp(panelAppearance.floatingCards()?0:4),0,dp(panelAppearance.floatingCards()?0:6),0);
        frame.quickLinks.addView(frame.compactTitle,new LinearLayout.LayoutParams(0,-2,1));
        frame.compactTabs=new LinearLayout(windowContext);
        frame.compactTabs.setGravity(Gravity.CENTER_VERTICAL);
        frame.compactTabs.setVisibility(View.GONE);
        frame.compactRecent=PanelButtonSize.action(windowContext,"Recent",false,colors);
        frame.compactRunning=PanelButtonSize.action(windowContext,"Running",false,colors);
        for(TextView tab:new TextView[]{frame.compactRecent,frame.compactRunning}){
            tab.setMaxLines(1);
            tab.setEllipsize(TextUtils.TruncateAt.END);
            tab.setPadding(dp(3),dp(4),dp(3),dp(4));
            LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,-2,1);
            size.setMarginEnd(dp(panelAppearance.floatingCards()?5:3));
            frame.compactTabs.addView(tab,size);
        }
        frame.compactRecent.setOnClickListener(v->recentTab.performClick());
        frame.compactRunning.setOnClickListener(v->runningTab.performClick());
        frame.quickLinks.addView(frame.compactTabs,new LinearLayout.LayoutParams(0,-2,1));
        frame.autoLinks=new android.widget.Switch(windowContext);
        frame.autoLinks.setText("Auto links");
        frame.autoLinks.setTextSize(13);
        frame.autoLinks.setTextColor(colors.text);
        frame.autoLinks.setSwitchPadding(dp(4));
        frame.autoLinks.setMinHeight(dp(44));
        frame.autoLinks.setTooltipText("Open supported sites directly in apps");
        frame.autoLinks.setContentDescription("Open supported sites in apps automatically");
        int[][] checked={{android.R.attr.state_checked},{}};
        frame.autoLinks.setThumbTintList(new android.content.res.ColorStateList(checked,new int[]{colors.accent,colors.sub}));
        frame.autoLinks.setTrackTintList(new android.content.res.ColorStateList(checked,new int[]{colors.container,colors.surface}));
        frame.autoLinks.setChecked(RoutePrefs.autoSite(this));
        frame.autoLinks.setOnCheckedChangeListener((v,on)->{
            if(on!=RoutePrefs.autoSite(this)){RoutePrefs.autoSite(this,on);noteSidebarUse();}
        });
        LinearLayout.LayoutParams autoLinkSize=new LinearLayout.LayoutParams(-2,-2);
        if(panelAppearance.floatingCards()){
            frame.autoLinks.setBackground(Ui.shape(windowContext,colors.panel,18));
            frame.autoLinks.setPadding(dp(10),0,dp(8),0);
            frame.autoLinks.setMinHeight(dp(36));
            autoLinkSize.setMarginStart(dp(5));
        }
        frame.quickLinks.addView(frame.autoLinks,autoLinkSize);
        // One compact, always-accessible display control in every panel mode.
        // The setting never deletes shortcuts or disables app search.
        frame.shortcutVisibility=footerAction("",R.drawable.ic_app_shortcuts,true);
        frame.shortcutVisibility.setOnClickListener(v->{
            boolean show=!PanelPreferences.showAppShortcuts(prefs);
            SettingsRollback.set(this,PanelPreferences.SHOW_APP_SHORTCUTS,show);
            Toast.makeText(this,show?"App shortcuts shown":"App shortcuts hidden",Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams shortcutVisibilitySize=new LinearLayout.LayoutParams(buttonHeight,buttonHeight);
        shortcutVisibilitySize.setMarginStart(dp(panelAppearance.floatingCards()?5:4));
        frame.quickLinks.addView(frame.shortcutVisibility,shortcutVisibilitySize);
        frame.shortcutVisibility.setOnLongClickListener(v->{refreshPublishedShortcuts();return true;});
        frame.updateShortcutVisibilityButton();
        TextView ai=PanelButtonSize.action(windowContext,"AI",false,colors);
        ai.setSingleLine(true);
        ai.setPadding(0,0,0,0);
        ai.setOnClickListener(v->{
            boolean on=SemanticModels.togglePanel(this);
            frame.updateAiButton();
            clearSemanticSearch();renderList();
            SemanticModels models=new SemanticModels(this);
            Toast.makeText(this,!on?"AI search off":models.ready()&&models.indexed()?
                    "AI search on":"AI search on. Hold AI to build the search index.",Toast.LENGTH_SHORT).show();
        });
        ai.setOnLongClickListener(v->{
            if(SemanticRefreshService.begin(this))
                Toast.makeText(this,"AI refresh requested. Pause, resume or stop in notifications.",Toast.LENGTH_SHORT).show();
            return true;
        });
        Ui.pressMotion(ai);
        LinearLayout.LayoutParams aiSize=new LinearLayout.LayoutParams(buttonHeight,buttonHeight);
        aiSize.setMarginStart(dp(panelAppearance.floatingCards()?5:4));
        frame.quickLinks.addView(ai,aiSize);
        frame.aiButton=ai;
        frame.updateAiButton();
        frame.simpleRefresh=PanelButtonSize.action(windowContext,"↻",false,colors);
        frame.simpleRefresh.setContentDescription("Refresh EdgeSwitch data");
        frame.simpleRefresh.setTooltipText("Refresh apps and shortcuts");
        frame.simpleRefresh.setOnClickListener(v->refreshData(true));
        LinearLayout.LayoutParams simpleRefreshSize=new LinearLayout.LayoutParams(buttonHeight,buttonHeight);
        if(panelAppearance.floatingCards())simpleRefreshSize.setMarginStart(dp(5));
        frame.quickLinks.addView(frame.simpleRefresh,simpleRefreshSize);
        frame.simpleRefresh.setVisibility(frame.simple?View.VISIBLE:View.GONE);
        Ui.place(windowContext,frame,frame.quickLinks,panelAppearance.floatingCards()?5:0);
        if(frame.horizontalSimple){
            ViewGroup.LayoutParams tabsLayout=tabs.getLayoutParams();
            frame.removeView(tabs);frame.addView(tabs,frame.indexOfChild(frame.quickLinks)+1,tabsLayout);
        }
        // Separate optional action: never changes the existing AI semantic toggle.
        if(running&&!searchOnly&&ScreenAiPrefs.enabled(this)){
            frame.screenAiButton=PanelButtonSize.action(windowContext,"Screen AI",false,colors);
            frame.screenAiButton.setMinHeight(dp(36));
            frame.screenAiButton.setContentDescription("Screen AI · read visible text and use local tools");
            frame.screenAiButton.setOnClickListener(v->{
                if(panel!=frame||!running||searchOnly||!ScreenAiPrefs.enabled(this))return;
                // This explicit tap hands the one-shot request to Screen AI only after
                // the existing window is removed; ordinary panel dismissal cancels it.
                closePanelWithoutStopping();
                ScreenAiController.open(this);
            });
            Ui.place(windowContext,frame,frame.screenAiButton,panelAppearance.floatingCards()?5:3);
        }
        if(panelAppearance.floatingCards()){
            // No full-width filled strip. The title and switch are separate floating pills.
            frame.compactTitle.setBackground(Ui.shape(windowContext,colors.panel,18));
            frame.compactTitle.setMinHeight(buttonHeight);
            frame.compactTitle.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            frame.compactTitle.setPadding(dp(10),0,dp(10),0);
            frame.compactTitle.setSingleLine(true);
            frame.compactTitle.setEllipsize(TextUtils.TruncateAt.END);
        }
        frame.panelProfile=Ui.label(windowContext,"",13,colors.sub);
        frame.panelProfile.setPadding(dp(10),dp(3),dp(10),dp(2));
        frame.panelProfile.setSingleLine(true);
        frame.panelProfile.setEllipsize(TextUtils.TruncateAt.END);
        frame.panelProfile.setVisibility(View.GONE);
        Ui.place(windowContext,frame,frame.panelProfile,panelAppearance.floatingCards()?5:0);
        if(panelAppearance.floatingCards())frame.panelProfile.setBackground(Ui.shape(windowContext,colors.panel,12));
        frame.endSession=PanelButtonSize.action(windowContext,"End Use once session",false,colors);
        frame.endSession.setVisibility(View.GONE);
        frame.endSession.setOnClickListener(v->endUseOnce(frame));
        Ui.place(windowContext,frame,frame.endSession,panelAppearance.floatingCards()?5:3);
        recentSummary=Ui.label(windowContext,"",13,colors.sub);
        recentSummary.setPadding(dp(10),dp(5),dp(10),dp(6));
        if(panelAppearance.floatingCards())recentSummary.setBackground(Ui.shape(windowContext,colors.panel,14));
        recentSummary.setVisibility(View.GONE);
        LinearLayout runningControls=new LinearLayout(windowContext);
        runningControls.setGravity(Gravity.CENTER_VERTICAL);
        runningControls.addView(recentSummary,new LinearLayout.LayoutParams(0,-2,1));
        closeAllApps=PanelButtonSize.action(windowContext,"Close all apps",false,colors);
        closeAllApps.setTextSize(12);
        closeAllApps.setMinHeight(dp(36));
        closeAllApps.setVisibility(View.GONE);
        closeAllApps.setTooltipText("Close background tasks without freezing apps");
        closeAllApps.setOnClickListener(v->closeAllBackgroundApps());
        LinearLayout.LayoutParams closeAllSize=new LinearLayout.LayoutParams(-2,-2);
        if(panelAppearance.floatingCards())closeAllSize.setMarginStart(dp(5));
        if(frame.horizontalSimple){
            closeAllApps.setSingleLine(true);
            closeAllSize.setMarginEnd(dp(4));
            frame.quickLinks.addView(closeAllApps,1,closeAllSize);
        }else runningControls.addView(closeAllApps,closeAllSize);
        frame.runningControls=runningControls;
        if(panelAppearance.floatingCards())runningControls.setVisibility(View.GONE);
        Ui.place(windowContext,frame,runningControls,panelAppearance.floatingCards()?5:0);
        recentUsageAccess=PanelButtonSize.action(windowContext,"Allow usage access for durations",false,colors);
        recentUsageAccess.setVisibility(View.GONE);
        recentUsageAccess.setOnClickListener(v->launchFileWindow(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        Ui.place(windowContext,frame,recentUsageAccess,panelAppearance.floatingCards()?5:0);
        if(panelAppearance.floatingCards()){
            // Retain the same permission action and readable text, without a wide slab.
            LinearLayout.LayoutParams usagePromptSize=(LinearLayout.LayoutParams)recentUsageAccess.getLayoutParams();
            usagePromptSize.width=LinearLayout.LayoutParams.WRAP_CONTENT;
            usagePromptSize.gravity=Gravity.END;
            recentUsageAccess.setLayoutParams(usagePromptSize);
            recentUsageAccess.setMinHeight(dp(36));
        }
        TextView quickTip=GettingStarted.tip(windowContext,colors,"Tip: search your phone",
                "Find apps, shortcuts and settings here. Hold an app for more actions.");
        quickTip.setVisibility(View.GONE);
        Ui.place(windowContext,frame,quickTip,panelAppearance.floatingCards()?5:0);
        empty = Ui.label(windowContext,"Loading apps…",14,colors.sub);
        empty.setPadding(dp(8),dp(14),dp(8),dp(8));
        if(panelAppearance.floatingCards())empty.setBackground(Ui.shape(windowContext,colors.panel,18));
        Ui.place(windowContext,frame,empty,panelAppearance.floatingCards()?5:0);
        list = new RecentSwipeList(windowContext,new RecentSwipeList.Dismiss(){
            @Override public int cardKind(int position,View rendered){return renderedSwipeCard(frame,position,rendered);}
            @Override public String candidate(int position){return backgroundSwipeKey(position);}
            @Override public void close(String key){dismissBackgroundRecent(key);}
            @Override public int blankTab(){return blankSwipeOrigin(frame);}
            @Override public void switchTab(int origin,boolean next){switchBlankTab(frame,origin,next);}
        });
        list.setDivider(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        list.setDividerHeight(dp(3));
        list.setDrawSelectorOnTop(true);
        list.setSelector(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf((colors.text & 0x00ffffff) | 0x25000000),
                null,Ui.shape(windowContext,android.graphics.Color.WHITE,16)));
        list.setVerticalScrollBarEnabled(true);
        list.setOnItemClickListener((p,item,pos,id) -> open((Entry)p.getItemAtPosition(pos)));
        list.setOnItemLongClickListener((p,item,pos,id) -> {
            Entry entry=(Entry)p.getItemAtPosition(pos);
            if(!inSplitPicker()&&entry.web==null&&!entry.phoneHistory)showItemMenu(entry);
            return true;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,0,1);
        lp.topMargin = dp(6);
        if(frame.horizontalSimple){
            FrameLayout host=new FrameLayout(windowContext);
            host.addView(list,new FrameLayout.LayoutParams(-1,-1));
            frame.carousel=new HorizontalSimpleStrip(windowContext);
            frame.carousel.setVisibility(View.GONE);
            host.addView(frame.carousel,new FrameLayout.LayoutParams(-1,-1));
            frame.results=host;frame.addView(host,lp);
        }else{
            frame.results=list;
            frame.addView(list,lp);
        }
        webPane=new android.widget.ScrollView(windowContext);
        webPane.setFillViewport(false);
        if(panelAppearance.floatingCards())webPane.setBackground(Ui.shape(windowContext,colors.panel,18));
        webPane.setVisibility(View.GONE);
        webRows=new LinearLayout(windowContext);
        webRows.setOrientation(LinearLayout.VERTICAL);
        webRows.setPadding(dp(8),dp(3),dp(8),dp(4));
        webPane.addView(webRows,new android.widget.ScrollView.LayoutParams(-1,-2));
        LinearLayout.LayoutParams webSize=new LinearLayout.LayoutParams(-1,0,1);
        if(panelAppearance.floatingCards())webSize.topMargin=dp(5);
        frame.addView(webPane,webSize);
        frame.pinUndo=new UndoBanner(windowContext,colors);
        if(keep!=null&&keep.undo!=null)keep.undo.copyTo(frame.pinUndo);
        Ui.place(windowContext,frame,frame.pinUndo,panelAppearance.floatingCards()?5:3);
        // Outside the weighted result list: neither action scrolls away with the results.
        LinearLayout footer=new LinearLayout(windowContext);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        TextView settings=footerAction("",R.drawable.ic_tune,false);
        settings.setContentDescription(getString(R.string.sidebar_open_settings));
        settings.setTooltipText(getString(R.string.sidebar_settings));
        settings.setOnClickListener(v->{
            startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            closePanel();
        });
        TextView mode=footerAction(getString(R.string.sidebar_go_compact),0,false);
        mode.setOnClickListener(v->{
            if(hasPanelSubpage())return;
            SettingsRollback.set(this,PanelModes.ROLLBACK,PanelModes.next(PanelModes.selected(prefs)));
        });
        frame.modeButton=mode;
        TextView keyboard=footerAction("",R.drawable.ic_sidebar_keyboard,true);
        keyboard.setContentDescription(getString(R.string.sidebar_show_keyboard));
        keyboard.setTooltipText(keyboard.getContentDescription());
        TextView dismiss=footerAction(getString(R.string.sidebar_close),0,false);
        dismiss.setContentDescription(getString(R.string.sidebar_close_panel));
        keyboard.setOnClickListener(v -> frame.toggleKeyboard());
        dismiss.setOnClickListener(v -> { if(hasPanelSubpage()) backInPanel(); else closePanel(); });
        if(frame.simple)dismiss.setText("×");
        addFooterButton(footer,dismiss,frame.simple,buttonHeight);
        addFooterButton(footer,settings,true,buttonHeight);
        addFooterButton(footer,mode,false,buttonHeight);
        addFooterButton(footer,keyboard,true,buttonHeight);
        frame.keyboardButton=keyboard;
        frame.dismissButton=dismiss;
        frame.footer=footer;
        frame.lowerControls=new LinearLayout(windowContext);
        frame.lowerControls.setOrientation(LinearLayout.VERTICAL);
        Ui.place(windowContext,frame,frame.lowerControls,0);
        if(frame.buttonsAtTop){
            LinearLayout.LayoutParams footerLp=new LinearLayout.LayoutParams(-1,-2);
            footerLp.bottomMargin=dp(panelAppearance.floatingCards()?5:4);
            frame.addView(footer,frame.indexOfChild(frame.header),footerLp);
        }else if(!frame.horizontalSimple)Ui.place(windowContext,frame.lowerControls,footer,6);
        if(frame.horizontalSimple){
            frame.horizontalFooter=new LinearLayout(windowContext);
            frame.horizontalFooter.setGravity(Gravity.CENTER_VERTICAL);
            Ui.place(windowContext,frame.lowerControls,frame.horizontalFooter,5);
        }else if(frame.searchAtBottom)Ui.place(windowContext,frame.lowerControls,searchBar,7);
        WindowManager.LayoutParams firstLayout=panelParams(frame);
        if(keep==null)frame.prepareEntrance(Ui.panelEntrance(this),firstLayout);
        try {
            wm.addView(frame,firstLayout);
        } catch (RuntimeException ex) {
            Log.w("EdgeSwitch","Overlay panel rejected",ex);
            closePanel();
            return;
        }
        panel = frame;
        refreshWindowFlags();
        registerHomeReceiver();
        // A user who enables keyboard-on-launch is explicitly asking for search.
        // Do not silently override that choice because a previous tab or a
        // hidden miniature was saved. Explicit file/archive/usage intents still
        // open their requested subpage and cancel the pending keyboard request.
        boolean launchKeyboard=forceKeyboard||prefs.getBoolean(Ui.KEYBOARD_ON_LAUNCH,false);
        int subtab=keep==null&&!launchKeyboard&&!frame.compact&&!frame.simple?prefs.getInt(PANEL_SUBTAB,-1):-1;
        boolean restoreSubtab=subtab==5||subtab==6;
        boolean showKeyboard=keep!=null?keep.keyboard:launchKeyboard;
        if(keep==null&&!showKeyboard&&!restoreSubtab&&!frame.compact&&!frame.simple&&!inSplitPicker()&&hidden.isEmpty()
                &&GettingStarted.showTip(this,GettingStarted.PANEL)){
            quickTip.setVisibility(View.VISIBLE);
            GettingStarted.tipShown(this,GettingStarted.PANEL);
        }
        frame.requestFocus();
        restoreMainTab(frame);
        tabs.showTab(new TextView[]{pinnedTab,recentTab,allTab,disabledTab,settingsTab}[selected]);
        tagSnapshot=tags.snapshot();
        appNames=PanelPreferences.names(prefs);
        adoptSnapshot(false);
        updateContactSearch();
        renderList();
        if(subtab==5)showFiles(null);
        else if(subtab==6){
            tabs.showTab(pairsTab);
            showSavedAppPairs();
        }
        if(keep!=null&&list!=null&&keep.simple==frame.simple&&keep.horizontalSimple==frame.horizontalSimple&&keep.bottomUp==frame.bottomUp){
            if(frame.carousel!=null&&frame.carousel.getVisibility()==View.VISIBLE)frame.carousel.scrollToIndex(keep.horizontalIndex);
            else if(keep.row<list.getCount())list.setSelectionFromTop(keep.row,keep.rowOffset);
        }
        // Focus only after the content and the compact search field have been
        // laid out, and after any entrance animation completes.
        if(showKeyboard)frame.reveal(() -> {
            if(panel==frame&&!frame.suppressLaunchKeyboard&&search!=null&&filesPanel==null&&!hasViewer())frame.openKeyboardOnce(search);
        });
        // The window can paint its cached content before starting background refresh and probes.
        frame.openWork=()->{
            if(panel!=frame)return;
            checkWindowControls(false);
            reconcileOpenFrozen(frame);
            if(catalog==null&&!initialRequested) {
                initialRequested=true;
                refreshData(false);
            } else {
                applySelectedIconPack();
                refreshRemotePublisherOnOpen();
            }
        };
    }

    private LinearLayout hiddenMiniaturesCard(List<FreeformOverlayService.HiddenMiniature> windows) {
        LinearLayout card = new LinearLayout(windowContext);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(8),dp(4),dp(8),dp(3));
        card.setBackground(Ui.bordered(windowContext,colors.surface,18,colors.outline));
        LinearLayout heading = new LinearLayout(windowContext);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.label(windowContext,getString(R.string.hidden_miniatures),15,colors.text);
        title.setAccessibilityHeading(true);
        Ui.emphasize(title);
        heading.addView(title,new LinearLayout.LayoutParams(0,dp(29),1));
        TextView count = Ui.label(windowContext,Integer.toString(windows.size()),13,colors.onContainer);
        count.setContentDescription(getResources().getQuantityString(
                R.plurals.hidden_miniature_count,windows.size(),windows.size()));
        count.setGravity(Gravity.CENTER);
        count.setBackground(Ui.shape(windowContext,colors.container,12));
        heading.addView(count,new LinearLayout.LayoutParams(dp(32),dp(24)));
        card.addView(heading,new LinearLayout.LayoutParams(-1,-2));
        ScrollView scroll = new ScrollView(windowContext);
        scroll.setFillViewport(false);
        LinearLayout entries = new LinearLayout(windowContext);
        entries.setOrientation(LinearLayout.VERTICAL);
        for (FreeformOverlayService.HiddenMiniature item : windows) {
            LinearLayout row = new LinearLayout(windowContext);
            row.setGravity(Gravity.CENTER_VERTICAL);
            ImageView icon = new ImageView(windowContext);
            icon.setImageDrawable(item.icon);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            int iconSize=AppIconSize.pixels(windowContext,26);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize,iconSize);
            iconLp.setMarginEnd(dp(8));
            row.addView(icon,iconLp);
            TextView name = Ui.label(windowContext,item.label.toString(),15,colors.text);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(name,new LinearLayout.LayoutParams(0,-2,1));
            TextView show = PanelButtonSize.action(windowContext,getString(R.string.hidden_miniature_show),false,colors);
            show.setContentDescription(getString(R.string.hidden_miniature_show_app,item.label));
            show.setOnClickListener(v -> {
                if (FreeformOverlayService.showHiddenMiniature(item)) closePanel();
                else {
                    Toast.makeText(this,R.string.hidden_miniature_unavailable,Toast.LENGTH_SHORT).show();
                    closePanel();
                }
            });
            Ui.pressMotion(show);
            row.addView(show,new LinearLayout.LayoutParams(dp(65),PanelButtonSize.pixels(windowContext,48)));
            entries.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }
        scroll.addView(entries,new ScrollView.LayoutParams(-1,-2));
        card.addView(scroll,new LinearLayout.LayoutParams(-1,Math.min(windows.size(),3)*Math.max(PanelButtonSize.pixels(windowContext,48),AppIconSize.pixels(windowContext,26))));
        return card;
    }

    private void addFooterButton(LinearLayout row,TextView button,boolean icon,int height) {
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(icon?height:0,height,icon?0:1);
        if(row.getChildCount()>0) size.setMarginStart(dp(panelAppearance.floatingCards()?5:4));
        row.addView(button,size);
    }

    private TextView footerAction(String text,int icon,boolean primary) {
        TextView button=PanelButtonSize.action(windowContext,text,primary,colors);
        button.setSingleLine(true);
        button.setGravity(Gravity.CENTER);
        button.setEllipsize(TextUtils.TruncateAt.END);
        if(icon!=0) {
            setControlGlyph(button,icon);
        }
        Ui.pressMotion(button);
        return button;
    }

    private void setControlGlyph(TextView button,int icon) {
        Drawable glyph=windowContext.getDrawable(icon).mutate();
        glyph.setBounds(0,0,glyph.getIntrinsicWidth(),glyph.getIntrinsicHeight());
        glyph.setTint(button.getCurrentTextColor());
        android.text.SpannableString artwork=new android.text.SpannableString("\uFFFC");
        artwork.setSpan(new android.text.style.ImageSpan(glyph,android.text.style.ImageSpan.ALIGN_CENTER),
                0,artwork.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        button.setText(artwork);
        button.setPadding(0,0,0,0);
    }

    /** Typing, switching tabs and updating Recents filter the manually loaded contacts in RAM. */
    private void updateContactSearch() {
        contactMatches=java.util.Collections.emptyList();
        if(panel==null||inSplitPicker()||smartSearch.scoped()||!ContactSearch.allowed(this)) return;
        ContactSearch.Index contacts=ManualData.current.contacts;
        if(contacts==ContactSearch.Index.EMPTY) return;
        if(searchKey.length()>=2)
            contactMatches=contacts.find(searchKey,Tags.matchingContacts(searchKey,tagSnapshot));
    }

    private void restoreMainTab(Panel frame){
        int saved=prefs.getInt("tab",2);
        restoreRunning=saved==RUNNING_TAB;
        selected=(frame.simple&&!frame.horizontalSimple)||frame.compact||restoreRunning?1:AppOrder.safeTab(saved);
        if(frame.simple&&!frame.horizontalSimple)restoreRunning=false;
    }

    private int blankSwipeOrigin(Panel owner){
        if(owner!=panel||owner.results!=list||owner.entrance!=null||owner.simple||hasPanelSubpage()
                ||!searchKey.isEmpty()||owner.keyboardVisible())return PanelTabSwipePolicy.NONE;
        if(owner.compact)return owner.compactTabs.isShown()?selected:PanelTabSwipePolicy.NONE;
        return owner.tabs.isShown()?selected:PanelTabSwipePolicy.NONE;
    }
    private void switchBlankTab(Panel owner,int origin,boolean next){
        // Running may disappear while the finger is down, or the panel may
        // have changed mode/search state. Never navigate a different page.
        if(blankSwipeOrigin(owner)!=origin)return;
        int[] ids=owner.compact?new int[]{1,RUNNING_TAB}:new int[]{0,1,RUNNING_TAB,2,3,4,5,6};
        TextView[] buttons=owner.compact?new TextView[]{owner.compactRecent,owner.compactRunning}:
                new TextView[]{pinnedTab,recentTab,runningTab,allTab,disabledTab,settingsTab,filesTab,pairsTab};
        boolean[] visible=new boolean[buttons.length];
        for(int i=0;i<buttons.length;i++)visible[i]=buttons[i]!=null&&buttons[i].isShown()&&buttons[i].isEnabled();
        int target=PanelTabSwipePolicy.adjacent(origin,next,ids,visible);
        if(target==PanelTabSwipePolicy.NONE)return;
        for(int i=0;i<ids.length;i++)if(ids[i]==target){
            // Same preference, on-click routing and visual highlighting as a
            // normal tab press. Never invoke a hidden or unrelated tab.
            buttons[i].performClick();return;
        }
    }

    private TextView tab(SidebarTabStrip tabs,String label,int id) {
        TextView button = PanelButtonSize.action(windowContext,label,false,colors);
        button.setSingleLine(true);
        button.setEllipsize(null);
        button.setOnClickListener(v -> {
            tabs.showTab(v);
            if(pinnedFolderId!=null){pinnedFolderId=null; if(id==selected&&searchKey.isEmpty())renderList();}
            restoreRunning=false;
            if(id==5) {
                prefs.edit().putInt(PANEL_SUBTAB,5).apply();
                showFiles(null);
                return;
            }
            if(filesPanel!=null) leaveFiles();
            if(id==6) {
                prefs.edit().putInt(PANEL_SUBTAB,6).apply();
                showSavedAppPairs();
                return;
            }
            prefs.edit().remove(PANEL_SUBTAB).putInt("tab",id).apply();
            if (selected == id && searchKey.isEmpty()) {dismissItemMenu();return;}
            selected = id;
            dismissItemMenu();
            boolean clearing=!searchKey.isEmpty();
            if (search != null && search.length() != 0) search.setText("");
            hideKeyboard();
            if (panel != null) panel.requestFocus();
            if(!clearing) {updateContactSearch();renderList();}
            Ui.selectPulse(v);
        });
        tabs.addTab(button);
        return button;
    }

    private ExecutorService foregroundWorker() {
        if(worker==null) worker=Executors.newSingleThreadExecutor(r->new Thread(r,"EdgeSwitch foreground refresh"));
        return worker;
    }

    private void adoptSnapshot() { adoptSnapshot(true); }
    private void adoptSnapshot(boolean checkFrozen) {
        ManualData.Snapshot snapshot=ManualData.current;
        catalog=snapshot.catalog==null?null:snapshot.catalog.items;
        if(indexedCatalog!=catalog){indexedCatalog=null;catalogByKey=java.util.Collections.emptyMap();}
        iconPack=IconPacks.selected(this).equals(snapshot.iconKey)?snapshot.icons:null;
        // A verified/newer presentation result can arrive after an older
        // background snapshot was captured. Keep only UI metadata consistent.
        applyPresentationToCatalog(packagePresentation.snapshot());
        if(checkFrozen&&panel!=null)reconcileOpenFrozen(panel);
    }

    private final PanelPackageState packagePresentation=new PanelPackageState();
    private final Set<String> changedPresentationPackages=new java.util.LinkedHashSet<>();
    private ExecutorService presentationWorker;
    private Future<?> presentationWork;
    private final Runnable drainPackageReads=this::readPackagePresentation;
    private final Object PACKAGE_PRESENTATION_ROWS=new Object();
    private final Object PACKAGE_PRESENTATION_READS=new Object();
    private final Runnable packageRowsRefresh=()->{
        if(panel==null||list==null||destroyed||inSplitPicker()||filesPanel!=null||hasViewer())return;
        RecentSwipeList owner=list;
        whenRowsSettled(owner,PACKAGE_PRESENTATION_ROWS,()->{
            if(list==owner&&panel!=null&&!inSplitPicker()&&filesPanel==null&&!hasViewer()){
                updateContactSearch();renderList();
            }
        });
    };
    private void queuePackageRowsRefresh(){
        main.removeCallbacks(packageRowsRefresh);main.postDelayed(packageRowsRefresh,100);
    }
    // Called after an already-confirmed freeze/thaw, including Dhizuku which
    // need not emit a normal package enabled-state broadcast.
    static void packagePresentationChanged(String pkg){
        SidebarService active=presentationService.get();
        if(active==null||pkg==null)return;
        active.main.post(()->{
            if(presentationService.get()==active&&!active.destroyed)active.invalidatePackagePresentation(pkg);
        });
    }
    private void invalidatePackagePresentation(String pkg){
        if(pkg==null||pkg.isEmpty())return;
        packagePresentation.invalidate(pkg);
        changedPresentationPackages.add(pkg);
        if(panel!=null)requestPackagePresentation(pkg,null);
    }
    private void reconcileOpenFrozen(Panel owner){
        if(panel!=owner||catalog==null)return;
        Set<String> dirty=new HashSet<>(AutoFreeze.recheck());dirty.addAll(changedPresentationPackages);
        for(String pkg:dirty){
            // An invalidation during an in-flight request already queued the
            // replacement. On each newly opened panel, no cache survives.
            requestPackagePresentation(pkg,null);
        }
        changedPresentationPackages.clear();
    }
    private void requestPackagePresentation(String pkg,Boolean hint){
        if(panel==null||destroyed||pkg==null||pkg.isEmpty())return;
        if(packagePresentation.request(pkg,hint)&&presentationWork==null){
            main.removeCallbacks(drainPackageReads);main.post(drainPackageReads);
        }
    }
    private void readPackagePresentation(){
        final Panel owner=panel;
        if(owner==null||destroyed||presentationWork!=null)return;
        // Package presentation is advisory. Do not compete with the first
        // visible frame or an active drag/fling; authoritative launches still
        // query Android independently.
        if(owner.entrance!=null)return;
        if(list!=null&&list.interacting()){
            whenRowsSettled(list,PACKAGE_PRESENTATION_READS,drainPackageReads);
            return;
        }
        final List<PanelPackageState.Request> batch=packagePresentation.take();
        if(batch.isEmpty())return;
        if(presentationWorker==null)presentationWorker=Executors.newSingleThreadExecutor(r->new Thread(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);r.run();
        },"EdgeSwitch visible package states"));
        presentationWork=presentationWorker.submit(()->{
            Map<PanelPackageState.Request,PanelPackageState.State> read=new java.util.LinkedHashMap<>();
            for(PanelPackageState.Request r:batch){
                if(Thread.currentThread().isInterrupted())return;
                PanelPackageState.State result;
                try{result=PanelPackageState.State.valueOf(EnableRules.state(this,r.pkg).name());}
                catch(RuntimeException denied){result=PanelPackageState.State.UNKNOWN;}
                read.put(r,result);
            }
            main.post(()->{
                if(destroyed||panel!=owner)return;
                presentationWork=null;
                Map<String,PanelPackageState.State> changed=new HashMap<>();
                for(Map.Entry<PanelPackageState.Request,PanelPackageState.State> item:read.entrySet()){
                    PanelPackageState.Request r=item.getKey();PanelPackageState.State state=item.getValue();
                    if(!packagePresentation.deliver(r,state))continue;
                    if(PanelPackageState.changed(r,state))changed.put(r.pkg,state);
                }
                if(!changed.isEmpty()){
                    applyPresentationToCatalog(changed);queuePackageRowsRefresh();
                }
                // Yield between bounded batches; no periodic polling.
                main.post(drainPackageReads);
            });
        });
    }
    private void applyPresentationToCatalog(Map<String,PanelPackageState.State> states){
        if(catalog==null||states.isEmpty())return;
        List<Entry> updated=null;
        for(int i=0;i<catalog.size();i++){
            Entry entry=catalog.get(i);
            String pkg=presentationPackage(entry);
            PanelPackageState.State state=states.get(pkg);
            if(state!=PanelPackageState.State.ENABLED&&state!=PanelPackageState.State.DISABLED)continue;
            boolean frozen=state==PanelPackageState.State.DISABLED;
            if(entry.disabled==frozen)continue;
            if(updated==null)updated=new ArrayList<>(catalog);
            updated.set(i,entry.name!=null?new Entry(entry.name,entry.label,frozen):new Entry(entry.action,frozen));
        }
        if(updated!=null)catalog=updated;
    }
    private void clearPackagePresentation(){
        main.removeCallbacks(drainPackageReads);main.removeCallbacks(packageRowsRefresh);
        if(presentationWork!=null){presentationWork.cancel(true);presentationWork=null;}
        if(presentationWorker!=null){presentationWorker.shutdownNow();presentationWorker=null;}
        packagePresentation.clear();
    }

    private void applySelectedIconPack() {
        final String choice=IconPacks.selected(this);
        if(choice.equals(ManualData.current.iconKey)) return;
        if(iconTask!=null) iconTask.cancel(true);
        final Panel owner=panel;
        if(owner==null||!ManualData.interactive(this)) return;
        iconTask=foregroundWorker().submit(()->{
            IconPacks.Pack selectedPack=IconPacks.load(this,choice);
            main.post(()->{
                if(destroyed||panel!=owner||!ManualData.interactive(this)||!choice.equals(IconPacks.selected(this))) return;
                ManualData.Snapshot previous=ManualData.current;
                ManualData.current=new ManualData.Snapshot(previous.catalog,previous.contacts,choice,selectedPack);
                iconTask=null;
                adoptSnapshot();
                renderList();
            });
        });
    }

    private void refreshWindowFlags(){
        windowMiniatureReady=WindowControls.floating(this);
        windowPopupReady=WindowControls.popup(this);
        windowFloatingReady=windowMiniatureReady||windowPopupReady;
        windowSplitReady=WindowControls.splitSupported(this);
    }
    private void checkWindowControls(boolean explicit){
        if(explicit)refreshWindowFlags();
        if((explicit||!triedPixelProbe)&&NativeSplitRequest.compatible(this)){
            triedPixelProbe=true;
            NativeSplitRequest.probe(this,main,result->{
                if(destroyed)return;
                WindowControls.rememberPixel(result==NativeSplitRequest.APP_CHANGED);
                refreshWindowFlags();
                if(panel!=null&&list!=null&&list.getAdapter() instanceof Rows)
                    ((Rows)list.getAdapter()).notifyDataSetChanged();
            });
        }
        if(probingWindows||!WindowControls.canCheckSplit()
                ||!explicit&&(triedWindowProbe||WindowControls.splitProbe()>=0))return;
        probingWindows=true;
        triedWindowProbe=true;
        new Thread(()->{
            int result=-1;
            try(ShizukuRecents access=new ShizukuRecents(this,"windowprobe")){
                result=access.probeSplit(2100);
            }catch(InterruptedException canceled){Thread.currentThread().interrupt();}
            final int delivered=result;
            main.post(()->{
                probingWindows=false;
                if(destroyed)return;
                WindowControls.rememberSplit(delivered);
                refreshWindowFlags();
                if(panel!=null&&list!=null&&list.getAdapter() instanceof Rows)
                    ((Rows)list.getAdapter()).notifyDataSetChanged();
            });
        },"EdgeSwitch window capability").start();
    }

    private void refreshData(boolean full) {
        refreshData(full,false);
    }

    private void refreshData(boolean full, boolean fromKeyboard) {
        final Panel owner=panel;
        if(owner==null||!ManualData.interactive(this)) return;
        if(full&&!fromKeyboard)checkWindowControls(true);
        if(query!=null) {
            if(!full||refreshButton==null||!refreshButton.isEnabled()) return;
            cancelRefresh();
        }
        if(iconTask!=null) {iconTask.cancel(true);iconTask=null;}
        final int ticket=++generation;
        final int revision=ManualData.reserve();
        final CancellationSignal cancel=new CancellationSignal();
        refreshSignal=cancel;
        if(full&&refreshButton!=null) {refreshButton.setText(panel==null ? "Updating" : panel.refreshLabel(false));refreshButton.setEnabled(false);}
        if(owner.simple){owner.simpleRefresh.setText("…");owner.simpleRefresh.setEnabled(false);}
        query=foregroundWorker().submit(()->{
            ManualData.Snapshot snapshot=null;
            try {snapshot=ManualData.collect(getApplicationContext(),full,cancel);}
            catch(OperationCanceledException ignored) {return;}
            catch(RuntimeException ex) {Log.w("EdgeSwitch","Requested data refresh could not finish",ex);}
            final ManualData.Snapshot result=snapshot;
            main.post(()->{
                if(destroyed||panel!=owner||ticket!=generation||cancel.isCanceled()||!ManualData.interactive(this)) return;
                query=null;
                refreshSignal=null;
                if(refreshButton!=null) {refreshButton.setText(panel==null ? "Refresh" : panel.refreshLabel(true));refreshButton.setEnabled(true);}
                if(owner.simple){owner.simpleRefresh.setText("↻");owner.simpleRefresh.setEnabled(true);}
                if(result==null) {
                    if(!fromKeyboard) Toast.makeText(this,"Could not refresh. Tap Refresh to try again.",Toast.LENGTH_SHORT).show();
                    renderList();
                    return;
                }
                ManualData.commit(this,revision,result,full);
                if(full){
                    lastFullSearchRefresh=android.os.SystemClock.elapsedRealtime();
                    tagSnapshot=tags.snapshot();
                    clearDescriptionIndex();
                }
                adoptSnapshot();
                if(resultAvatars!=null)resultAvatars.clear();
                updateContactSearch();
                renderList();
                if(fromKeyboard) Log.d("EdgeSwitch","Search data refreshed for keyboard");
                if(full&&!fromKeyboard) Toast.makeText(this,result.contactIssue?
                        "Search index updated, but Android could not load contacts.":"EdgeSwitch search index updated",Toast.LENGTH_SHORT).show();
            });
        });
        renderList();
    }

    /** One narrow publisher query per open panel. No periodic work, model load or app wake after dismissal. */
    private void refreshRemotePublisherOnOpen() {
        final Panel owner=panel;
        if(owner==null||query!=null||!ManualData.interactive(this)||SemanticRefreshService.busy())return;
        ManualData.Snapshot previous=ManualData.current;
        if(previous.catalog==null)return;
        final int ticket=++generation,revision=ManualData.reserve();
        final CancellationSignal signal=new CancellationSignal();
        refreshSignal=signal;
        query=foregroundWorker().submit(()->{
            ManualData.Snapshot result=null;
            try{
                Catalog catalog=refreshRemotePublisherCatalog(getApplicationContext(),previous.catalog,signal);
                if(catalog!=null)result=new ManualData.Snapshot(catalog,previous.contacts,previous.iconKey,previous.icons,previous.contactIssue);
            }catch(OperationCanceledException ignored){return;}
            catch(RuntimeException unavailable){Log.d("EdgeSwitch","Optional remote publisher refresh unavailable");}
            final ManualData.Snapshot refreshed=result;
            main.post(()->{
                if(destroyed||panel!=owner||ticket!=generation||signal.isCanceled()||!ManualData.interactive(this))return;
                query=null;refreshSignal=null;
                if(refreshed==null)return;
                if(!ManualData.isCurrentRevision(revision))return;
                ManualData.commit(this,revision,refreshed);
                adoptSnapshot();if(resultAvatars!=null)resultAvatars.clear();renderList();
            });
        });
    }

    static Catalog refreshRemotePublisherCatalog(Context c,Catalog previous,CancellationSignal signal){
        if(previous==null)return null;
        Map<String,SearchAction> current=new java.util.LinkedHashMap<>();
        if(!PulseLinks.add(c,previous.labels.get(PulseLinks.PKG),current,signal))return null;
        signal.throwIfCanceled();
        Map<String,SearchAction> valid=ShortcutSearch.clean(c,current);
        List<Entry> rows=new ArrayList<>();
        Map<String,SearchAction> old=new HashMap<>();
        for(Entry row:previous.items){
            signal.throwIfCanceled();
            SearchAction a=row.action;
            if(a==null||a.savedPin||!PulseLinks.publishedId(a.packageName,a.shortcutId()))rows.add(row);
            else old.put(a.key,a);
        }
        // Identical provider results need no disk rewrite, sorting, adapter
        // invalidation or redraw. Keep exact route changes and thaw semantics.
        if(old.size()==valid.size()){
            boolean same=true;
            for(SearchAction a:valid.values()){
                SearchAction before=old.get(a.key);
                if(before==null||!TextUtils.equals(before.label,a.label)
                        ||!TextUtils.equals(before.owner,a.owner)
                        ||!TextUtils.equals(before.publisherSource,a.publisherSource)
                        ||!TextUtils.equals(before.detail,a.detail)
                        ||!TextUtils.equals(before.publisherIcon(),a.publisherIcon())
                        ||!sameRemoteIntent(before.publicIntent(),a.publicIntent())){same=false;break;}
            }
            if(same)return null;
        }
        SavedShortcuts.rememberDurable(c,valid);
        for(SearchAction action:valid.values())rows.add(new Entry(action,false));
        Collator collator=Collator.getInstance();
        rows.sort((a,b)->{int cmp=collator.compare(a.label,b.label);return cmp==0?a.key.compareTo(b.key):cmp;});
        return new Catalog(rows,previous.labels,previous.deepSettings,previous.appFeatures,false);
    }

    private static boolean sameRemoteIntent(Intent a,Intent b){
        return a==null?b==null:b!=null&&a.filterEquals(b);
    }

    private void refreshPublishedShortcuts() {
        final Panel owner=panel;
        if(owner==null||!ManualData.interactive(this))return;
        if(SemanticRefreshService.busy()){
            Toast.makeText(this,"Smart Semantic refresh is already refreshing app shortcuts.",Toast.LENGTH_SHORT).show();return;
        }
        cancelRefresh();
        final int ticket=++generation,revision=ManualData.reserve();
        final CancellationSignal signal=new CancellationSignal();
        refreshSignal=signal;
        owner.shortcutVisibility.setEnabled(false);
        ManualData.Snapshot previous=ManualData.current;
        query=foregroundWorker().submit(()->{
            ManualData.Snapshot result=null;
            try{result=ManualData.refreshShortcuts(getApplicationContext(),previous,signal);}
            catch(OperationCanceledException ignored){return;}
            catch(RuntimeException failure){Log.w("EdgeSwitch","Could not refresh app shortcuts",failure);}
            final ManualData.Snapshot refreshed=result;
            main.post(()->{
                if(destroyed||panel!=owner||ticket!=generation||signal.isCanceled()||!ManualData.interactive(this))return;
                query=null;refreshSignal=null;owner.shortcutVisibility.setEnabled(true);
                if(refreshed==null){Toast.makeText(this,"Could not refresh shortcuts. Try again.",Toast.LENGTH_SHORT).show();return;}
                if(!ManualData.isCurrentRevision(revision)){adoptSnapshot();renderList();return;}
                ManualData.commit(this,revision,refreshed);
                adoptSnapshot();if(resultAvatars!=null)resultAvatars.clear();renderList();
                Toast.makeText(this,"App shortcuts refreshed · "+shortcutCount(refreshed.catalog),Toast.LENGTH_SHORT).show();
            });
        });
    }

    static int shortcutCount(Catalog catalog){
        if(catalog==null)return 0;
        int n=0;for(Entry row:catalog.items)if(row.action!=null&&row.action.shortcutId()!=null)n++;
        return n;
    }

    /** Refresh only the shortcut entries, retaining settings, installed apps and other cached features.
     * No model load, app descriptions, graph or permission changes. */
    static Catalog refreshShortcutCatalog(Context context,Catalog previous,CancellationSignal cancel){
        if(previous==null)return buildCatalog(context,true,false,cancel);
        Map<ActivityInfo,String> sources=new java.util.LinkedHashMap<>();
        Map<String,String> owners=new java.util.LinkedHashMap<>();
        installedLauncherEntries(context,sources,owners);
        cancel.throwIfCanceled();
        List<SearchAction> fresh=ShortcutSearch.collect(context,sources,cancel,true);
        cancel.throwIfCanceled();
        List<Entry> rows=new ArrayList<>();
        for(Entry row:previous.items)if(row.action==null||row.action.shortcutId()==null)rows.add(row);
        Map<String,Boolean> frozen=new HashMap<>();
        for(SearchAction shortcut:fresh){
            cancel.throwIfCanceled();
            if(shortcut.shortcutId()==null)continue;
            rows.add(new Entry(shortcut,shortcut.shortcutId()!=null&&frozen.computeIfAbsent(shortcut.packageName,pkg->SearchAction.frozen(context,pkg))));
        }
        Collator collator=Collator.getInstance();
        rows.sort((a,b)->{int cmp=collator.compare(a.label,b.label);return cmp==0?a.key.compareTo(b.key):cmp;});
        return new Catalog(rows,previous.labels,previous.deepSettings,previous.appFeatures,false);
    }

    private void cancelRefresh() {
        ++generation;
        if(refreshSignal!=null) {refreshSignal.cancel();refreshSignal=null;}
        if(query!=null) {query.cancel(true);query=null;}
        if(iconTask!=null) {iconTask.cancel(true);iconTask=null;}
        if(panel!=null&&panel.shortcutVisibility!=null)panel.shortcutVisibility.setEnabled(true);
    }

    static final class Catalog {
        final List<Entry> items;
        final Map<String,String> labels;
        final Map<String,Entry> byKey;
        final List<SystemPages.Page> deepSettings;
        final List<SearchAction> appFeatures;
        final boolean searchIndexUpdated;
        Catalog(List<Entry> items,Map<String,String> labels,List<SystemPages.Page> deepSettings,
                List<SearchAction> appFeatures,boolean searchIndexUpdated){
            this.items=items;this.labels=labels;this.deepSettings=deepSettings;
            Map<String,Entry> keys=new HashMap<>();
            for(Entry entry:items)keys.putIfAbsent(entry.key,entry);
            this.byKey=java.util.Collections.unmodifiableMap(keys);
            this.appFeatures=appFeatures;this.searchIndexUpdated=searchIndexUpdated;
        }
    }

    static Catalog buildCatalog(Context context) { return buildCatalog(context,true); }

    static Catalog buildCatalog(Context context,boolean includeShortcuts) {
        return buildCatalog(context,includeShortcuts,false,new CancellationSignal());
    }

    static Catalog buildCatalog(Context context,boolean full,CancellationSignal cancel) {
        return buildCatalog(context,true,full,cancel);
    }

    private static Catalog buildCatalog(Context context,boolean includeShortcuts,boolean full,
                                        CancellationSignal cancel) {
    List<Entry> apps = new ArrayList<>();
    Map<String,String> labels = new java.util.LinkedHashMap<>();
    Map<ActivityInfo,String> shortcutSources = new java.util.LinkedHashMap<>();
    List<SystemPages.Page> deepSettings=java.util.Collections.emptyList();
    List<SearchAction> appFeatures=java.util.Collections.emptyList();
    boolean updated=false;
    try {
        apps.addAll(installedLauncherEntries(context,shortcutSources,labels));
        cancel.throwIfCanceled();
        Collator collator = Collator.getInstance();
        deepSettings=full?SystemPages.discover(context,cancel):SystemPages.cached(context);
        cancel.throwIfCanceled();
        appFeatures=full?AppFeatureSearch.collect(context,cancel):AppFeatureSearch.cached(context);
        cancel.throwIfCanceled();
        List<SystemPages.Page> pages=new ArrayList<>(deepSettings);
        pages.addAll(java.util.Arrays.asList(SystemPages.ALL));
        Map<String,String> existingSettingsKeys=new HashMap<>();
        for(SystemPages.Page page:SystemPages.ALL)
            existingSettingsKeys.putIfAbsent(SettingsEntryKey.sameDestination(page.title,page.parent),page.id);
        java.util.Set<String> pageIds=new java.util.HashSet<>();
        java.util.Set<String> pageNames=new java.util.HashSet<>();
        for (SystemPages.Page page : pages) {
            cancel.throwIfCanceled();
            String name=SettingsEntryKey.sameDestination(page.title,page.parent);
            String stable=existingSettingsKeys.getOrDefault(name,page.id);
            try {
                if(!pageIds.contains(stable)&&!pageNames.contains(name)&&SystemPages.resolve(context,page)!=null) {
                    pageIds.add(stable);
                    pageNames.add(name);
                    apps.add(new Entry(page,stable));
                }
            } catch (RuntimeException unavailable) {
                Log.i("EdgeSwitch","Skipping unavailable Settings route "+page.id);
            }
        }
        java.util.Set<String> seen = new java.util.HashSet<>();
        List<Entry> details = new ArrayList<>();
        List<SettingsSearch.AppPage> supportedAppPages = new ArrayList<>();
        for (SettingsSearch.AppPage appPage:SettingsSearch.AppPage.values()) {
            try { if (SystemPages.appSettings(context,context.getPackageName(),appPage)!=null) supportedAppPages.add(appPage); }
            catch (RuntimeException ignored) { /* Route not exposed by the device. */ }
        }
        for (Entry app : apps) if (app.name != null && seen.add(app.name.getPackageName()))
            for (SettingsSearch.AppPage appPage:supportedAppPages)
                details.add(new Entry(app.label,app.name.getPackageName(),appPage));
        apps.addAll(details);
        for(FreezerBulkAction action:FreezerBulkAction.values())
            apps.add(new Entry(SearchAction.freezer(context,action)));
        Map<String,Boolean> frozenShortcuts=new HashMap<>();
        List<SearchAction> actions=includeShortcuts?ShortcutSearch.collect(context,shortcutSources,cancel,full):
                SavedShortcuts.actions(context,labels);
        for(SearchAction action:actions) {
            cancel.throwIfCanceled();
            boolean frozen=action.shortcutId()!=null&&frozenShortcuts.computeIfAbsent(action.packageName,pkg->SearchAction.frozen(context,pkg));
            apps.add(new Entry(action,frozen));
        }
        for(SearchAction action:appFeatures) {
            cancel.throwIfCanceled();
            boolean frozen=frozenShortcuts.computeIfAbsent(action.packageName,pkg->SearchAction.frozen(context,pkg));
            apps.add(new Entry(action,frozen));
        }
        apps.sort((a,b) -> {
            int cmp = collator.compare(a.label,b.label);
            return cmp == 0 ? a.key.compareTo(b.key) : cmp;
        });
        updated=full;
    } catch (OperationCanceledException canceled) {throw canceled;}
    catch (RuntimeException ex) {
        Log.w("EdgeSwitch","Could not complete the search index",ex);
        if(full)throw ex; // keep the previous snapshot and disk index on failure
    }
        return new Catalog(apps,labels,deepSettings,appFeatures,updated);
    }

    private static List<Entry> installedLauncherEntries(Context context,
            Map<ActivityInfo,String> shortcutSources,Map<String,String> labels) {
        PackageManager pm = context.getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Map<String,Entry> unique = new HashMap<>();
        for (ResolveInfo match : pm.queryIntentActivities(launcher,AppLaunch.MATCH_INACTIVE|PackageManager.GET_META_DATA)) {
            if (Thread.currentThread().isInterrupted()) return new ArrayList<>();
            if (match.activityInfo == null || !match.activityInfo.exported
                    || context.getPackageName().equals(match.activityInfo.packageName)) continue;
            ComponentName name = new ComponentName(match.activityInfo.packageName,match.activityInfo.name);
            String label;
            try { label = String.valueOf(match.loadLabel(pm)); }
            catch (RuntimeException ignored) { label = match.activityInfo.packageName; }
            try {
                // List disabled applications, not individual launcher aliases disabled by apps.
                if (!AppLaunch.isLauncherComponentEnabled(pm,match.activityInfo)) continue;
                boolean disabled = AppLaunch.isDisabled(pm,match.activityInfo.applicationInfo);
                unique.put(name.flattenToString(),new Entry(name,label,disabled));
                if(shortcutSources!=null) shortcutSources.put(match.activityInfo,label);
                if(labels!=null && !disabled) labels.putIfAbsent(name.getPackageName(),label);
            } catch (IllegalArgumentException | SecurityException ignored) {
                // Package or activity changed during this snapshot; next query will refresh it.
            }
        }
        for(String pkg:DhizukuFreezer.owned(context)){
            ComponentName name=DhizukuFreezer.launcher(context,pkg);
            if(name!=null)unique.put(name.flattenToString(),new Entry(name,DhizukuFreezer.label(context,pkg),true));
        }
        List<Entry> apps = new ArrayList<>();
        Collator collator = Collator.getInstance();
        apps.addAll(unique.values());
        apps.sort((a,b) -> {
            int cmp = collator.compare(a.label,b.label);
            return cmp == 0 ? a.key.compareTo(b.key) : cmp;
        });
        return apps;
    }

    private boolean showingRecentDurations(){
        return panel!=null&&list!=null&&list.getVisibility()==View.VISIBLE&&selected==1
                &&searchKey.isEmpty()&&!inSplitPicker()&&filesPanel==null&&!hasViewer()
                &&ManualData.interactive(this);
    }

    private void hideRecentUsageAccess(){if(recentUsageAccess!=null)recentUsageAccess.setVisibility(View.GONE);}

    private void clearRecentDurations(){
        ++recentDurationEpoch;
        if(recentDurationTask!=null){recentDurationTask.cancel(true);recentDurationTask=null;}
        recentDurationRequest=java.util.Collections.emptyList();
        recentDurations=java.util.Collections.emptyMap();
    }

    private void syncRecentDurations(List<Entry> visible){
        boolean shown=showingRecentDurations(), allowed=shown&&AndroidUsageSnapshot.allowed(this);
        if(recentUsageAccess!=null)
            recentUsageAccess.setVisibility(shown&&!allowed&&!visible.isEmpty()?View.VISIBLE:View.GONE);
        if(!allowed){
            clearRecentDurations();
            return;
        }
        List<RecentSessionMatch.Launch> launches=new ArrayList<>();
        List<String> request=new ArrayList<>();
        long now=System.currentTimeMillis();
        for(Entry entry:visible){
            long at=RecentLaunchTime.parse(prefs.getString(RecentLaunchTime.key(entry.key),null));
            boolean app=entry.name!=null;
            if(!app&&(at<=0||at>now||at<now-RecentSessionDurations.LOOKBACK))continue;
            String pkg=app?entry.name.getPackageName():AppLaunch.recentTarget(prefs,entry.key);
            if(pkg==null&&entry.action!=null)pkg=entry.action.packageName;
            if(pkg==null||getPackageName().equals(pkg))continue;
            launches.add(new RecentSessionMatch.Launch(entry.key,pkg,at,app));
            request.add(entry.key+"\n"+pkg+"\n"+at);
        }
        if(request.equals(recentDurationRequest))return;
        clearRecentDurations();
        recentDurationRequest=request;
        if(launches.isEmpty())return;
        int epoch=recentDurationEpoch;
        recentDurationTask=foregroundWorker().submit(()->{
            Map<String,Long> durations=RecentSessionDurations.read(this,launches,now);
            main.post(()->{
                if(epoch!=recentDurationEpoch)return;
                recentDurationTask=null;
                if(!showingRecentDurations()||!AndroidUsageSnapshot.allowed(this)){clearRecentDurations();return;}
                if(!durations.equals(recentDurations)){
                    recentDurations=durations;
                    if(list.getAdapter() instanceof Rows)((Rows)list.getAdapter()).notifyDataSetChanged();
                }
            });
        });
    }

    private boolean liveTabsVisible(){
        return RecentTaskSnapshot.enabled(this)&&panel!=null&&list!=null&&list.getVisibility()==View.VISIBLE
                &&(searchKey.isEmpty()||panel.simple&&!smartSearch.running())&&!inSplitPicker()&&filesPanel==null&&!hasViewer()
                &&ManualData.interactive(this);
    }
    private boolean recentTaskListVisible(){
        return liveTabsVisible()&&(panel.simple||selected==1||selected==RUNNING_TAB);
    }

    private boolean runningSearchVisible(){
        return smartSearch.running()&&RecentTaskSnapshot.enabled(this)&&panel!=null&&list!=null
                &&catalog!=null&&!inSplitPicker()&&filesPanel==null&&!hasViewer()&&ManualData.interactive(this);
    }

    private void syncRunningTab(){
        if(runningTab==null)return;
        if(panel.simple&&!panel.horizontalSimple){runningEntries=java.util.Collections.emptyList();runningTab.setVisibility(View.GONE);return;}
        List<Entry> found=java.util.Collections.emptyList();
        boolean eligible=liveTabsVisible()&&RecentTaskSnapshot.allowed(this);
        if(eligible&&recentSnapshotKnown&&catalog!=null&&!recentTasks.isEmpty()){
            found=new ArrayList<>();
            Set<String> added=new HashSet<>();
            for(Entry entry:catalog){
                if(entry.name==null)continue;
                String pkg=entry.name.getPackageName();
                if(!HandleSwipe.listBackground(recentTasks.getOrDefault(pkg,RecentTaskState.NOT_RUNNING))
                        ||!added.add(pkg))continue;
                PanelPackageState.State state=presentationState(entry);
                if(state!=PanelPackageState.State.ABSENT&&!PanelPackageState.disabled(state,entry.disabled))found.add(entry);
            }
        }
        runningEntries=found;
        runningTab.setVisibility(found.isEmpty()?View.GONE:View.VISIBLE);
        // A temporary loss of running apps never discards the user's tab preference.
        if(selected==RUNNING_TAB&&found.isEmpty()&&searchKey.isEmpty()
                &&!inSplitPicker()&&filesPanel==null&&!hasViewer()){
            selected=1;
            restoreRunning=!recentSnapshotKnown&&prefs.getInt("tab",2)==RUNNING_TAB;
            updateContactSearch();
            panel.tabs.showTab(recentTab);
        }else if(restoreRunning&&eligible&&catalog!=null&&recentSnapshotKnown){
            restoreRunning=false;
            if(!found.isEmpty()){
                selected=RUNNING_TAB;
                panel.tabs.showTab(runningTab);
            }
        }
        panel.updateCompactHeader();
    }

    private void applyRunningSnapshot(){
        int previousTab=selected;
        List<Entry> previous=runningEntries;
        syncRunningTab();
        if(previousTab!=selected||(selected==RUNNING_TAB&&!previous.equals(runningEntries)))renderList();
        else if(list!=null&&list.getAdapter() instanceof Rows)((Rows)list.getAdapter()).updateRunningOrder();
    }
    private boolean closingBackgroundRecent;
    private volatile int dismissGeneration;
    private String taskPackage(Entry entry){
        return entry.name!=null?entry.name.getPackageName():AppLaunch.recentTarget(prefs,entry.key);
    }
    private int renderedSwipeCard(Panel owner,int position,View rendered){
        if(owner!=panel||owner.results!=list||owner.entrance!=null||list==null||!(rendered instanceof Row)
                ||!rendered.isAttachedToWindow()||!rendered.isShown()
                ||!(list.getAdapter() instanceof Rows))return PanelTabSwipePolicy.CARD_UNKNOWN;
        Rows entries=(Rows)list.getAdapter();
        Row row=(Row)rendered;
        if(position<0||position>=entries.getCount()||!TextUtils.equals(row.swipeEntryKey,entries.getItem(position).key))
            return PanelTabSwipePolicy.CARD_UNKNOWN;
        // Use exactly the displayed dot. Foreground, unsupported or protected
        // green cards cannot navigate even if the strict close eligibility fails.
        return row.running.getVisibility()==View.VISIBLE&&row.running.isShown()
                ?PanelTabSwipePolicy.CARD_GREEN:PanelTabSwipePolicy.CARD_PLAIN;
    }
    private String backgroundSwipeKey(int position){
        if(Build.VERSION.SDK_INT<35||closingBackgroundRecent||!recentTaskListVisible()||
                !recentSnapshotKnown||!RecentTaskSnapshot.allowed(this)||!(list.getAdapter() instanceof Rows))return null;
        Rows entries=(Rows)list.getAdapter();
        if(position<0||position>=entries.getCount()||entries.runningAt(position)!=RecentTaskState.IN_MEMORY)return null;
        Entry entry=entries.getItem(position);
        String pkg=taskPackage(entry);
        return RecentDismissPolicy.validPackage(pkg)?entry.key:null;
    }

    private void dismissBackgroundRecent(String key){
        if(Build.VERSION.SDK_INT<35||key==null||closingBackgroundRecent||!recentTaskListVisible()||!recentSnapshotKnown||
                !RecentTaskSnapshot.allowed(this)||!(list.getAdapter() instanceof Rows))return;
        Rows entries=(Rows)list.getAdapter();
        for(int i=0;i<entries.getCount();i++){
            Entry entry=entries.getItem(i);
            if(key.equals(entry.key)&&entries.runningAt(i)==RecentTaskState.IN_MEMORY){
                String pkg=taskPackage(entry);
                if(RecentDismissPolicy.validPackage(pkg))closeBackgroundTasks(java.util.Collections.singleton(pkg),false);
                return;
            }
        }
    }

    private Set<String> backgroundTargets(){
        Set<String> targets=new java.util.LinkedHashSet<>();
        if(catalog==null||!recentSnapshotKnown)return targets;
        for(Entry entry:catalog){
            if(entry.name==null)continue;
            String pkg=entry.name.getPackageName();
            if(RecentDismissPolicy.validPackage(pkg)&&
                    recentTasks.getOrDefault(pkg,RecentTaskState.NOT_RUNNING)==RecentTaskState.IN_MEMORY)
                targets.add(pkg);
        }
        return targets;
    }
    private void closeAllBackgroundApps(){
        if(Build.VERSION.SDK_INT<35||!liveTabsVisible()||closingBackgroundRecent||
                !recentSnapshotKnown||!RecentTaskSnapshot.allowed(this))return;
        Set<String> targets=backgroundTargets();
        if(!targets.isEmpty())closeBackgroundTasks(targets,true);
    }
    private boolean protectedCloseTarget(String pkg){
        try{
            android.content.pm.PackageInfo info=getPackageManager().getPackageInfo(pkg,AppLaunch.MATCH_INACTIVE);
            return info.applicationInfo==null||FreezerSystemTargets.protectedPackage(info.applicationInfo,
                    FreezerSystemTargets.apex(info),FreezerSystemTargets.active(this))
                    ||AppLaunch.isDisabled(getPackageManager(),info.applicationInfo)
                    ||DhizukuFreezer.owns(this,pkg)||FreezePause.active(this,pkg);
        }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){return true;}
    }
    private void closeBackgroundTasks(Set<String> targets,boolean bulk){
        if(closingBackgroundRecent||targets.isEmpty())return;
        closingBackgroundRecent=true;
        final int request=++dismissGeneration;
        Panel owner=panel;
        ShizukuRecents session=recentShizuku;
        updateRecentSummary();
        foregroundWorker().submit(()->{
            Set<String> removed=new HashSet<>();
            int skipped=0,failed=0;
            try{
                // Manual close is not Auto Freeze: never disable any package or clear its data.
                // For bulk close preserve active calls, media, windows and configured notification exceptions.
                android.media.AudioManager audio=getSystemService(android.media.AudioManager.class);
                boolean busy=bulk&&(audio==null||audio.isMusicActive()||audio.getMode()!=android.media.AudioManager.MODE_NORMAL
                        ||FreeformOverlayService.hasManaged(this));
                Set<String> notifications=java.util.Collections.emptySet();
                if(AutoFreeze.prefs(this).getBoolean(AutoFreeze.KEEP_NOTIFICATIONS,false)){
                    notifications=session==null?null:session.notificationPackages(1800);
                    if(notifications==null)notifications=LiveNotificationArchive.activePackages(this);
                    if(notifications==null&&RecentTaskSnapshot.rootAllowed(this))notifications=AutoFreeze.activeNotifications(
                            new String[]{"su","-c","exec /system/bin/cmd notification list"},android.os.Process.myUid()/100000);
                }
                for(String pkg:targets){
                    if(request!=dismissGeneration||Thread.currentThread().isInterrupted()||!ManualData.interactive(this))break;
                    if(busy||notifications==null||notifications.contains(pkg)||protectedCloseTarget(pkg)){skipped++;continue;}
                    int count=-1;
                    if(RecentTaskSnapshot.shizukuAllowed(this)){
                        if(session!=null)count=session.closeBackground(pkg,2400);
                        else try(ShizukuRecents one=new ShizukuRecents(this,"dismiss")){
                            count=one.closeBackground(pkg,3200);
                        }
                    }
                    if(count<0&&!Thread.currentThread().isInterrupted()&&request==dismissGeneration&&RecentTaskSnapshot.rootAllowed(this))
                        count=BackgroundTaskDismiss.closeWithRoot(this,pkg);
                    if(count>0)removed.add(pkg);else if(count==0)skipped++;else failed++;
                }
            }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
            final int protectedCount=skipped,errorCount=failed;
            main.post(()->{
                if(request!=dismissGeneration)return;
                closingBackgroundRecent=false;
                if(panel!=owner)return;
                if(!removed.isEmpty()){
                    java.util.Map<String,Integer> now=new HashMap<>(recentTasks);
                    for(String pkg:removed)now.remove(pkg);
                    recentTasks=now;
                    applyRunningSnapshot();
                    list.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM);
                }
                String message=bulk?("Closed "+removed.size()+" apps"+(protectedCount>0?" · "+protectedCount+" protected or no longer running":"")
                        +(errorCount>0?" · "+errorCount+" unavailable":"")):removed.isEmpty()?
                        (errorCount>0?"Couldn’t close the background task.":"App protected or no background task to close."):"";
                if(!message.isEmpty())Toast.makeText(this,message,Toast.LENGTH_SHORT).show();
                updateRecentSummary();
                if(recentTaskWork==null&&watchingRecentTasks){
                    main.removeCallbacks(recentTaskRefresh);
                    main.post(recentTaskRefresh);
                }
            });
        });
    }

    private void updateRecentSummary(){
        if(recentSummary==null)return;
        boolean show=recentTaskListVisible();
        if(closeAllApps!=null){
            boolean available=Build.VERSION.SDK_INT>=35&&liveTabsVisible()&&RecentTaskSnapshot.allowed(this);
            closeAllApps.setVisibility(available?View.VISIBLE:View.GONE);
            closeAllApps.setEnabled(available&&recentSnapshotKnown&&!closingBackgroundRecent&&!backgroundTargets().isEmpty());
            closeAllApps.setAlpha(closeAllApps.isEnabled()?1f:.55f);
            closeAllApps.setText(closingBackgroundRecent?"Closing…":"Close all apps");
        }
        recentSummary.setVisibility(show?View.VISIBLE:View.GONE);
        if(panel!=null)panel.syncRunningControlRow();
        if(!show)return;
        boolean allowed=RecentTaskSnapshot.allowed(this);
        boolean needsCheck=!allowed||(!recentSnapshotKnown&&!watchingRecentTasks);
        Rows rows=list.getAdapter() instanceof Rows?(Rows)list.getAdapter():null;
        int count=rows==null?0:rows.runningCount();
        boolean canSort=(selected==1||panel.simple&&!smartSearch.scoped())&&allowed&&recentSnapshotKnown&&rows!=null&&(count>0||panel.runningFirst);
        recentSummary.setOnClickListener(needsCheck?v->{
            Intent intent=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            closePanel();
        }:canSort?v->{
            panel.runningFirst=!panel.runningFirst;
            rows.updateRunningOrderNow();
            if(horizontalShelfVisible())panel.carousel.toStart();else list.setSelection(0);
            updateRecentSummary();
        }:null);
        recentSummary.setClickable(needsCheck||canSort);
        recentSummary.setFocusable(needsCheck||canSort);
        recentSummary.setTextColor(canSort&&panel.runningFirst?colors.accent:colors.sub);
        recentSummary.setContentDescription(null);
        if(!allowed){
            recentSummary.setText("Set up Live Recents with Shizuku · Open settings");
        }else if(!recentSnapshotKnown){
            recentSummary.setText(watchingRecentTasks?"Checking running apps…":"Running count unavailable · Open settings");
        }else if(rows!=null){
            String summary=count==1?"1 app running":count+" apps running";
            recentSummary.setText(canSort&&panel.runningFirst?summary+" · Running first":summary);
            if(canSort)recentSummary.setContentDescription(summary+(panel.runningFirst
                    ?", running first. Show normal timeline.":". Show running apps first."));
        }
    }
    private void syncRecentTasks(){
        boolean scopedRun=runningSearchVisible();
        if((!scopedRun&&!liveTabsVisible())||!RecentTaskSnapshot.allowed(this)){
            stopRecentTasks();updateRecentSummary();return;
        }
        if(scopedRun){
            // Replace periodic Live Recents refreshes with one foreground read on entering the scope.
            main.removeCallbacks(recentTaskRefresh);
            if(!runningSearchRequested){
                runningSearchRequested=true;
                if(recentTaskWork==null){watchingRecentTasks=true;main.post(recentTaskRefresh);}
            }
            updateRecentSummary();
            return;
        }
        if(!watchingRecentTasks){watchingRecentTasks=true;main.post(recentTaskRefresh);}
        updateRecentSummary();
    }
    private void refreshRecentTasks(){
        if((!liveTabsVisible()&&!runningSearchVisible())||!RecentTaskSnapshot.allowed(this)){stopRecentTasks();return;}
        if(closingBackgroundRecent){main.postDelayed(recentTaskRefresh,PanelRefreshPolicy.recentDelay(0));return;}
        // Binder/shell snapshots compete with an active fling. Retain the last
        // confirmed badges and refresh when the user has finished scrolling.
        if(list!=null&&list.interacting()){
            main.postDelayed(recentTaskRefresh,PanelRefreshPolicy.SCROLL_RETRY_MS);
            return;
        }
        final int epoch=recentTaskEpoch;
        if(recentShizuku==null&&RecentTaskSnapshot.shizukuAllowed(this))
            recentShizuku=new ShizukuRecents(this,"panel");
        final ShizukuRecents session=recentShizuku;
        recentTaskWork=foregroundWorker().submit(()->{
            java.util.Map<String,Integer> observed=RecentTaskSnapshot.read(this,session);
            main.post(()->{
                if(epoch!=recentTaskEpoch)return;
                recentTaskWork=null;
                boolean scopedRun=runningSearchVisible();
                if((!liveTabsVisible()&&!scopedRun)||!RecentTaskSnapshot.allowed(this)){stopRecentTasks();return;}
                boolean firstSnapshot=!recentSnapshotKnown;
                recentSnapshotKnown=observed!=null;
                java.util.Map<String,Integer> confirmed=observed==null?java.util.Collections.emptyMap():observed;
                boolean changed=!recentTasks.equals(confirmed);
                if(changed){
                    unchangedRecentReads=0;
                    recentTasks=confirmed;
                } else unchangedRecentReads=Math.min(4,unchangedRecentReads+1);
                if(scopedRun){
                    watchingRecentTasks=false;
                    renderList();
                    return;
                }
                if(changed||firstSnapshot)applyRunningSnapshot();
                // Slow down privileged snapshots when the visible Recents list stays unchanged.
                if(observed!=null)main.postDelayed(recentTaskRefresh,PanelRefreshPolicy.recentDelay(unchangedRecentReads));
                else {watchingRecentTasks=false;closeRecentShizuku();}
                updateRecentSummary();
            });
        });
    }
    private void closeRecentShizuku(){
        if(recentShizuku!=null){recentShizuku.close();recentShizuku=null;}
    }
    private void stopRecentTasks(){
        runningSearchRequested=false;
        unchangedRecentReads=0;
        closeRecentShizuku();
        if(recentSummary!=null)recentSummary.setVisibility(View.GONE);
        if(closeAllApps!=null)closeAllApps.setVisibility(View.GONE);
        if(panel!=null)panel.syncRunningControlRow();
        recentSnapshotKnown=false;
        if(!watchingRecentTasks&&recentTaskWork==null&&recentTasks.isEmpty())return;
        watchingRecentTasks=false;
        ++recentTaskEpoch;
        main.removeCallbacks(recentTaskRefresh);
        if(recentTaskWork!=null){recentTaskWork.cancel(true);recentTaskWork=null;}
        recentTasks=java.util.Collections.emptyMap();
        if(list!=null&&list.getAdapter() instanceof Rows)((Rows)list.getAdapter()).updateRunningOrder();
    }

    private void clearSemanticSearch(){
        if(semanticSession!=null){semanticSession.close();semanticSession=null;}
        semanticQuery="";semanticResults=java.util.Collections.emptyList();semanticOnly=java.util.Collections.emptySet();
    }
    private void clearDescriptionIndex(){
        clearSemanticSearch();
        ++descriptionEpoch;
        if(descriptionTask!=null){descriptionTask.cancel(true);descriptionTask=null;}
        descriptionIndex=null;
    }

    private void loadDescriptionIndex(){
        if(descriptionIndex!=null||descriptionTask!=null||panel==null||!ManualData.interactive(this))return;
        final int epoch=++descriptionEpoch;
        final Panel owner=panel;
        descriptionTask=foregroundWorker().submit(()->{
            java.util.Map<String,String> entries=AppDescriptions.get(this).searchIndex();
            main.post(()->{
                if(epoch!=descriptionEpoch||owner!=panel||!ManualData.interactive(this))return;
                descriptionTask=null;
                descriptionIndex=entries;
                if(!searchKey.isEmpty()&&!inSplitPicker())renderList();
            });
        });
    }

    private void submitPanelSearch(){
        if(panel==null||search==null)return;
        // Submit the same ranked adapter the current result surface displays.
        // A horizontal strip always binds the adapter in forward order, even
        // when the user's vertical-panel preference is bottom-up. Reversing
        // again from that preference opened the LAST matching app in Horizontal.
        Rows rows=list!=null&&list.getAdapter() instanceof Rows?(Rows)list.getAdapter():null;
        if(rows!=null&&(!TextUtils.equals(rows.scopeQuery,searchKey)||rows.pickingSplit!=inSplitPicker()))return;
        if(inSplitPicker()){
            if(!searchKey.isEmpty()&&!splitLaunching&&rows!=null)
                for(int i=0;i<rows.getCount();i++){
                    Entry e=rows.getItem(rows.reversed?rows.getCount()-1-i:i);
                    if(splitBlock(e)==null){pickSplitApp(e);break;}
                }
            return;
        }
        if(SavedWebMatch.firstLetter(searchKey)&&archiveQuery!=null)return;
        int index=SearchSubmit.resultIndex(searchKey,rows==null?0:rows.getCount());
        if(index>=0)open(rows.getItem(rows.reversed?rows.getCount()-1-index:index));
        else if(webEligible(0))openWeb(WebSearchPolicy.query(search.getText()));
        else if(!searchKey.isEmpty()&&(archiveQuery==null&&catalog!=null
                ||!prefs.getBoolean(WebSearch.ENABLED,false))){
            rememberPhoneSearch();
            Toast.makeText(this,"No matching apps or settings.",Toast.LENGTH_SHORT).show();
        }
    }

    private void rememberPhoneSearch(){
        if(search!=null&&!searchKey.isEmpty()&&!smartSearch.scoped()&&!inSplitPicker()&&filesPanel==null&&!hasViewer())
            SearchArchive.save(this,null,search.getText(),System.currentTimeMillis());
    }

    private void clearArchiveLookup(){
        if(archiveQuery!=null){archiveQuery.cancel();archiveQuery=null;}
        archiveKey="";
        archiveMatches=java.util.Collections.emptyList();
    }

    private void syncArchiveLookup(){
        if(!SearchArchive.any(this)||searchKey.isEmpty()||smartSearch.scoped()||searchKey.startsWith("tag ")
                ||inSplitPicker()||filesPanel!=null||hasViewer()){
            clearArchiveLookup();return;
        }
        if(catalog==null||query!=null||archiveKey.equals(searchKey))return;
        clearArchiveLookup();
        archiveKey=searchKey;
        final String key=searchKey;
        final Panel owner=panel;
        android.os.CancellationSignal signal=new android.os.CancellationSignal();
        archiveQuery=signal;
        foregroundWorker().submit(()->{
            List<SearchArchive.Item> hits=SearchArchive.match(this,key,signal);
            main.post(()->{
                if(archiveQuery!=signal||panel!=owner||!key.equals(searchKey))return;
                archiveQuery=null;
                archiveMatches=hits;
                renderList();
            });
        });
    }

    private boolean webEligible(int localCount){
        return panel!=null&&search!=null&&catalog!=null&&query==null&&archiveQuery==null&&localCount==0
                &&!inSplitPicker()&&filesPanel==null&&!hasViewer()&&(panel.actions==null||panel.actions.getVisibility()!=View.VISIBLE)
                &&prefs.getBoolean(WebSearch.ENABLED,false)&&!searchKey.isEmpty()&&!smartSearch.scoped()
                &&!WebSearchPolicy.query(search.getText()).isEmpty();
    }

    private void clearWebFallback(){
        if(webDebounce!=null){main.removeCallbacks(webDebounce);webDebounce=null;}
        if(webFetch!=null){webFetch.cancel(true);webFetch=null;}
        ++webEpoch;
        webQuery="";
        webEngine=null;
        if(webPane!=null)webPane.setVisibility(View.GONE);
        if(webRows!=null)webRows.removeAllViews();
    }

    private void syncWebFallback(int localCount){
        if(!webEligible(localCount)){
            clearWebFallback();
            if(list!=null&&!inSplitPicker()&&filesPanel==null&&!hasViewer())setResultsVisibility(View.VISIBLE);
            return;
        }
        String raw=WebSearchPolicy.query(search.getText());
        WebSearchPolicy.Engine engine=WebSearch.engine(prefs);
        boolean suggest=WebSearchPolicy.shouldSuggest(true,prefs.getBoolean(WebSearch.SUGGEST_ENABLED,false),
                panel.hasWindowFocus(),true,localCount,raw);
        setResultsVisibility(View.GONE);
        webPane.setVisibility(View.VISIBLE);
        if(raw.equals(webQuery)&&engine==webEngine&&suggest==webSuggest)return;
        clearWebFallback();
        webQuery=raw;
        webEngine=engine;
        webSuggest=suggest;
        webPane.setVisibility(View.VISIBLE);
        TextView submit=PanelButtonSize.action(windowContext,"Search "+engine.label,false,colors);
        submit.setOnClickListener(v->openWeb(raw));
        final boolean reversed=bottomUpSearch();
        webPane.setFillViewport(reversed);
        webRows.setGravity(reversed?Gravity.BOTTOM:Gravity.TOP);
        Ui.place(windowContext,webRows,submit,3);
        if(!suggest)return;
        int epoch=webEpoch;
        webDebounce=()->{
            webDebounce=null;
            if(epoch!=webEpoch||!webEligible(list==null?0:list.getCount())||!panel.hasWindowFocus())return;
            if(webWorker==null)webWorker=Executors.newSingleThreadExecutor(r->new Thread(r,"EdgeSwitch web suggestions"));
            webFetch=webWorker.submit(()->{
                List<String> choices=WebSearch.suggestions(engine,raw);
                main.post(()->{
                    if(epoch!=webEpoch||!webEligible(list==null?0:list.getCount())||!panel.hasWindowFocus())return;
                    webFetch=null;
                    for(String choice:choices){
                        TextView button=PanelButtonSize.action(windowContext,choice,false,colors);
                        button.setMaxLines(2);
                        button.setOnClickListener(v->openWeb(choice));
                        if(reversed){
                            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
                            p.topMargin=dp(3);
                            webRows.addView(button,0,p);
                        }else Ui.place(windowContext,webRows,button,3);
                    }
                    if(reversed)webPane.post(()->{
                        if(epoch==webEpoch&&webPane!=null)webPane.scrollTo(0,webRows.getHeight());
                    });
                });
            });
        };
        main.postDelayed(webDebounce,400);
    }

    private void openWeb(String raw){
        if(!webEligible(list==null?0:list.getCount()))return;
        launchWebSearch(WebSearch.engine(prefs),raw);
    }

    private void editSavedWeb(Entry item){
        if(panel==null||search==null||item.web==null||inSplitPicker())return;
        if(item.archived?!SearchArchive.enabled(this,true):!WebRecents.enabled(this))return;
        search.setText(item.web.query);
        search.setSelection(search.length());
        panel.openKeyboardOnce(search);
    }

    private void launchWebSearch(WebSearchPolicy.Engine engine,String raw){
        WebSearch.LaunchResult result=WebSearch.launch(this,engine,raw,prefs.getBoolean(WebSearch.ACCOUNT_SESSION,false));
        if(result==WebSearch.LaunchResult.OPENED){
            WebRecents.remember(this,engine,raw,System.currentTimeMillis());
            closePanel();
            return;
        }
        if(result==WebSearch.LaunchResult.CHOOSER_SHOWN||result==WebSearch.LaunchResult.ENABLING_BROWSER){closePanel();return;}
        if(result==WebSearch.LaunchResult.PRIVATE_BROWSER_UNAVAILABLE) {
            Toast.makeText(this,"No compatible private browser. Turn on browser account use in Web search settings, or use a compatible browser.",Toast.LENGTH_LONG).show();
        } else if(result==WebSearch.LaunchResult.NO_BROWSER) {
            Toast.makeText(this,"No browser is available to open web results.",Toast.LENGTH_SHORT).show();
        }
    }

    private boolean bottomUpSearch(){
        return panel!=null&&panel.bottomUp&&!searchKey.isEmpty();
    }

    private Entry notificationPreviewEntry;
    private LinearLayout notificationPreviewBody;
    private final java.util.function.Consumer<String> onAvatarChanged=key->{
        if(resultAvatars!=null&&resultAvatars.invalidate(key)&&list!=null&&list.getAdapter() instanceof Rows)
            ((Rows)list.getAdapter()).notifyDataSetChanged();
    };
    private final Runnable refreshNotificationBadges=this::updateNotificationBadges;
    private final SharedPreferences.OnSharedPreferenceChangeListener appLockChanged=(p,key)->{
        if(resultAvatars!=null)resultAvatars.clear();
        if(notificationPreviewEntry!=null)renderNotificationPreview();
        if(panel!=null&&list!=null&&list.getAdapter() instanceof Rows)
            ((Rows)list.getAdapter()).notifyDataSetChanged();
    };
    private final Runnable onPanelNotificationsChanged=()->{
        main.removeCallbacks(refreshNotificationBadges);
        if(panel!=null)main.postDelayed(refreshNotificationBadges,220);
    };

    private void updateNotificationBadges(){
        if(panel==null||list==null||!(list.getAdapter() instanceof Rows))return;
        Rows rows=(Rows)list.getAdapter();
        rows.readNotificationBadges();
        // Update just the visible badges: do not resort the list, lose focus, or reset the scroll.
        if(horizontalShelfVisible()){
            rows.notifyDataSetChanged();
            if(notificationPreviewEntry!=null)renderNotificationPreview();
            return;
        }
        int first=list.getFirstVisiblePosition();
        for(int i=0;i<list.getChildCount()&&first+i<rows.getCount();i++){
            View v=list.getChildAt(i);
            if(v instanceof Row)rows.bindNotificationBadge((Row)v,rows.getItem(first+i));
        }
        if(notificationPreviewEntry!=null)renderNotificationPreview();
    }

    private int notificationCount(Entry entry){
        return list!=null&&list.getAdapter() instanceof Rows
                ?((Rows)list.getAdapter()).notificationCount(entry):0;
    }

    private void showNotificationPreview(Entry app){
        if(app.name==null||!PanelNotifications.readable(this)||!startItemMenu(app))return;
        explanationHeading("Active notifications");
        notificationPreviewEntry=app;
        notificationPreviewBody=new LinearLayout(windowContext);
        notificationPreviewBody.setOrientation(LinearLayout.VERTICAL);
        itemMenu.addView(notificationPreviewBody);
        renderNotificationPreview();
        menuButton("Back to app actions",()->showItemMenu(app),true);
        menuButton("Done",this::dismissItemMenu,true);
    }

    private void renderNotificationPreview(){
        if(notificationPreviewBody==null||notificationPreviewEntry==null)return;
        notificationPreviewBody.removeAllViews();
        if(!PanelNotifications.readable(this)){
            dismissItemMenu();
            return;
        }
        if(AppLockController.suppressNotification(this,notificationPreviewEntry.name.getPackageName())){
            Ui.place(windowContext,notificationPreviewBody,Ui.label(windowContext,
                    "Notification content hidden by App Lock.",14,colors.sub),4);
            return;
        }
        List<PanelNotifications.Preview> previews=PanelNotifications.previews(this,
                notificationPreviewEntry.name.getPackageName());
        if(previews.isEmpty()){
            Ui.place(windowContext,notificationPreviewBody,Ui.label(windowContext,
                    "No active notifications.",14,colors.sub),4);
            return;
        }
        for(PanelNotifications.Preview preview:previews){
            String when=android.text.format.DateUtils.getRelativeTimeSpanString(
                    preview.at,System.currentTimeMillis(),android.text.format.DateUtils.MINUTE_IN_MILLIS).toString();
            TextView time=Ui.label(windowContext,when,12,colors.sub);
            Ui.place(windowContext,notificationPreviewBody,time,8);
            if(!preview.title.isEmpty()){
                TextView title=Ui.label(windowContext,preview.title,15,colors.text);
                Ui.emphasize(title);
                Ui.place(windowContext,notificationPreviewBody,title,2);
            }
            if(!preview.body.isEmpty()||preview.title.isEmpty())
                Ui.place(windowContext,notificationPreviewBody,Ui.label(windowContext,
                        preview.body.isEmpty()?"Preview text unavailable":preview.body,14,colors.sub),2);
        }
    }

    private boolean horizontalShelfVisible(){
        return panel!=null&&panel.horizontalSimple&&panel.carousel!=null&&panel.carousel.getVisibility()==View.VISIBLE;
    }
    private void setResultsVisibility(int visibility){
        if(list==null)return;
        list.setVisibility(visibility);
        Panel frame=panel;
        if(frame==null||!frame.horizontalSimple||frame.carousel==null)return;
        frame.results.setVisibility(visibility);
        boolean show=visibility==View.VISIBLE&&!inSplitPicker()&&filesPanel==null&&!hasViewer();
        boolean was=frame.carousel.getVisibility()==View.VISIBLE;
        if(show==was)return;
        FrameLayout.LayoutParams dimensions=new FrameLayout.LayoutParams(show?1:-1,show?1:-1);
        list.setLayoutParams(dimensions);
        list.setAlpha(show?0f:1f);
        list.setFocusable(!show);
        list.setImportantForAccessibility(show?View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS:View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        frame.carousel.setVisibility(show?View.VISIBLE:View.GONE);
        if(!show){frame.carousel.reset(null,null,false);frame.carouselRows=null;}
        else if(list.getAdapter() instanceof Rows)bindHorizontalRows((Rows)list.getAdapter());
    }
    private void bindHorizontalRows(Rows adapter){
        Panel owner=panel;if(owner==null||!horizontalShelfVisible()||owner.carouselRows==adapter)return;
        owner.carouselRows=adapter;
        owner.carousel.reset(adapter,new HorizontalSimpleStrip.Host(){
            public String key(int position){return adapter.getItem(position).key;}
            public void click(int position){if(panel==owner&&owner.carouselRows==adapter&&position<adapter.getCount())open(adapter.getItem(position));}
            public boolean hold(int position){
                if(panel!=owner||owner.carouselRows!=adapter||position>=adapter.getCount())return false;
                Entry entry=adapter.getItem(position);
                if(!inSplitPicker()&&entry.web==null&&!entry.phoneHistory)showItemMenu(entry);
                return true;
            }
        },false);
    }
    private void whenRowsSettled(RecentSwipeList owner,Object key,Runnable action){
        if(list==owner&&horizontalShelfVisible())panel.carousel.whenSettled(key,action);
        else owner.whenSettled(key,action);
    }

    private static final Object REPLACE_PANEL_ROWS=new Object();
    private void setPanelRows(Rows rows){
        if(PanelNotifications.enabled(this)){
            PanelNotifications.observe(onPanelNotificationsChanged);
            PanelNotifications.observeAvatars(onAvatarChanged);
            rows.readNotificationBadges();
        }
        final RecentSwipeList owner=list;
        if(panel!=null&&panel.horizontalSimple&&filesPanel==null&&!hasViewer())setResultsVisibility(View.VISIBLE);
        Rows old=owner.getAdapter() instanceof Rows?(Rows)owner.getAdapter():null;
        if(old!=null&&old.sameScope(rows)){
            // Background refreshes must not reset a scrolling ListView or
            // change its variable-height children midway through a fling.
            whenRowsSettled(owner,REPLACE_PANEL_ROWS,()->{
                if(list!=owner||owner.getAdapter()!=old)return;
                old.replaceFrom(rows);
                updateRecentSummary();
            });
            return;
        }
        owner.discardDeferred();
        owner.setStackFromBottom(rows.reversed);
        owner.setAdapter(rows);
        if(horizontalShelfVisible())bindHorizontalRows(rows);
        // Scope changes discard the old ListView's deferred callbacks. Its
        // outstanding advisory package tickets still belong to this panel,
        // even if every replacement row refers to an already-queued package.
        if(presentationWork==null&&packagePresentation.hasUnsubmitted()){
            main.removeCallbacks(drainPackageReads);main.post(drainPackageReads);
        }
        if(rows.reversed&&rows.getCount()>0)
            owner.setSelection(panel.simple&&panel.runningFirst&&!smartSearch.scoped()?0:rows.getCount()-1);
    }

    private boolean profileAffectsSelection(){
        return panel!=null&&searchKey.isEmpty()&&selected>=0&&selected<=2
                &&!inSplitPicker()&&filesPanel==null&&!hasViewer();
    }

    private void onBluetoothPanelProfileChanged(){
        if(profileAffectsSelection())renderList();
    }

    // Use the already-indexed publisher shortcut identities, even for frozen apps.
    // Never query every package on binding a row or manufacture a shortcut intent.
    private List<Entry> quickCatalog;
    private Map<String,List<SearchAction>> quickGroups=java.util.Collections.emptyMap();
    private boolean availablePanelAction(SearchAction action){
        return action==null||action.contact||action.shortcutId()==null
                ||!SavedShortcuts.suppressed(this,action);
    }
    private boolean showPanelAction(SearchAction action){
        // The display preference hides shortcuts on the unfiltered shelf only.
        // Search keeps exact publisher routes, subject to normal validation.
        return availablePanelAction(action)&&(action==null||action.contact||action.shortcutId()==null
                ||!searchKey.isEmpty()||selected==1||PanelPreferences.showAppShortcuts(prefs));
    }
    private Map<String,List<SearchAction>> shortcutGroups(){
        if(!PanelPreferences.showAppShortcuts(prefs))return java.util.Collections.emptyMap();
        if(catalog==quickCatalog)return quickGroups;
        quickCatalog=catalog;
        if(catalog==null){quickGroups=java.util.Collections.emptyMap();return quickGroups;}
        Map<String,List<SearchAction>> groups=new java.util.LinkedHashMap<>();
        java.util.Set<String> unique=new java.util.HashSet<>(),labels=new java.util.HashSet<>();
        for(Entry row:catalog){
            SearchAction action=row.action;
            if(action==null||action.contact||action.shortcutId()==null||!availablePanelAction(action)||!unique.add(action.key)
                    ||(!PulseLinks.remote(action.packageName,action.shortcutId())&&(ShortcutMenuPolicy.sameName(action.label,action.owner)
                    ||!labels.add(ShortcutMenuPolicy.group(action.packageName,action.label)))))continue;
            List<SearchAction> shortcuts=groups.computeIfAbsent(action.packageName,k->new ArrayList<>());
            shortcuts.add(action);
        }
        List<SearchAction> remotes=groups.get(PulseLinks.PKG);
        if(remotes!=null)remotes.sort((a,b)->Boolean.compare(PulseLinks.remote(b.packageName,b.shortcutId()),PulseLinks.remote(a.packageName,a.shortcutId())));
        quickGroups=groups;
        return groups;
    }
    private void clearQuickGroups(){
        quickCatalog=null;quickGroups=java.util.Collections.emptyMap();
    }

    private String recentOrderRaw;
    private List<String> cachedRecentOrder=java.util.Collections.emptyList();
    private List<Entry> indexedCatalog;
    private Map<String,Entry> catalogByKey=java.util.Collections.emptyMap();
    private List<String> recentOrder(){
        String raw=prefs.getString("recent","");
        if(!TextUtils.equals(raw,recentOrderRaw)){
            recentOrderRaw=raw;cachedRecentOrder=AppOrder.decode(raw);
        }
        return cachedRecentOrder;
    }
    private Map<String,Entry> currentCatalogKeys(){
        if(indexedCatalog!=catalog){
            indexedCatalog=catalog;
            Catalog snapshot=ManualData.current.catalog;
            if(snapshot!=null&&snapshot.items==catalog)catalogByKey=snapshot.byKey;
            else{
                Map<String,Entry> keys=new HashMap<>();
                if(catalog!=null)for(Entry row:catalog)keys.putIfAbsent(row.key,row);
                catalogByKey=keys;
            }
        }
        return catalogByKey;
    }
    private void clearPanelReadCaches(){
        cancelPanelIcons(true);
        recentOrderRaw=null;cachedRecentOrder=java.util.Collections.emptyList();
        indexedCatalog=null;catalogByKey=java.util.Collections.emptyMap();
        WebRecents.releaseReadCache();
    }

    /** Exact recent identities, shared by all three presentations. Never fold a
     * settings, contact or publisher action into its destination app. */
    private List<Entry> recentRows(){
        List<String> order=recentOrder();
        Map<String,Entry> byKey=currentCatalogKeys();
        Map<String,Entry> contactRows=new HashMap<>();
        if(ContactSearch.allowed(this))for(ContactSearch.Result row:ManualData.current.contacts.recent(order))
            contactRows.put(row.action.key,new Entry(row.action));
        List<Entry> visible=new ArrayList<>();
        Set<String> seen=new java.util.HashSet<>();
        int limit=AppLaunch.recentLimit(prefs);
        for(String key:order){
            Entry row=contactRows.get(key);
            if(row==null)row=byKey.get(key);
            // A current valid catalog route is preferred over the transient
            // publisher cache. Suppressed shortcuts must not come back here.
            if(row==null&&publisherRecents.containsKey(key))row=new Entry(publisherRecents.get(key));
            if(row!=null&&availablePanelAction(row.action)&&seen.add(key)){
                if(row.action!=null&&row.action.bulkAction()==FreezerBulkAction.UNDO&&!FreezeControls.undoEnabled(this))continue;
                visible.add(row);
            }
            if(visible.size()>=limit)break;
        }
        // The newest 'limit' web rows are enough: older web rows cannot
        // survive the final stable merge at this display limit.
        for(WebRecents.Item item:WebRecents.newest(this,limit)){
            Entry row=new Entry(item);
            if(seen.add(row.key))visible.add(row);
        }
        // Stable sort preserves saved order for equal or unknown timestamps.
        if(visible.size()>1){
            Map<Entry,Long> times=new HashMap<>();
            for(Entry row:visible)times.put(row,recentStamp(row));
            visible.sort((a,b)->Long.compare(times.get(b),times.get(a)));
        }
        if(visible.size()>limit)visible.subList(limit,visible.size()).clear();
        return visible;
    }

    private Set<String> simpleRecentKeys=java.util.Collections.emptySet();
    private void renderSimple(){
        clearSemanticSearch();
        panel.panelProfile.setVisibility(View.GONE);
        panel.pinnedTools.setVisibility(View.GONE);
        panel.updateCompactVisibility();
        panel.pinUndo.setAvailable(true);
        updatePanelBackButton();
        clearArchiveLookup();clearWebFallback();
        selected=1;pinnedFolderId=null;
        List<String> pins=AppOrder.decode(prefs.getString("pins",""));
        List<Entry> visible=recentRows();
        List<Entry> actualRecents=new ArrayList<>(visible);
        simpleRecentKeys=new java.util.HashSet<>();
        for(Entry row:actualRecents)simpleRecentKeys.add(row.key);
        if(catalog!=null){
            // Keep Simple's useful pinned and app shelves around the same
            // recents used by Full and Compact. No recent result is replaced by
            // the owning app. An app can still have its ordinary launcher card.
            Set<String> seen=new java.util.HashSet<>();
            for(Entry row:visible)if(row.name!=null)seen.add(row.name.getPackageName());
            Map<String,Integer> priority=new HashMap<>();
            int order=0;
            for(String pin:pins){
                String pkg=priorityPackage(pin);
                if(pkg!=null&&!priority.containsKey(pkg))priority.put(pkg,order++);
            }
            List<Entry> shelf=new ArrayList<>();
            for(Entry e:catalog){
                if(e.name!=null&&seen.add(e.name.getPackageName()))shelf.add(e);
            }
            Collator names=Collator.getInstance();
            shelf.sort((a,b)->{
                int prioritized=Integer.compare(priority.getOrDefault(a.name.getPackageName(),Integer.MAX_VALUE),
                        priority.getOrDefault(b.name.getPackageName(),Integer.MAX_VALUE));
                return prioritized!=0?prioritized:names.compare(displayName(a),displayName(b));
            });
            // Retain the established pinned-app prefix; the actual
            // recent rows retain chronology after that prefix.
            int prefix=0;
            while(prefix<shelf.size()&&priority.containsKey(shelf.get(prefix).name.getPackageName()))prefix++;
            visible.addAll(0,shelf.subList(0,prefix));
            shelf.subList(0,prefix).clear();
            visible.addAll(shelf);
        }
        setResultsVisibility(View.VISIBLE);
        empty.setVisibility(visible.isEmpty()?View.VISIBLE:View.GONE);
        empty.setText(catalog==null?"Loading apps…":"No apps found. Tap Refresh.");
        // Duration lookup for actual recents only, not arbitrary shelf apps.
        syncRecentDurations(actualRecents);
        // Do not crowd the narrow Simple panel with an extra permission
        // prompt. When already authorized, recent durations still appear.
        hideRecentUsageAccess();
        setPanelRows(new Rows(visible,pins,false));
        syncRecentTasks();
        if(panelAppearanceDirty&&!hasPanelSubpage()){
            main.removeCallbacks(applyPanelAppearance);main.post(applyPanelAppearance);
        }
    }
    private String priorityPackage(String key){
        ComponentName component=ComponentName.unflattenFromString(key);
        if(component!=null)return component.getPackageName();
        return AppLaunch.recentTarget(prefs,key);
    }

    private void renderList() {
        if (panel == null) return;
        // Simple uses the same recents and search catalog, with its app shelf after
        // recents when the query is empty.
        if(panel.simple&&!panel.horizontalSimple&&searchKey.isEmpty()&&!inSplitPicker()&&filesPanel==null&&!hasViewer()){renderSimple();return;}
        panel.panelProfile.setVisibility(View.GONE);
        boolean folderScope=!panel.compact&&selected==0&&searchKey.isEmpty()&&!inSplitPicker()
                &&filesPanel==null&&!hasViewer();
        if(!folderScope)pinnedFolderId=null;
        PinnedFolders.Folder folder=pinnedFolderId==null?null:readPinnedFolders().folders.get(pinnedFolderId);
        if(folder==null)pinnedFolderId=null;
        panel.pinnedTools.setVisibility(folderScope?View.VISIBLE:View.GONE);
        if(folderScope) panel.pinnedFolders.setText(folder==null?"Pinned folders":folder.title+" · Manage folder");
        updatePanelBackButton();
        syncArchiveLookup();
        panel.updateCompactVisibility();
        syncRunningTab();
        panel.pinUndo.setAvailable(!inSplitPicker()&&filesPanel==null&&!hasViewer());
        if (inSplitPicker()) { clearSemanticSearch();clearWebFallback();hideRecentUsageAccess();clearRecentDurations();stopRecentTasks();renderSplit(); return; }
        TextView[] tabs = {pinnedTab,recentTab,allTab,disabledTab,settingsTab,filesTab,pairsTab,runningTab};
        for (int i = 0; i < tabs.length; i++) {
            boolean active = filesPanel!=null ? i==5 : searchKey.isEmpty() && i == selected;
            TextView tab = tabs[i];
            if (tab.getTag() != null && tab.isSelected() == active) continue;
            tab.setTag(Boolean.TRUE);
            tab.setSelected(active);
            tab.setTextColor(active ? colors.onAccent : colors.text);
            Ui.ripple(tab,active ? Ui.shape(windowContext,colors.accent,panelAppearance.radius(23))
                    : panelAppearance.style==0
                    ? Ui.segmented(windowContext,colors.surface,23,8,i==0,i==6)
                    : Ui.styled(windowContext,colors.surface,panelAppearance.radius(23),colors.outline,panelAppearance.style),
                    active ? colors.onAccent : colors.text);
            tab.setPadding(dp(12),dp(5),dp(12),dp(5));
        }
        if(filesPanel!=null||hasViewer()){clearSemanticSearch();clearWebFallback();hideRecentUsageAccess();clearRecentDurations();stopRecentTasks();return;}
        List<String> pins = AppOrder.decode(prefs.getString("pins",""));
        List<Entry> visible = new ArrayList<>();
        SavedShortcuts.Suppression suppression=searchKey.isEmpty()?null:new SavedShortcuts.Suppression(this);
        semanticOnly=java.util.Collections.emptySet();
        SemanticModels semanticFiles=new SemanticModels(this);
        String semanticTerm=smartSearch.term;
        boolean semanticTagOnly=semanticTerm.startsWith("tag ");
        if(semanticTagOnly)semanticTerm=semanticTerm.substring(4);
        boolean meaningQuery=semanticTerm.length()>=3;
        boolean semanticApps=meaningQuery&&!smartSearch.scoped()&&!semanticTagOnly&&semanticFiles.usable(this);
        boolean semanticFeatures=meaningQuery&&(!smartSearch.scoped()||smartSearch.mode==SmartSearchScope.Mode.SETTINGS)
                &&!semanticTagOnly&&semanticFiles.featuresUsable(this);
        boolean semanticTags=meaningQuery&&(!smartSearch.scoped()||smartSearch.mode==SmartSearchScope.Mode.SETTINGS)
                &&semanticFiles.tagsUsable(this);
        boolean semanticEligible=semanticTerm.length()>=3&&(semanticApps||semanticFeatures||semanticTags);
        if(!semanticEligible){if(semanticSession!=null)clearSemanticSearch();}
        else if(!searchKey.equals(semanticQuery)){
            if(semanticSession==null)semanticSession=new SemanticSearchSession(this,main);
            semanticQuery=searchKey;semanticResults=java.util.Collections.emptyList();
            final String expected=semanticQuery;final Panel owner=panel;
            semanticSession.requestPanel(expected,semanticTerm,semanticApps,semanticFeatures,semanticTags,results->{
                if(panel!=owner||!searchKey.equals(expected)||!semanticQuery.equals(expected)
                        ||!ManualData.interactive(this))return;
                semanticResults=results;renderList();
            });
        }
        boolean firstLetter=!smartSearch.scoped()&&SavedWebMatch.firstLetter(searchKey);
        boolean checkingFirstLetter=firstLetter&&archiveQuery!=null;
        if (!checkingFirstLetter&&(catalog != null || !searchKey.isEmpty())) {
            if (!searchKey.isEmpty()) {
                String needle=smartSearch.term;
                boolean tagOnly=needle.startsWith("tag ");
                boolean descriptions=needle.length()>=3&&!tagOnly&&!smartSearch.scoped()
                        &&prefs.getBoolean(AppDescriptions.MAIN_SEARCH,false);
                if(descriptions)loadDescriptionIndex();
                String[] terms=descriptions&&descriptionIndex!=null?PickerAppFilter.terms(needle):null;
                List<Entry> descriptionMatches=new ArrayList<>();
                // Rank the app snapshot and the contacts returned for the current query.
                List<List<Entry>> ranked = new ArrayList<>();
                for (int i=0;i<SearchRank.RANK_COUNT;i++) ranked.add(new ArrayList<>());
                SearchRank.Query prepared=SearchRank.query(needle);
                boolean explicitTag=needle.startsWith("tag ")&&needle.length()>4;
                SearchRank.Query preparedTag=explicitTag?SearchRank.query(needle.substring(4)):prepared;
                java.util.EnumMap<SettingsSearch.AppPage,SearchRank.Query> appQueries=new java.util.EnumMap<>(SettingsSearch.AppPage.class);
                for(SettingsSearch.AppPage appPage:SettingsSearch.AppPage.values())
                    appQueries.put(appPage,SearchRank.query(SettingsSearch.appTarget(needle,appPage)));
                boolean scopedDisabled=smartSearch.mode==SmartSearchScope.Mode.FROZEN||smartSearch.running();
                boolean runningReady=runningSearchRequested&&!watchingRecentTasks&&recentSnapshotKnown&&runningSearchVisible();
                boolean showUndo=FreezeControls.undoEnabled(this);
                if(catalog!=null) for (Entry app : catalog) {
                    if(app.action!=null&&!app.action.contact&&suppression.suppressed(app.action))continue;
                    if(!showUndo&&app.action!=null&&app.action.bulkAction()==FreezerBulkAction.UNDO)continue;
                    boolean settings=app.isSetting(!needle.isEmpty());
                    if(smartSearch.mode==SmartSearchScope.Mode.SETTINGS&&!settings)continue;
                    if(scopedDisabled&&app.name==null)continue;
                    boolean running=runningReady&&app.name!=null&&recentTasks.getOrDefault(app.name.getPackageName(),
                            RecentTaskState.NOT_RUNNING)!=RecentTaskState.NOT_RUNNING;
                    if(smartSearch.running()&&!running)continue;
                    int ordinary=needle.isEmpty()?0:tagOnly?SearchRank.NO_MATCH
                            :app.match(prepared,app.appPage==null?null:appQueries.get(app.appPage));
                    if(!tagOnly&&!needle.isEmpty()){
                        String custom=customName(app);
                        if(custom!=null)ordinary=Math.min(ordinary,prepared.score(SearchRank.key(custom),""));
                    }
                    int rank = Math.min(ordinary,TagRules.rank(preparedTag,explicitTag,
                            tagSnapshot.getOrDefault(app.key,java.util.Collections.emptyList())));
                    if (rank != SearchRank.NO_MATCH){
                        // Revalidate only actual matching candidates, not all packages on each key.
                        if(!scopedDisabled||smartSearch.accepts(true,currentlyDisabled(app),running,false))
                            ranked.get(rank).add(app);
                    }
                    else if(terms!=null&&app.name!=null){
                        String description=descriptionIndex.get(app.name.getPackageName());
                        if(description!=null&&PickerAppFilter.matches(description,terms))descriptionMatches.add(app);
                    }
                }
                if(!smartSearch.scoped()){
                    if(ContactSearch.allowed(this)) for(ContactSearch.Result match:contactMatches)
                        ranked.get(match.rank).add(new Entry(match.action));
                    java.util.Set<String> matchingHistory=new java.util.HashSet<>();
                    List<java.util.Map.Entry<Long,Entry>> recentSearches=firstLetter?new ArrayList<>():null;
                    for(WebRecents.Item saved:WebRecents.read(this)) {
                        int rank=SavedWebMatch.rank(searchKey,saved.query);
                        if(rank!=SearchRank.NO_MATCH){
                            matchingHistory.add(saved.engine.id+":"+saved.query.toLowerCase(java.util.Locale.ROOT));
                            if(firstLetter)recentSearches.add(new java.util.AbstractMap.SimpleImmutableEntry<>(saved.stamp,new Entry(saved)));
                            else ranked.get(rank).add(new Entry(saved));
                        }
                    }
                    for(SearchArchive.Item saved:archiveMatches) {
                        if(!SearchArchive.enabled(this,saved.engine!=null))continue;
                        int rank=SavedWebMatch.rank(searchKey,saved.query);
                        if(rank==SearchRank.NO_MATCH)continue;
                        String key=(saved.engine==null?"phone":saved.engine.id)+":"+saved.query.toLowerCase(java.util.Locale.ROOT);
                        if(matchingHistory.add(key)){
                            if(firstLetter)recentSearches.add(new java.util.AbstractMap.SimpleImmutableEntry<>(saved.stamp,new Entry(saved)));
                            else ranked.get(rank).add(new Entry(saved));
                        }
                    }
                    if(firstLetter){
                        recentSearches.sort((a,b)->Long.compare(b.getKey(),a.getKey()));
                        for(java.util.Map.Entry<Long,Entry> saved:recentSearches)visible.add(saved.getValue());
                    }
                }
                for (List<Entry> matches : ranked) visible.addAll(matches);
                visible.addAll(descriptionMatches);
                if(semanticEligible&&semanticQuery.equals(searchKey)&&catalog!=null&&!semanticResults.isEmpty()){
                    java.util.Set<String> seen=new java.util.HashSet<>(),only=new java.util.HashSet<>();
                    java.util.Set<String> seenPackages=new java.util.HashSet<>();
                    for(Entry app:visible){seen.add(app.key);if(app.name!=null)seenPackages.add(app.name.getPackageName());}
                    java.util.Map<String,Entry> appsByPackage=new java.util.HashMap<>(),byKey=new java.util.HashMap<>();
                    for(Entry app:catalog){
                        if(app.action!=null&&!app.action.contact&&suppression.suppressed(app.action))continue;
                        if(smartSearch.mode==SmartSearchScope.Mode.SETTINGS&&!app.isSetting(true))continue;
                        if(!showUndo&&app.action!=null&&app.action.bulkAction()==FreezerBulkAction.UNDO)continue;
                        if(app.name!=null)appsByPackage.putIfAbsent(app.name.getPackageName(),app);
                        byKey.putIfAbsent(app.key,app);
                    }
                    int count=0;
                    for(String result:semanticResults){
                        if(result.startsWith(SemanticPhoneCorpus.APP)&&semanticApps){
                            String pkg=result.substring(SemanticPhoneCorpus.APP.length());Entry match=appsByPackage.get(pkg);
                            if(match!=null&&seenPackages.add(pkg)&&seen.add(match.key)){visible.add(match);only.add(match.key);}
                        }else if(result.startsWith(SemanticPhoneCorpus.FEATURE)&&semanticFeatures){
                            Entry match=byKey.get(result.substring(SemanticPhoneCorpus.FEATURE.length()));
                            if(match!=null&&(match.page!=null||match.appPage!=null||match.action!=null&&!match.action.contact&&match.action.bulkAction()==null)&&seen.add(match.key)){
                                visible.add(match);only.add(match.key);
                            }
                        }else if(result.startsWith(SemanticPhoneCorpus.TAG)&&semanticTags&&count<12){
                            String tag=result.substring(SemanticPhoneCorpus.TAG.length());
                            for(Entry match:catalog){
                                if(count>=12)break;
                                if(byKey.containsKey(match.key)&&SemanticPhoneCorpus.hasTag(tagSnapshot.get(match.key),tag)&&seen.add(match.key)){
                                    visible.add(match);only.add(match.key);count++;
                                }
                            }
                        }
                    }
                    semanticOnly=only;
                }
            } else if (selected == RUNNING_TAB) {
                visible.addAll(runningEntries);
            } else if (selected == 2) {
                for (Entry app : catalog) if (app.name != null) visible.add(app);
            } else if (selected == 3) {
                for (Entry app : catalog) if (currentlyDisabled(app)) visible.add(app);
            } else if (selected == 4) {
                for (Entry app : catalog) if (app.isSetting(false)) visible.add(app);
            } else if(selected==1){
                // Merged below, even if the app snapshot is still loading.
            } else {
                java.util.Collection<String> order=folder==null?pins:folder.keys;
                Map<String,Entry> byKey=new HashMap<>();
                for(Entry a:catalog)byKey.put(a.key,a);
                for(String key:order){
                    Entry app=byKey.get(key);
                    if(app!=null&&showPanelAction(app.action))visible.add(app);
                }
            }
        }
        if(searchKey.isEmpty()&&selected==1)visible.addAll(recentRows());
        visible.removeIf(entry->suppression!=null?
                entry.action!=null&&!entry.action.contact&&suppression.suppressed(entry.action):!showPanelAction(entry.action));
        int profilePrefix=0;
        if(folder==null&&profileAffectsSelection()&&catalog!=null&&bluetoothRules!=null){
            BluetoothPanelProfiles.Profile profile=bluetoothRules.panelProfile();
            if(profile!=null){
                PanelProfileOrder.Layout<Entry> layout=PanelProfileOrder.apply(visible,catalog,profile.packages,
                        row->row.name==null?null:row.name.getPackageName(),row->row.key);
                // Apply the prefix after the ordinary All apps sort below, not to stored pins/recents.
                if(layout.prefix>0){
                    if(selected==2&&!appNames.isEmpty()){
                        Collator names=Collator.getInstance();
                        layout.rows.subList(layout.prefix,layout.rows.size())
                                .sort((a,b)->names.compare(displayName(a),displayName(b)));
                    }
                    visible=layout.rows;
                    profilePrefix=layout.prefix;
                    panel.panelProfile.setText("Bluetooth profile: "+profile.title);
                    panel.panelProfile.setVisibility(View.VISIBLE);
                }
            }
        }
        empty.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
        empty.setText(checkingFirstLetter?"Checking recent searches…":catalog==null ? (query!=null?"Loading apps…":panel.compact?"No app data yet. Try opening search.":"Tap Refresh to load data.") : !searchKey.isEmpty() ? (panel.compact?"No matches.":"No matches. Tap Refresh if data has changed.") : selected == 0 ? "Open All apps and hold an app to pin it."
                : selected == 1 ? "Apps, settings, shortcuts and contacts you open here appear in Recent." : selected == 3 ? "No disabled apps with a launcher screen." : selected == 4 ? "No supported Android Settings shortcuts found." : "No launchable apps found.");
        if(folder!=null&&visible.isEmpty()&&catalog!=null)
            empty.setText(folder.keys.isEmpty()
                    ?"Hold an app or shortcut and choose Add to pinned folder."
                    :"No saved items are currently available. Refresh to check again.");
        if(smartSearch.running()&&visible.isEmpty()&&catalog!=null){
            if(!RecentTaskSnapshot.enabled(this)||!RecentTaskSnapshot.allowed(this))
                empty.setText("Running search needs Live Recents access.");
            else if(!runningSearchRequested||watchingRecentTasks)empty.setText("Checking running apps…");
            else if(!recentSnapshotKnown)empty.setText("Running apps unavailable. Clear the filter to try again.");
            else empty.setText("No matching running apps.");
        }else if(smartSearch.scoped()&&visible.isEmpty()&&catalog!=null){
            empty.setText(smartSearch.mode==SmartSearchScope.Mode.FROZEN?"No matching frozen apps.":"No matching settings.");
        }
        if(profilePrefix==0 && searchKey.isEmpty() && (selected==2||selected==3) && !appNames.isEmpty()) {
            Collator names=Collator.getInstance();
            visible.sort((a,b)->names.compare(displayName(a),displayName(b)));
        }
        syncRecentDurations(visible);
        setPanelRows(new Rows(visible,pins,false,profilePrefix));
        syncWebFallback(visible.size());
        syncRecentTasks();
        if(panelAppearanceDirty&&!hasPanelSubpage()){
            main.removeCallbacks(applyPanelAppearance);
            main.post(applyPanelAppearance);
        }
    }

    private void dismissItemMenu(){
        notificationPreviewEntry=null;
        notificationPreviewBody=null;
        if(splitEnableRun!=null&&!inSplitPicker()) cancelSplitEnable();
        if(tagEditor!=null) hideKeyboard();
        tagEditor=null;
        editingResultTags=false;
        tagChoicesParent=null;
        renameParent=null;
        ++menuGeneration;
        menuLaunching=false;
        showingFreezeExplanation=false;
        if(menuLoad!=null) {menuLoad.cancel(true);menuLoad=null;}
        if(itemMenu!=null) itemMenu.removeAllViews();
        if(panel!=null&&panel.actions!=null) panel.actions.setVisibility(View.GONE);
        updatePanelBackButton();
    }

    private boolean startItemMenu(Entry app){
        if(app==null||itemMenu==null)return false;
        hideKeyboard();
        if(panel!=null)panel.requestFocus();
        dismissItemMenu();
        if(panel!=null&&panel.actions!=null) {
            panel.actions.scrollTo(0,0);
            panel.actions.setVisibility(View.VISIBLE);
        }
        updatePanelBackButton();
        TextView title=Ui.label(windowContext,displayName(app),15,colors.text);
        Ui.emphasize(title);
        Ui.place(windowContext,itemMenu,title,3);
        return true;
    }

    private void showWindowMenu(Entry app) {
        if(!startItemMenu(app))return;
        if(windowSplitReady)menuButton("Split screen",()->beginSplit(app,false),true);
        if(canFloat(app))menuButton("Floating window",()->openFloatingApp(app),true);
        menuButton("Cancel",this::dismissItemMenu,true);
    }

    private boolean canFloat(Entry app) {
        return app.name!=null&&windowFloatingReady
                &&(windowMiniatureReady||windowPopupReady&&WindowControls.popupAppNotBlocked(this,app.name));
    }

    private void showItemMenu(Entry app){
        if(!startItemMenu(app))return;
        if(horizontalShelfVisible()&&list.getAdapter() instanceof Rows){
            Rows rows=(Rows)list.getAdapter();
            for(int i=0;i<rows.getCount();i++)if(app.key.equals(rows.getItem(i).key)){
                String candidate=backgroundSwipeKey(i);
                if(candidate!=null)menuButton("Close background app",()->{dismissItemMenu();dismissBackgroundRecent(candidate);},true);
                break;
            }
        }
        if(notificationCount(app)>0&&PanelNotifications.readable(this))
            menuButton("View notifications",()->showNotificationPreview(app),true);
        if(app.name!=null&&!getPackageName().equals(app.name.getPackageName())){
            String pkg=app.name.getPackageName();
            if(FreezerQuickActivity.singleTarget(this,pkg)!=null)
                menuButton("Freeze app",()->freezeSelectedApp(app),true);
            menuButton(FreezePause.active(this,pkg)?"Resume Auto Freeze":"Pause Auto Freeze",
                    ()->showFreezePause(app),true);
            if(FreezeControls.useOnceEnabled(this))menuButton("Use once",()->beginUseOnce(app),true);
            if(FreezeControls.reasonsEnabled(this))menuButton("Why is this app still awake?",()->showFreezeReason(app),true);
        }
        if(app.name!=null) menuButton("Rename app",()->editAppName(app),true);
        if(app.name!=null) menuButton("Create app pair",()->beginSplit(app,true),true);
        if(app.name!=null&&PanelPreferences.showAppShortcuts(prefs)) addAppShortcutSection(app);
        if(app.name!=null||(app.action!=null&&app.action.bulkAction()==null)||app.page!=null||app.appPage!=null){
            if(canFloat(app))menuButton("Open in floating window",()->openFloatingApp(app),true);
            else if(windowMiniatureReady)menuButton("Open in floating window",()->open(app,FloatActivity.FLOATING),true);
            if(windowMiniatureReady)menuButton("Open as miniature",()->open(app,FloatActivity.MINIATURE),true);
        }
        if(app.name!=null&&windowSplitReady)
            menuButton("Split screen",()->beginSplit(app,false),true);
        if(app.action!=null && app.action.contact) menuButton("Open",()->open(app),true);
        else {
            boolean pinned=AppOrder.decode(prefs.getString("pins","")).contains(app.key);
            menuButton(pinned?"Unpin":"Pin",()->togglePin(app),true);
            if(!panel.compact&&canFolderPin(app)){
                if(pinnedFolderId!=null){
                    menuButton("Remove from this folder",()->removeFromPinnedFolder(app),true);
                }
                menuButton("Add to pinned folder",()->choosePinnedFolder(app),true);
            }
        }
        menuButton("Cancel",this::dismissItemMenu,true);
    }

    private void freezeSelectedApp(Entry app){
        if(panel==null||app.name==null||inSplitPicker()||filesPanel!=null||hasViewer())return;
        String pkg=app.name.getPackageName();
        android.content.pm.ApplicationInfo target=FreezerQuickActivity.singleTarget(this,pkg);
        if(target==null){
            Toast.makeText(this,"This app cannot be frozen.",Toast.LENGTH_SHORT).show();
            dismissItemMenu();
            return;
        }
        dismissItemMenu();
        hideKeyboard();
        if(AutoFreeze.system(target)){
            try{
                startActivity(FreezerQuickActivity.singleIntent(this,pkg));
                closePanel();
            }catch(RuntimeException denied){
                Toast.makeText(this,"Could not open the Freezer unlock prompt.",Toast.LENGTH_SHORT).show();
            }
            return;
        }
        FreezerQuickActivity.freezeOne(this,pkg,false,changed->{
            if(!changed||destroyed)return;
            adoptSnapshot();
            if(panel!=null&&!inSplitPicker()&&filesPanel==null&&!hasViewer())renderList();
        });
    }

    private void showFreezePause(Entry app){
        if(app.name==null||!startItemMenu(app))return;
        String pkg=app.name.getPackageName();
        long until=FreezePause.activeUntil(this,pkg);
        explanationHeading("Pause Auto Freeze");
        if(until!=0){
            String status=until==FreezePause.UNTIL_RESUME?"Paused until you resume it."
                    :"Paused until "+android.text.format.DateFormat.getMediumDateFormat(this)
                    .format(new java.util.Date(until))+" "
                    +android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date(until))+".";
            Ui.place(windowContext,itemMenu,Ui.label(windowContext,status,14,colors.text),4);
            menuButton("Resume now",()->{
                FreezePause.resume(this,pkg);
                showItemMenu(app);
            },true);
        }else{
            Ui.place(windowContext,itemMenu,Ui.label(windowContext,
                    "Only scheduled Auto Freeze is paused. This won’t thaw an already frozen app.",14,colors.sub),4);
            menuButton("15 minutes",()->setFreezePause(app,FreezePause.FIFTEEN_MINUTES),true);
            menuButton("1 hour",()->setFreezePause(app,FreezePause.ONE_HOUR),true);
            menuButton("Until I resume it",()->setFreezePause(app,0),true);
        }
        menuButton("Back",()->showItemMenu(app),true);
    }

    private void setFreezePause(Entry app,int minutes){
        String pkg=app.name.getPackageName();
        if(minutes==0)FreezePause.pauseUntilResume(this,pkg);
        else FreezePause.pause(this,pkg,minutes);
        showItemMenu(app);
    }

    private void showFreezeReason(Entry app){
        if(app.name==null||!FreezeControls.reasonsEnabled(this)||!startItemMenu(app))return;
        showingFreezeExplanation=true;
        explanationHeading("Why this app stayed enabled");
        Ui.place(windowContext,itemMenu,Ui.label(windowContext,
                FreezeRunReport.explain(this,app.name.getPackageName()),14,colors.text),4);
        explanationHeading("Why the sidebar didn’t sleep");
        String explanation="No blocked sidebar sleep has been recorded in this session.";
        if(lastIdleBlock!=null){
            String at=android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date(lastIdleBlockAt));
            explanation="Last checked at "+at+"\n"+lastIdleBlock;
        }
        Ui.place(windowContext,itemMenu,Ui.label(windowContext,explanation,14,colors.sub),4);
        menuButton("Done",this::dismissItemMenu,true);
    }

    private void explanationHeading(String text){
        TextView title=Ui.label(windowContext,text,16,colors.text);
        title.setAccessibilityHeading(true);
        Ui.emphasize(title);
        Ui.place(windowContext,itemMenu,title,6);
    }

    private void beginUseOnce(Entry app){
        final Panel owner=panel;
        if(owner==null||app.name==null||inSplitPicker()||filesPanel!=null||hasViewer()
                ||!FreezeControls.useOnceEnabled(this))return;
        cancelEnableRule();
        noteSidebarUse();
        dismissItemMenu();
        final String pkg=app.name.getPackageName();
        final int useOnceGeneration=menuGeneration;
        boolean accepted=UseOnceSession.begin(this,pkg,owner.useOnceActive::get,outcome->{
            if(panel!=owner||destroyed)return;
            owner.updateCompactHeader();
            Toast.makeText(this,outcome.message,Toast.LENGTH_LONG).show();
            if(outcome.failed==0&&outcome.deferred==0&&menuGeneration==useOnceGeneration&&!hasPanelSubpage()){
                rememberPhoneSearch();
                openAfterEnableRule(app,FloatActivity.NORMAL);
            }else renderList();
        });
        if(!accepted)Toast.makeText(this,"Finish the active Use once session before starting another.",Toast.LENGTH_SHORT).show();
    }

    private void endUseOnce(Panel owner){
        if(panel!=owner||hasPanelSubpage())return;
        noteSidebarUse();
        if(!FreezeControls.askEnd(this)){
            runEndUseOnce(owner,null);
            return;
        }
        if(!openSessionSheet(owner))return;
        explanationHeading("Review End session");
        Ui.place(windowContext,itemMenu,Ui.label(windowContext,"Checking which apps can be refrozen…",14,colors.sub),4);
        menuButton("Cancel",this::dismissItemMenu,true);
        int reviewGeneration=menuGeneration;
        if(!UseOnceSession.preview(this,owner.useOnceActive::get,preview->{
            if(panel!=owner||destroyed||menuGeneration!=reviewGeneration)return;
            itemMenu.removeAllViews();
            explanationHeading("Review End session");
            Ui.place(windowContext,itemMenu,Ui.label(windowContext,preview.message,14,colors.sub),4);
            for(UseOnceSession.Row row:preview.rows){
                String category=row.state==UseOnceSession.ReviewState.ELIGIBLE?"Can refreeze":
                        row.state==UseOnceSession.ReviewState.PROTECTED?"Keep enabled":"Will skip";
                String label=row.label.replaceAll("[\\p{Cntrl}\u202a-\u202e\u2066-\u2069]"," ").trim();
                if(label.length()>100)label=label.substring(0,100);
                String key=lineSafePackage(row.pkg);
                Ui.place(windowContext,itemMenu,Ui.label(windowContext,
                        label+" · "+category+(key.isEmpty()||key.equals(label)?"":"\n"+key)
                                +"\n"+row.reason,14,colors.text),7);
            }
            if(preview.eligible>0){
                menuButton(preview.eligible==1?"Refreeze 1 app":"Refreeze "+preview.eligible+" apps",
                        ()->runEndUseOnce(owner,preview),true);
            }else if(preview.stale>0&&preview.deferred==0){
                menuButton("Close stale session",()->runEndUseOnce(owner,preview),true);
            }
            if(preview.deferred>0)menuButton("Retry check",()->{
                dismissItemMenu();
                endUseOnce(owner);
            },true);
            menuButton("Cancel",this::dismissItemMenu,true);
        })){
            dismissItemMenu();
            Toast.makeText(this,"Use once is already working or has ended.",Toast.LENGTH_SHORT).show();
        }
    }

    private static String lineSafePackage(String pkg){
        return pkg!=null&&pkg.matches("[a-zA-Z0-9_.]{1,255}")?pkg:"";
    }

    private boolean openSessionSheet(Panel owner){
        if(panel!=owner||itemMenu==null||filesPanel!=null||inSplitPicker()||hasViewer())return false;
        hideKeyboard();
        owner.requestFocus();
        dismissItemMenu();
        owner.actions.scrollTo(0,0);
        owner.actions.setVisibility(View.VISIBLE);
        updatePanelBackButton();
        return true;
    }

    private void runEndUseOnce(Panel owner,UseOnceSession.Preview review){
        if(panel!=owner||!openSessionSheet(owner))return;
        int applyingGeneration=menuGeneration;
        explanationHeading("Ending Use once session");
        Ui.place(windowContext,itemMenu,Ui.label(windowContext,"Rechecking protections…",14,colors.sub),4);
        UseOnceSession.Result complete=outcome->{
            if(panel!=owner||destroyed||menuGeneration!=applyingGeneration)return;
            dismissItemMenu();
            renderList();
            if(UseOnceSession.hasActive(this)&&openSessionSheet(owner)){
                explanationHeading("Apps kept enabled");
                Ui.place(windowContext,itemMenu,Ui.label(windowContext,outcome.message,14,colors.text),5);
                menuButton("Retry remaining apps",()->{dismissItemMenu();endUseOnce(owner);},true);
                menuButton("Done",this::dismissItemMenu,true);
            }else Toast.makeText(this,outcome.message,Toast.LENGTH_LONG).show();
        };
        boolean accepted=review==null?UseOnceSession.end(this,owner.useOnceActive::get,complete)
                :UseOnceSession.end(this,owner.useOnceActive::get,review,complete);
        if(!accepted){
            dismissItemMenu();
            Toast.makeText(this,"Use once is already working or has ended.",Toast.LENGTH_SHORT).show();
        }
    }

    private String customName(Entry app) {
        return app.name==null?null:appNames.get(app.name.getPackageName());
    }

    private String displayName(Entry app) {
        String custom=customName(app);
        return custom==null?app.label:custom;
    }

    private void editAppName(Entry app) {
        if(panel==null || app.name==null) return;
        dismissItemMenu();
        panel.actions.setVisibility(View.VISIBLE);
        panel.actions.scrollTo(0,0);
        updatePanelBackButton();
        renameParent=app;
        String key=PanelPreferences.appNameKey(app.name.getPackageName());
        TextView title=Ui.label(windowContext,"Rename "+app.label,15,colors.text);
        Ui.place(windowContext,itemMenu,title,3);
        EditText editor=new EditText(windowContext);
        tagEditor=editor;
        editor.setSingleLine(true);
        editor.setTextColor(colors.text);
        editor.setContentDescription("App name");
        editor.setInputType(InputType.TYPE_CLASS_TEXT);
        editor.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_EXTRACT_UI
                |EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        editor.setFilters(new InputFilter[]{new InputFilter.LengthFilter(PanelPreferences.NAME_LIMIT)});
        editor.setText(displayName(app));
        editor.selectAll();
        Ui.place(windowContext,itemMenu,editor,3);
        Runnable save=()->{
            if(tagEditor!=editor)return;
            String value=editor.getText().toString().trim();
            if(!PanelPreferences.validName(value)) {
                editor.setError("Enter a name on one line");
                return;
            }
            if(value.equals(app.label))prefs.edit().remove(key).apply();
            else prefs.edit().putString(key,value).apply();
            dismissItemMenu();
            if(panel!=null) panel.requestFocus();
        };
        editor.setOnEditorActionListener((v,id,event)->{
            if(id!=EditorInfo.IME_ACTION_DONE && (event==null||event.getKeyCode()!=KeyEvent.KEYCODE_ENTER))return false;
            if(event==null||(event.getAction()==KeyEvent.ACTION_UP&&!event.isCanceled()))save.run();
            return true;
        });
        menuButton("Save name",save,true);
        if(customName(app)!=null) menuButton("Restore original name",()->{
            prefs.edit().remove(key).apply();
            dismissItemMenu();
        },true);
        panel.openKeyboardOnce(editor);
    }

    private void showResultTagChoices(Entry app) {
        if(panel==null || itemMenu==null || searchKey.isEmpty() || inSplitPicker()) return;
        hideKeyboard();
        panel.requestFocus();
        dismissItemMenu();
        editingResultTags=true;
        panel.actions.setVisibility(View.VISIBLE);
        panel.actions.scrollTo(0,0);
        updatePanelBackButton();
        menuButton("Add tag",()->editResultTags(app,false),true);
        if(!tags.get(app.key).isEmpty())
            menuButton("Remove tag",()->editResultTags(app,true),true);
        menuButton("Cancel",this::dismissItemMenu,true);
    }

    private void editResultTags(Entry app,boolean remove) {
        if(panel==null || itemMenu==null || searchKey.isEmpty() || inSplitPicker()) return;
        dismissItemMenu();
        editingResultTags=true;
        panel.actions.setVisibility(View.VISIBLE);
        panel.actions.scrollTo(0,0);
        tagChoicesParent=app;
        updatePanelBackButton();
        if(remove) {
            for(String tag:tags.get(app.key)) {
                menuButton(tag,()->{
                    tags.remove(app.key,tag);
                    finishResultTagEdit();
                },true);
            }
        } else {
            LinearLayout row=new LinearLayout(windowContext);
            row.setGravity(Gravity.CENTER_VERTICAL);
            EditText editor=new EditText(windowContext);
            tagEditor=editor;
            editor.setSingleLine(true);
            editor.setHint("Tag name");
            editor.setContentDescription("Tag name");
            editor.setTextColor(colors.text);
            editor.setHintTextColor(colors.sub);
            editor.setInputType(InputType.TYPE_CLASS_TEXT);
            editor.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI
                    | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
            editor.setFilters(new InputFilter[]{new InputFilter.LengthFilter(48)});
            row.addView(editor,new LinearLayout.LayoutParams(0,-2,1));
            Runnable save=()->{
                if(tagEditor!=editor) return;
                String value=editor.getText().toString();
                String key=SearchRank.key(value);
                if(key.isEmpty()) { editor.setError("Enter a tag name"); return; }
                List<String> current=tags.get(app.key);
                for(String old:current) if(SearchRank.key(old).equals(key)) {
                    editor.setError("This tag is already on the result");
                    return;
                }
                if(current.size()>=16) { editor.setError("Remove a tag before adding another"); return; }
                tags.add(app.key,java.util.Collections.singletonList(value));
                if(app.action!=null && !app.action.contact && app.action.shortcutId()!=null)
                    SavedShortcuts.remember(this,java.util.Collections.singletonMap(app.key,app.action));
                finishResultTagEdit();
            };
            TextView saveButton=PanelButtonSize.action(windowContext,"Save tag",true,colors);
            saveButton.setOnClickListener(v->save.run());
            row.addView(saveButton,new LinearLayout.LayoutParams(-2,-2));
            Ui.place(windowContext,itemMenu,row,3);
            editor.setOnEditorActionListener((v,id,event)->{
                if(id!=EditorInfo.IME_ACTION_DONE && (event==null || event.getKeyCode()!=KeyEvent.KEYCODE_ENTER))
                    return false;
                if(event==null || (event.getAction()==KeyEvent.ACTION_UP && !event.isCanceled())) save.run();
                return true;
            });
            panel.openKeyboardOnce(editor);
        }
        menuButton("Cancel",this::dismissItemMenu,true);
    }

    private void finishResultTagEdit() {
        dismissItemMenu();
        if(panel!=null) panel.requestFocus();
        tagSnapshot=tags.snapshot();
        updateContactSearch();
        renderList();
    }

    private void addAppShortcutSection(Entry app) {
        final Panel owner=panel;
        final int generation=menuGeneration;
        final String pkg=app.name.getPackageName();
        final LinearLayout section=new LinearLayout(windowContext);
        section.setOrientation(LinearLayout.VERTICAL);
        section.setVisibility(View.GONE);
        Ui.place(windowContext,itemMenu,section,3);
        final Map<String,SearchAction> local=new java.util.LinkedHashMap<>();
        final Map<String,String> published=new java.util.LinkedHashMap<>();
        final Map<String,SearchAction> fresh=new java.util.LinkedHashMap<>();
        if(catalog!=null) for(Entry row:catalog) {
            SearchAction action=row.action;
            if(action!=null && !action.contact && pkg.equals(action.packageName) && action.shortcutId()!=null
                    && !SavedShortcuts.suppressed(this,action))
                local.put(action.shortcutId(),action);
        }
        final Runnable paint=()->{
            if(panel!=owner || menuGeneration!=generation) return;
            section.removeAllViews();
            java.util.Set<String> items=ShortcutMenuPolicy.merge(published,shortcutLabels(fresh),shortcutLabels(local));
            section.setVisibility(items.isEmpty()?View.GONE:View.VISIBLE);
            if(items.isEmpty()) return;
            TextView heading=Ui.label(windowContext,"App shortcuts",13,colors.sub);
            heading.setAccessibilityHeading(true);
            Ui.place(windowContext,section,heading,4);
            for(String id:items) {
                SearchAction action=fresh.containsKey(id)?fresh.get(id):local.get(id);
                boolean fromLauncher=published.containsKey(id);
                String label=fromLauncher?published.get(id):action.label;
                TextView shortcut=PanelButtonSize.action(windowContext,label,false,colors);
                shortcut.setSingleLine();
                shortcut.setEllipsize(TextUtils.TruncateAt.END);
                shortcut.setContentDescription(label+" · "+app.label+" shortcut");
                shortcut.setOnClickListener(v->{
                    if(menuLaunching || panel!=owner || menuGeneration!=generation) return;
                    if(fromLauncher) {
                        // An app can freeze after its launcher menu was listed.
                        // Always re-check immediately before issuing the exact request.
                        if(SearchAction.frozen(SidebarService.this,pkg))
                            open(new Entry(SearchAction.bridge(ShortcutSearch.key(pkg,id),label,app.label,pkg,id,android.os.Process.myUserHandle()),true));
                        else openPublisherShortcut(owner,generation,pkg,id,label,app.label);
                    } else open(new Entry(action,app.disabled));
                });
                Ui.place(windowContext,section,shortcut,3);
            }
        };
        paint.run();
        menuLoad=foregroundWorker().submit(()->{
            List<SearchAction> own;
            try {own=ShortcutSearch.forApp(getApplicationContext(),pkg,app.label);}
            catch(RuntimeException unavailable) { own=java.util.Collections.emptyList(); }
            final List<SearchAction> loaded=own;
            if(Thread.currentThread().isInterrupted()) return;
            main.post(()->{
                if(panel!=owner || menuGeneration!=generation) return;
                menuLoad=null;
                for(SearchAction row:loaded) fresh.put(row.shortcutId(),row);
                // Enabled publishers have just been revalidated. Never preserve
                // a stale, missing dynamic action simply because it was cached.
                if(!SearchAction.frozen(SidebarService.this,pkg))
                    local.entrySet().removeIf(row->!row.getValue().savedPin&&!fresh.containsKey(row.getKey()));
                paint.run();
            });
        });
        if(!app.disabled && NativeSplitRequest.compatible(this))
            ShortcutMenuRequest.send(this,main,pkg,null,(code,data)->{
                if(panel!=owner || menuGeneration!=generation || code!=android.app.Activity.RESULT_OK || data==null) return;
                List<String> ids=data.getStringArrayList("ids"), labels=data.getStringArrayList("labels");
                Map<String,String> reported=ShortcutMenuPolicy.published(ids,labels);
                reported.entrySet().removeIf(row->PulseLinks.publishedId(pkg,row.getKey())||ShortcutMenuPolicy.sameName(row.getValue(),app.label)
                    ||SavedShortcuts.suppressed(this,SearchAction.bridge(ShortcutSearch.key(pkg,row.getKey()),
                            row.getValue(),app.label,pkg,row.getKey(),android.os.Process.myUserHandle())));
                published.putAll(reported);
                rememberPublisherResults(pkg,app.label,reported);
                paint.run();
            });
    }

    private void rememberPublisherResults(String pkg,String owner,Map<String,String> results){
        if(results.isEmpty())return;
        Map<String,SearchAction> discovered=new java.util.LinkedHashMap<>();
        for(Map.Entry<String,String> result:results.entrySet()){
            String key=ShortcutSearch.key(pkg,result.getKey());
            discovered.put(key,SearchAction.bridge(key,result.getValue(),owner,pkg,result.getKey(),android.os.Process.myUserHandle()));
        }
        discovered=ShortcutSearch.clean(this,discovered);
        SavedShortcuts.remember(this,discovered);
        ManualData.Snapshot previous=ManualData.current;
        if(previous.catalog==null)return;
        List<Entry> rows=new ArrayList<>(previous.catalog.items);
        java.util.Set<String> keys=new java.util.HashSet<>();
        for(Entry entry:rows)keys.add(entry.key);
        java.util.Set<String> labels=new java.util.HashSet<>();
        for(Entry entry:rows)if(entry.action!=null&&!entry.action.savedPin&&entry.action.shortcutId()!=null)
            labels.add(ShortcutMenuPolicy.group(entry.action.packageName,entry.action.label));
        for(SearchAction action:discovered.values())if(keys.add(action.key)
                &&labels.add(ShortcutMenuPolicy.group(action.packageName,action.label)))rows.add(new Entry(action));
        Catalog updated=new Catalog(rows,previous.catalog.labels,previous.catalog.deepSettings,
                previous.catalog.appFeatures,previous.catalog.searchIndexUpdated);
        ManualData.current=new ManualData.Snapshot(updated,previous.contacts,previous.iconKey,
                previous.icons,previous.contactIssue);
        adoptSnapshot();
    }

    private static Map<String,String> shortcutLabels(Map<String,SearchAction> actions) {
        Map<String,String> labels=new java.util.LinkedHashMap<>();
        for(Map.Entry<String,SearchAction> row:actions.entrySet())
            labels.put(row.getKey(),row.getValue().label);
        return labels;
    }

    private void openPublisherShortcut(Panel owner,int generation,String pkg,String id,String label,String appLabel) {
        String key=ShortcutSearch.key(pkg,id);
        SearchAction action=SearchAction.bridge(key,label,appLabel,pkg,id,android.os.Process.myUserHandle());
        if(SavedShortcuts.suppressed(this,action))return;
        if(SearchAction.frozen(this,pkg)){
            open(new Entry(action,true),FloatActivity.NORMAL);
            return;
        }
        if(AppLockController.intercept(this,pkg,null,()->{
            if(panel==owner&&menuGeneration==generation&&!destroyed)
                openPublisherShortcut(owner,generation,pkg,id,label,appLabel);
        }))return;
        menuLaunching=true;
        final boolean[] complete={false};
        final Runnable fail=()->{
            if(complete[0])return;
            complete[0]=true;
            SavedShortcuts.failed(this,action);
            if(panel==owner && menuGeneration==generation && menuLaunching) {
                menuLaunching=false;
                dismissItemMenu();
                Toast.makeText(this,"Shortcut unavailable. Removed from the panel.",Toast.LENGTH_SHORT).show();
            }
        };
        main.postDelayed(fail,3100);
        ShortcutMenuRequest.send(this,main,pkg,id,(code,data)->{
            if(complete[0])return;
            main.removeCallbacks(fail);
            boolean sameMenu=panel==owner && menuGeneration==generation && menuLaunching;
            if(code==android.app.Activity.RESULT_OK) {
                complete[0]=true;
                SavedShortcuts.opened(this,action);
                SavedShortcuts.remember(this,java.util.Collections.singletonMap(key,action));
                publisherRecents.remove(key);
                publisherRecents.put(key,action);
                if(publisherRecents.size()>RecentLimit.HISTORY_CAP) publisherRecents.remove(publisherRecents.keySet().iterator().next());
                AppLaunch.remember(this,key,pkg);
                if(sameMenu) closePanel();
            } else fail.run();
        });
    }

    private void menuButton(String title,Runnable action,boolean enabled){
        TextView button=PanelButtonSize.action(windowContext,title,false,colors);
        button.setEnabled(enabled);
        if(!enabled)button.setAlpha(.45f);
        button.setOnClickListener(v->action.run());
        button.setEnabled(enabled);
        Ui.place(windowContext,itemMenu,button,3);
    }

    private boolean canFolderPin(Entry app){
        return PinnedFolders.validKey(app.key)&&(app.name!=null||app.page!=null
                ||app.action!=null&&!app.action.contact&&app.action.bulkAction()==null);
    }

    private PinnedFolders readPinnedFolders(){
        PinnedFolders folders=PinnedFolders.decode(prefs.getString(PinnedFolders.PREF,""));
        return folders==null?new PinnedFolders():folders;
    }

    private boolean savePinnedFolders(PinnedFolders folders){
        String encoded=folders.encode();
        if(encoded.length()>PinnedFolders.MAX_BYTES){
            Toast.makeText(this,"Pinned folder storage is full.",Toast.LENGTH_SHORT).show();
            return false;
        }
        prefs.edit().putString(PinnedFolders.PREF,encoded).apply();
        return true;
    }

    private void showPinnedFolders(){
        if(!openSessionSheet(panel))return;
        PinnedFolders folders=readPinnedFolders();
        PinnedFolders.Folder active=folders.folders.get(pinnedFolderId);
        if(active!=null){
            explanationHeading(active.title);
            menuButton("All pinned items and folders",()->{
                pinnedFolderId=null;dismissItemMenu();renderList();showPinnedFolders();
            },true);
            menuButton("Rename folder",()->editPinnedFolder(active.id,null),true);
            menuButton("Delete folder",()->confirmDeletePinnedFolder(active.id),true);
        }else{
            explanationHeading("Pinned folders");
            Ui.place(windowContext,itemMenu,Ui.label(windowContext,
                    "Group apps and shortcuts without changing your regular pins.",14,colors.sub),4);
            for(PinnedFolders.Folder entry:folders.folders.values())menuButton(entry.title,()->{
                pinnedFolderId=entry.id;dismissItemMenu();renderList();
            },true);
            menuButton("New folder",()->editPinnedFolder(null,null),folders.folders.size()<PinnedFolders.FOLDER_LIMIT);
        }
        menuButton("Cancel",this::dismissItemMenu,true);
    }

    private void choosePinnedFolder(Entry app){
        if(!canFolderPin(app)||!openSessionSheet(panel))return;
        explanationHeading("Add to pinned folder");
        PinnedFolders folders=readPinnedFolders();
        for(PinnedFolders.Folder folder:folders.folders.values()){
            boolean has=folder.keys.contains(app.key);
            menuButton(folder.title+(has?" · Added":""),()->addToPinnedFolder(folder.id,app),
                    !has&&folder.keys.size()<PinnedFolders.ITEM_LIMIT);
        }
        menuButton("New folder",()->editPinnedFolder(null,app),folders.folders.size()<PinnedFolders.FOLDER_LIMIT);
        menuButton("Cancel",this::dismissItemMenu,true);
    }

    private void editPinnedFolder(String id,Entry app){
        if(!openSessionSheet(panel))return;
        PinnedFolders.Folder active=readPinnedFolders().folders.get(id);
        if(id!=null&&active==null){dismissItemMenu();return;}
        explanationHeading(id==null?"New pinned folder":"Rename pinned folder");
        EditText editor=new EditText(windowContext);
        tagEditor=editor;
        editor.setSingleLine(true);
        editor.setTextColor(colors.text);
        editor.setHint("Folder name");
        editor.setHintTextColor(colors.sub);
        editor.setContentDescription("Folder name");
        editor.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        editor.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_EXTRACT_UI
                |EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        editor.setFilters(new InputFilter[]{new InputFilter.LengthFilter(PinnedFolders.NAME_LIMIT)});
        if(active!=null){editor.setText(active.title);editor.selectAll();}
        Ui.place(windowContext,itemMenu,editor,3);
        Runnable save=()->{
            if(tagEditor!=editor)return;
            String name=editor.getText().toString().trim();
            PinnedFolders folders=readPinnedFolders();
            if(!folders.availableName(name,id)){
                editor.setError("Enter a unique folder name");return;
            }
            PinnedFolders.Folder target=id==null?folders.add(name):folders.folders.get(id);
            if(target==null){editor.setError("No folder can be saved");return;}
            target.title=name;
            if(app!=null) target.keys.add(app.key);
            if(!savePinnedFolders(folders))return;
            rememberFolderShortcut(app);
            if(app!=null)Toast.makeText(this,"Added to "+target.title,Toast.LENGTH_SHORT).show();
            if(selected==0&&searchKey.isEmpty())pinnedFolderId=target.id;
            dismissItemMenu();renderList();
        };
        editor.setOnEditorActionListener((v,action,event)->{
            if(action!=EditorInfo.IME_ACTION_DONE)return false;
            save.run();return true;
        });
        menuButton("Save folder",save,true);
        menuButton("Cancel",this::dismissItemMenu,true);
        panel.openKeyboardOnce(editor);
    }

    private void rememberFolderShortcut(Entry app){
        if(app!=null&&app.action!=null&&!app.action.contact)
            SavedShortcuts.remember(this,java.util.Collections.singletonMap(app.key,app.action));
    }

    private void addToPinnedFolder(String id,Entry app){
        PinnedFolders folders=readPinnedFolders();
        PinnedFolders.Folder folder=folders.folders.get(id);
        if(folder==null||!canFolderPin(app)||folder.keys.size()>=PinnedFolders.ITEM_LIMIT
                ||!folder.keys.add(app.key)||!savePinnedFolders(folders))return;
        rememberFolderShortcut(app);
        dismissItemMenu();renderList();
        Toast.makeText(this,"Added to "+folder.title,Toast.LENGTH_SHORT).show();
    }

    private void removeFromPinnedFolder(Entry app){
        PinnedFolders folders=readPinnedFolders();
        final String id=pinnedFolderId;
        PinnedFolders.Folder folder=folders.folders.get(id);
        if(folder==null)return;
        List<String> keys=new ArrayList<>(folder.keys);
        RemovalUndo<String> removed=RemovalUndo.remove(keys,app.key,String::equals);
        if(removed==null)return;
        folder.keys.clear();folder.keys.addAll(keys);
        if(!savePinnedFolders(folders))return;
        dismissItemMenu();renderList();
        if(panel!=null)panel.pinUndo.offer("Removed from "+folder.title,()->{
            PinnedFolders current=readPinnedFolders();
            PinnedFolders.Folder restored=current.folders.get(id);
            if(restored==null)return;
            List<String> restoreKeys=new ArrayList<>(restored.keys);
            if(removed.restore(restoreKeys,PinnedFolders.ITEM_LIMIT,String::equals)){
                restored.keys.clear();restored.keys.addAll(restoreKeys);
                if(savePinnedFolders(current))renderList();
            }
        });
    }

    private void confirmDeletePinnedFolder(String id){
        PinnedFolders.Folder folder=readPinnedFolders().folders.get(id);
        if(folder==null||!openSessionSheet(panel))return;
        explanationHeading("Delete "+folder.title+"?");
        Ui.place(windowContext,itemMenu,Ui.label(windowContext,
                "This removes the folder only. Apps and regular pins are unchanged.",14,colors.sub),4);
        menuButton("Delete folder",()->{
            PinnedFolders folders=readPinnedFolders();
            if(folders.folders.remove(id)==null||!savePinnedFolders(folders))return;
            if(id.equals(pinnedFolderId))pinnedFolderId=null;
            dismissItemMenu();renderList();
        },true);
        menuButton("Cancel",this::showPinnedFolders,true);
    }

    private void togglePin(Entry app){
        List<String> pins=AppOrder.decode(prefs.getString("pins",""));
        RemovalUndo<String> removed=RemovalUndo.remove(pins,app.key,String::equals);
        if(removed==null&&!app.key.isEmpty())pins.add(app.key);
        prefs.edit().putString("pins",AppOrder.encode(pins)).apply();
        if(app.action!=null&&!app.action.contact)
            SavedShortcuts.remember(this,java.util.Collections.singletonMap(app.key,app.action));
        dismissItemMenu();
        if(removed!=null&&panel!=null) {
            panel.pinUndo.offer("Unpinned "+app.label,()->{
                List<String> current=AppOrder.decode(prefs.getString("pins",""));
                if(removed.restore(current,Integer.MAX_VALUE,String::equals)) {
                    prefs.edit().putString("pins",AppOrder.encode(current)).apply();
                    showPinChange(current);
                }
            });
        } else Toast.makeText(this,"Pinned "+app.label,Toast.LENGTH_SHORT).show();
        showPinChange(pins);
    }

    private void showPinChange(List<String> pins) {
        if(selected==0&&searchKey.isEmpty()) renderList();
        else if(list!=null&&list.getAdapter() instanceof Rows) ((Rows)list.getAdapter()).updatePins(pins);
    }

    private void open(Entry app) {
        if (inSplitPicker()) pickSplitApp(app);
        else if(app!=null && app.action!=null && publisherRecents.get(app.key)==app.action
                && !SearchAction.frozen(this,app.action.packageName) && NativeSplitRequest.compatible(this)) {
            if(!menuLaunching) openPublisherShortcut(panel,menuGeneration,app.action.packageName,
                    app.action.shortcutId(),app.action.label,app.action.owner);
        } else open(app,FloatActivity.NORMAL);
    }

    private boolean inSplitPicker() { return splitFromTray || splitFirst!=null; }

    private void beginSplit(Entry first,boolean saveOnly) {
        if(panel==null||search==null||inSplitPicker()||splitLaunching||(first==null&&!saveOnly)) return;
        if(first!=null&&!SavedAppPairs.selectableLauncher(this,first.name)) {
            Toast.makeText(this,"This app is no longer available.",Toast.LENGTH_SHORT).show();
            return;
        }
        if(first!=null && !saveOnly && FloatActivity.manages(first.name)) {
            Toast.makeText(this,"Restore this miniature or floating window to fullscreen first.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        // The inline action bypasses showItemMenu's keyboard/focus handoff.
        // Start the picker in the same state whichever control opened it.
        panel.pendingEditor=null;
        panel.removeCallbacks(panel.showLaunchKeyboard);
        hideKeyboard();
        panel.requestFocus();
        dismissItemMenu();
        previousSearch=search.getText().toString();
        splitFirst=first;
        splitFromTray=first==null;
        splitSaving=saveOnly;
        splitApps=null;
        panel.tabs.setVisibility(View.GONE);
        panel.pinnedTools.setVisibility(View.GONE);
        if(panel.hiddenPanel!=null) panel.hiddenPanel.setVisibility(View.GONE);
        refreshButton.setVisibility(View.GONE);
        panel.titleBar.setVisibility(View.GONE);
        panel.archiveTimestamp.setVisibility(View.GONE);
        panel.dismissButton.setText("Back");
        panel.dismissButton.setContentDescription("Back to EdgeSwitch");
        splitCaption.setVisibility(View.VISIBLE);
        if(splitDiagnostic!=null)splitDiagnostic.setVisibility(View.GONE);
        boolean canSwitchMode=!splitFromTray;
        splitCaption.setOnClickListener(canSwitchMode ? v->{
            if(!splitLaunching) { splitSaving=!splitSaving; updateSplitCaption(); }
        }:null);
        splitCaption.setClickable(canSwitchMode);
        updateSplitSearch();
        search.setText("");
        updateContactSearch();
        final Panel owner=panel;
        final int ticket=++splitTicket;
        splitLoad=foregroundWorker().submit(()->{
            List<Entry> fresh=null;
            try { fresh=installedLauncherEntries(getApplicationContext(),null,null); }
            catch (RuntimeException ex) { Log.w("EdgeSwitch","Could not list split-screen apps",ex); }
            final List<Entry> result=fresh;
            if(!Thread.currentThread().isInterrupted()) main.post(()->{
                if(panel!=owner || splitTicket!=ticket || !inSplitPicker()) return;
                splitLoad=null;
                splitApps=result;
                renderList();
            });
        });
        renderList();
    }

    private void updateSplitSearch() {
        boolean first=splitFirst==null;
        search.setHint(first?"Search for first app":"Search for second app");
        search.setContentDescription(first?"Choose first app":"Choose second app");
    }

    private void cancelSplit() {
        String restore=previousSearch;
        boolean restoreTray=splitFromTray;
        clearSplitState();
        if(panel==null) return;
        panel.titleBar.setVisibility(View.VISIBLE);
        panel.updateArchiveTimestampVisibility();
        panel.dismissButton.setText(R.string.sidebar_close);
        panel.dismissButton.setContentDescription(getString(R.string.sidebar_close_panel));
        panel.tabs.setVisibility(View.VISIBLE);
        if(panel.hiddenPanel!=null) panel.hiddenPanel.setVisibility(View.VISIBLE);
        refreshButton.setVisibility(View.VISIBLE);
        splitCaption.setVisibility(View.GONE);
        if(splitDiagnostic!=null)splitDiagnostic.setVisibility(View.GONE);
        search.setHint("Search phone");
        search.setContentDescription("Search apps & settings");
        search.setText(restore==null ? "" : restore);
        updateContactSearch();
        renderList();
        if(restoreTray) showSavedAppPairs();
    }

    private void cancelSplitEnable() {
        if(splitEnableRun==null) return;
        splitEnableRun.close();
        splitEnableRun=null;
        ++splitTicket;
        splitLaunching=false;
    }

    private void clearSplitState() {
        cancelSplitEnable();
        ++splitTicket;
        if(splitLoad!=null) { splitLoad.cancel(true); splitLoad=null; }
        splitFirst=null;
        splitApps=null;
        splitLaunching=false;
        splitSaving=false;
        splitFromTray=false;
        previousSearch=null;
    }

    private String splitBlock(Entry item) {
        if (item==null || item.name==null) return "No app to open";
        if (splitFirst!=null&&!SplitPickerPolicy.distinct(splitFirst.name.getPackageName(),item.name.getPackageName()))
            return "Already chosen as the first app";
        return null;
    }

    private void updateSplitCaption() {
        boolean landscape=windowContext.getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
        String mode=splitSaving?"Save pair":"Open split";
        splitCaption.setText(splitFirst==null?"Save pair · Select the first app"
                :mode+" · "+(landscape?"Left: ":"Top: ")+splitFirst.label);
        splitCaption.setContentDescription(splitCaption.isClickable()
                ? mode+" · Tap to switch between saving and opening" : mode);
    }

    private void renderSplit() {
        updateSplitCaption();
        List<Entry> results=new ArrayList<>();
        if(splitApps!=null) {
            List<List<Entry>> ranked=new ArrayList<>();
            for(int i=0;i<SearchRank.RANK_COUNT;i++) ranked.add(new ArrayList<>());
            for(Entry app:splitApps) {
                int score=SplitPickerPolicy.rank(searchKey,app.searchLabel,app.searchPackage);
                String custom=customName(app);
                if(custom!=null)score=Math.min(score,SplitPickerPolicy.rank(searchKey,SearchRank.key(custom),""));
                if(score!=SearchRank.NO_MATCH) ranked.get(score).add(app);
            }
            for(List<Entry> group:ranked) results.addAll(group);
        }
        empty.setVisibility(results.isEmpty()?View.VISIBLE:View.GONE);
        empty.setText(splitApps==null ? (splitLoad!=null?"Loading installed apps…":"Could not load installed apps. Go back and try again.")
                : "No installed apps match this search.");
        setPanelRows(new Rows(results,java.util.Collections.emptyList(),true));
    }

    private void pickSplitApp(Entry app) {
        if(!inSplitPicker()||splitLaunching||app==null) return;
        if(splitFirst!=null) {
            chooseSecond(app);
            return;
        }
        String blocked=splitBlock(app);
        if(blocked!=null || !SavedAppPairs.selectableLauncher(this,app.name)) {
            Toast.makeText(this,blocked!=null?blocked:"This app is no longer available.",Toast.LENGTH_SHORT).show();
            return;
        }
        splitFirst=app;
        updateSplitSearch();
        search.setText("");
        renderList();
    }

    private void chooseSecond(Entry second) {
        if(splitFirst==null||splitLaunching||second==null) return;
        String blocked=splitBlock(second);
        if(blocked!=null) { Toast.makeText(this,blocked,Toast.LENGTH_SHORT).show(); return; }
        if(splitSaving) {
            if(!SavedAppPairs.selectableLauncher(this,splitFirst.name)
                    || !SavedAppPairs.selectableLauncher(this,second.name)
                    || !SavedAppPairs.save(this,splitFirst.name,second.name)) {
                Toast.makeText(this,"Couldn’t save. One of these apps is no longer available.",Toast.LENGTH_SHORT).show();
                return;
            }
            hideKeyboard();
            boolean alreadyReturnsToTray=splitFromTray;
            cancelSplit();
            Toast.makeText(this,"App pair saved.",Toast.LENGTH_SHORT).show();
            if(!alreadyReturnsToTray) showSavedAppPairs();
            return;
        }
        launchSplitPair(splitFirst.name,second.name,false);
    }

    private void showSavedAppPairs() {
        if(panel==null||itemMenu==null||inSplitPicker()) return;
        hideKeyboard();
        panel.requestFocus();
        dismissItemMenu();
        panel.actions.setVisibility(View.VISIBLE);
        panel.actions.scrollTo(0,0);
        TextView heading=Ui.label(windowContext,"Saved app pairs",15,colors.text);
        Ui.emphasize(heading);
        Ui.place(windowContext,itemMenu,heading,3);
        menuButton("Create app pair",()->beginSplit(null,true),true);
        List<AppPairLedger.Pair> pairs=SavedAppPairs.load(this);
        if(pairs.isEmpty()) Ui.place(windowContext,itemMenu,
                Ui.label(windowContext,"No saved app pairs yet.",13,colors.sub),3);
        else {
            if(!NativeSplitRequest.compatible(this)) Ui.place(windowContext,itemMenu,
                    Ui.label(windowContext,"Uses Android split screen where available. Otherwise, EdgeSwitch guides you through your phone’s Recents.",
                            13,colors.sub),3);
            // Reuse the normal catalog for labels; application state is checked only at selection.
            Map<String,String> labels=new HashMap<>();
            if(catalog!=null) for(Entry entry:catalog) if(entry.name!=null) labels.put(entry.key,entry.label);
            for(AppPairLedger.Pair pair:pairs) {
                String title=labels.getOrDefault(pair.first,AppPairLedger.pkg(pair.first))+" + "
                        +labels.getOrDefault(pair.second,AppPairLedger.pkg(pair.second));
                LinearLayout row=new LinearLayout(windowContext);
                row.setGravity(Gravity.CENTER_VERTICAL);
                TextView open=PanelButtonSize.action(windowContext,title,false,colors);
                open.setMaxLines(2);
                open.setEllipsize(TextUtils.TruncateAt.END);
                open.setContentDescription("Open pair: "+title);
                boolean canOpen=windowSplitReady;
                if(canOpen)open.setOnClickListener(v->launchSplitPair(ComponentName.unflattenFromString(pair.first),
                        ComponentName.unflattenFromString(pair.second),true));
                else{open.setContentDescription(title);open.setClickable(false);}
                row.addView(open,new LinearLayout.LayoutParams(0,-2,1));
                TextView remove=PanelButtonSize.action(windowContext,"Remove",false,colors);
                remove.setContentDescription("Remove pair: "+title);
                remove.setOnClickListener(v->{
                    SavedAppPairs.remove(this,pair);
                    showSavedAppPairs();
                });
                LinearLayout.LayoutParams removeLp=new LinearLayout.LayoutParams(-2,-2);
                removeLp.setMarginStart(dp(4));
                row.addView(remove,removeLp);
                Ui.place(windowContext,itemMenu,row,4);
            }
        }
        menuButton("Cancel",this::dismissItemMenuFromBack,true);
    }

    private void dismissItemMenuFromBack(){
        if(prefs.getInt(PANEL_SUBTAB,-1)==6)prefs.edit().remove(PANEL_SUBTAB).apply();
        dismissItemMenu();
    }

    private void launchSplitPair(ComponentName first,ComponentName second,boolean fromSaved) {
        if(panel==null||splitLaunching) return;
        if(first==null || second==null || !SplitPickerPolicy.distinct(first.getPackageName(),second.getPackageName())
                || !SavedAppPairs.selectableLauncher(this,first)||!SavedAppPairs.selectableLauncher(this,second)) {
            Toast.makeText(this,"One of these apps changed or is no longer installed.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if(FloatActivity.manages(first)||FloatActivity.manages(second)) {
            Toast.makeText(this,"Restore the miniature or floating app to fullscreen first.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if(AppLockController.suppressPreview(this,first.getPackageName())||
                AppLockController.suppressPreview(this,second.getPackageName())){
            AppLockController.noticeWindow(this);return;
        }
        final Panel owner=panel;
        final int ticket=++splitTicket,menu=menuGeneration;
        splitLaunching=true;
        if(splitDiagnostic!=null)splitDiagnostic.setVisibility(View.GONE);
        hideKeyboard();
        List<String> frozen=new ArrayList<>(2);
        if(!EnableRules.enabled(this,first.getPackageName())) frozen.add(first.getPackageName());
        if(!EnableRules.enabled(this,second.getPackageName())) frozen.add(second.getPackageName());
        if(frozen.isEmpty()) {
            sendSplitPair(first,second,fromSaved,owner,ticket,menu);
            return;
        }
        splitEnableRun=EnableRuleRun.forExplicitSplit(this,frozen,failures->{
            if(panel!=owner||ticket!=splitTicket||!splitLaunching) return;
            splitEnableRun=null;
            if(fromSaved&&menu!=menuGeneration) {splitLaunching=false;return;}
            if(failures>0) {
                failOrdinarySplit(first,second,"Selected app could not be enabled by your existing authorized Shizuku/root/Dhizuku access",
                        "Selection confirmed; thaw failed before launch. No global automatic-enable preference was changed.");
                return;
            }
            awaitSplitLaunchers(first,second,fromSaved,owner,ticket,menu,
                    SystemClock.elapsedRealtime()+3500L);
        });
        splitEnableRun.start();
    }

    private void awaitSplitLaunchers(ComponentName first,ComponentName second,boolean saved,Panel owner,int ticket,int menu,long deadline){
        if(panel!=owner||ticket!=splitTicket||!splitLaunching)return;
        if(SavedAppPairs.activeLauncher(this,first)&&SavedAppPairs.activeLauncher(this,second)){
            // A frozen app's package state can be published before its queued
            // process teardown completes. Give the confirmed publisher a short
            // quiet interval, only for this explicit pair.
            main.postDelayed(()->sendSplitPair(first,second,saved,owner,ticket,menu),350);
            return;
        }
        if(SystemClock.elapsedRealtime()>=deadline){
            failOrdinarySplit(first,second,"A selected launcher did not become ready after thaw","Exact launcher validation failed");
            return;
        }
        main.postDelayed(()->awaitSplitLaunchers(first,second,saved,owner,ticket,menu,deadline),120);
    }

    private boolean splitCurrent(Panel owner,int ticket,boolean saved,int menu){
        if(panel!=owner||ticket!=splitTicket||!splitLaunching)return false;
        if(saved&&menu!=menuGeneration){splitLaunching=false;return false;}
        return true;
    }
    private void failOrdinarySplit(ComponentName first,ComponentName second,String message,String detail){
        splitLaunching=false;
        String diagnostic=WindowDiagnostics.ordinary(this,first,second,message,detail);
        WindowDiagnostics.remember(diagnostic);
        if(splitDiagnostic!=null){
            splitDiagnostic.setText(message+" · Tap to copy diagnostics");
            splitDiagnostic.setVisibility(View.VISIBLE);
            splitDiagnostic.setOnClickListener(v->{
                WindowDiagnostics.copy(this,diagnostic);
                Toast.makeText(this,"Split diagnostics copied.",Toast.LENGTH_SHORT).show();
            });
        }
        Toast.makeText(this,message,Toast.LENGTH_LONG).show();
    }

    private void sendSplitPair(ComponentName first,ComponentName second,boolean fromSaved,
                               Panel owner,int ticket,int menu) {
        if(!splitCurrent(owner,ticket,fromSaved,menu))return;
        if(!SavedAppPairs.activeLauncher(this,first)||!SavedAppPairs.activeLauncher(this,second)) {
            failOrdinarySplit(first,second,"A selected app no longer has an enabled launcher","Exact launcher validation failed");
            return;
        }
        if(FloatActivity.manages(first)||FloatActivity.manages(second)) {
            splitLaunching=false;
            Toast.makeText(this,"Restore the miniature or floating app to fullscreen first.",Toast.LENGTH_SHORT).show();
            return;
        }
        if(AppLockController.suppressPreview(this,first.getPackageName())||
                AppLockController.suppressPreview(this,second.getPackageName())){
            splitLaunching=false;AppLockController.noticeWindow(this);return;
        }
        // Prefer the already-authorized and version-checked launcher Recents
        // bridge. Probe at the moment of a deliberate pair so a not-yet-ready
        // UI cache does not incorrectly exclude it.
        if(WindowControls.pixelReady(this)){sendPixelPair(first,second,fromSaved,owner,ticket,menu);return;}
        if(NativeSplitRequest.compatible(this)){
            NativeSplitRequest.probe(this,main,result->{
                if(!splitCurrent(owner,ticket,fromSaved,menu))return;
                boolean ready=result==NativeSplitRequest.APP_CHANGED;
                WindowControls.rememberPixel(ready);
                if(ready)sendPixelPair(first,second,fromSaved,owner,ticket,menu);
                else platformSplit(first,second,fromSaved,owner,ticket,menu);
            });
            return;
        }
        platformSplit(first,second,fromSaved,owner,ticket,menu);
    }
    private void sendPixelPair(ComponentName first,ComponentName second,boolean fromSaved,
                               Panel owner,int ticket,int menu){
        NativeSplitRequest.send(this,main,first,second,result->{
            if(!splitCurrent(owner,ticket,fromSaved,menu))return;
            if(result==android.app.Activity.RESULT_OK){
                if(!WindowControls.canCheckSplit()){
                    // Existing launcher bridge acknowledges handoff; Android
                    // owns actual layout. No claim of verified geometry.
                    WindowDiagnostics.remember(WindowDiagnostics.ordinary(this,first,second,
                            "Launcher bridge acknowledged", "No authorized task verification; check the actual layout"));
                    splitLaunching=false;closePanel();return;
                }
                platformSplit(first,second,fromSaved,owner,ticket,menu,true);
                return;
            }
            // UNSUPPORTED is the bridge's pre-launch manifest check. Android
            // itself may support this pair through its native split controller.
            if(result==NativeSplitRequest.UNSUPPORTED&&WindowControls.canCheckSplit()){
                platformSplit(first,second,fromSaved,owner,ticket,menu);return;
            }
            if(result==NativeSplitRequest.NOT_READY){
                WindowControls.rememberPixel(false);refreshWindowFlags();
                // A lost acknowledgement is ambiguous; don't launch a second
                // pair over a possibly in-flight launcher transition.
                if(WindowControls.canCheckSplit()){
                    platformSplit(first,second,fromSaved,owner,ticket,menu,true);
                    return;
                }
            }
            failOrdinarySplit(first,second,result==NativeSplitRequest.APP_CHANGED
                    ?"A selected app changed; choose it again":"Launcher split was not confirmed; retry",
                    "Pixel Recents bridge reply: "+result);
        });
    }
    private void platformSplit(ComponentName first,ComponentName second,boolean fromSaved,
                               Panel owner,int ticket,int menu){
        platformSplit(first,second,fromSaved,owner,ticket,menu,false);
    }
    private void platformSplit(ComponentName first,ComponentName second,boolean fromSaved,
                               Panel owner,int ticket,int menu,boolean verifyOnly){
        if(!WindowControls.canCheckSplit()){
            failOrdinarySplit(first,second,"Automatic split needs authorized task access or a ready Pixel Swipe Bridge",
                    "No authorized Android task service available");return;
        }
        foregroundWorker().submit(()->{
            PlatformSplitPair.PairResult result=new PlatformSplitPair.PairResult(PlatformSplitPair.UNAVAILABLE,"Task access unavailable");
            try(ShizukuRecents shell=new ShizukuRecents(this,"split")){
                result=shell.splitResult(first,second,4000,verifyOnly);
            }catch(InterruptedException stopped){Thread.currentThread().interrupt();return;}
            final PlatformSplitPair.PairResult delivered=result;
            main.post(()->{
                if(!splitCurrent(owner,ticket,fromSaved,menu))return;
                if(delivered.result==PlatformSplitPair.OPEN){
                    WindowControls.saveSplitTest(this,true);
                    WindowDiagnostics.remember(WindowDiagnostics.ordinary(this,first,second,"Android split verified",delivered.detail));
                    splitLaunching=false;closePanel();return;
                }
                String phase=delivered.detail.split("\\n",2)[0];
                failOrdinarySplit(first,second,phase.isEmpty()?"Android could not verify this split":phase,delivered.detail);
            });
        });
    }

    private void phoneSplit(ComponentName first,ComponentName second){
        if(!WindowControls.splitSupported(this)){
            Toast.makeText(this,"EdgeSwitch couldn’t open these apps side by side.",Toast.LENGTH_LONG).show();
            return;
        }
        try{
            startActivity(PhoneWindowActivity.intent(this,first,second,false));
            closePanel();
        }catch(RuntimeException unavailable){
            Toast.makeText(this,"Couldn’t open your phone’s split-screen controls.",Toast.LENGTH_SHORT).show();
        }
    }

    private void openFloatingApp(Entry item){
        if(item==null||item.name==null||panel==null)return;
        // Never let a chooser or native compatibility test replace the managed title bar.
        if(WindowControls.floating(this)){open(item,FloatActivity.FLOATING);return;}
        if(!WindowControls.popup(this,item.name)){if(windowMiniatureReady)open(item,FloatActivity.FLOATING);return;}
        runLaunchRule(item,()->openNativePopupAfterRule(item));
    }

    private void openNativePopupAfterRule(Entry item){
        final Panel owner=panel;
        if(!EnableRules.enabled(this,item.name.getPackageName())){
            cancelEnableRule();
            enableRuleRun=EnableRuleRun.forSplit(this,java.util.Collections.singletonList(item.name.getPackageName()),failed->{
                enableRuleRun=null;
                if(panel!=owner)return;
                if(failed==0&&SavedAppPairs.activeLauncher(this,item.name))requestPopup(item.name);
                else Toast.makeText(this,"Couldn’t enable this app with your configured access.",Toast.LENGTH_SHORT).show();
            });
            enableRuleRun.start();
        }else requestPopup(item.name);
    }

    private void requestPopup(ComponentName app){
        if(!SavedAppPairs.activeLauncher(this,app))return;
        if(AppLockController.suppressPreview(this,app.getPackageName())){
            AppLockController.noticeWindow(this);return;
        }
        android.content.Context context=getApplicationContext();
        dismissItemMenu();
        hideKeyboard();
        closePanel();
        // A panel action must never launch a fullscreen helper in the Settings task.
        // This bounded, explicitly requested operation survives panel teardown only.
        new Thread(()->{
            int result=PlatformSplitPair.UNAVAILABLE;
            try(ShizukuRecents shell=new ShizukuRecents(context,"panel-popup")){
                result=shell.openPopup(app,3500);
            }catch(InterruptedException stopped){Thread.currentThread().interrupt();return;}
            final int delivered=result;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
                WindowControls.recordPopup(context,app,delivered);
                if(delivered==PlatformSplitPair.OPEN)AppLaunch.remember(context,app);
                else Toast.makeText(context,"Android could not open this app as a native pop-up.",Toast.LENGTH_LONG).show();
            });
        },"EdgeSwitch panel popup request").start();
    }

    private void phoneWindow(ComponentName first,ComponentName second,boolean popup){
        if(panel==null||first==null)return;
        try{
            startActivity(PhoneWindowActivity.intent(this,first,second,popup));
            closePanel();
        }catch(RuntimeException unavailable){
            Toast.makeText(this,"Couldn’t open your phone’s window instructions.",Toast.LENGTH_SHORT).show();
        }
    }

    private EnableRuleRun enableRuleRun;
    private BluetoothRuleReceiver bluetoothRules;

    private void runQuickFreezer(FreezerBulkAction action){
        if(panel==null||inSplitPicker()||filesPanel!=null||hasViewer())return;
        if(action==FreezerBulkAction.UNDO&&!FreezeControls.undoEnabled(this)){
            Toast.makeText(this,"Undo Freeze All is off in Freeze controls.",Toast.LENGTH_SHORT).show();
            return;
        }
        cancelEnableRule();
        hideKeyboard();
        try{
            startActivity(FreezerQuickActivity.intent(this,action));
            closePanel();
        }catch(RuntimeException denied){
            Toast.makeText(this,"Could not open the Freezer unlock prompt.",Toast.LENGTH_SHORT).show();
        }
    }

    private void open(Entry app,int mode) {
        if (app == null || panel == null) return;
        if(app.phoneHistory){
            if(SearchArchive.enabled(this,false)&&search!=null){
                search.setText(app.label);
                search.setSelection(search.length());
            }
            return;
        }
        if(app.web!=null){
            if(app.archived?SearchArchive.enabled(this,true):WebRecents.enabled(this))
                launchWebSearch(app.web.engine,app.web.query);
            return;
        }
        rememberPhoneSearch();
        FreezerBulkAction bulk=app.action==null?null:app.action.bulkAction();
        if(bulk!=null){runQuickFreezer(bulk);return;}
        runLaunchRule(app,()->openAfterEnableRule(app,mode));
    }

    private void runLaunchRule(Entry app,Runnable launch){
        cancelEnableRule();
        String pkg=app.name!=null?app.name.getPackageName()
                :app.action!=null&&!app.action.contact?app.action.packageName:null;
        Panel owner=panel;
        enableRuleRun=EnableRuleRun.forLaunch(this,pkg,AccessibilityDemand.route(app.name,app.action),failures->{
            enableRuleRun=null;
            if(panel!=owner||destroyed)return;
            if(failures>0){EnableRuleRun.showBlocked(this);return;}
            launch.run();
        });
        if(enableRuleRun==null){launch.run();return;}
        Toast.makeText(this,"Checking launch rules for "+app.label,Toast.LENGTH_SHORT).show();
        enableRuleRun.start();
    }
    private void cancelEnableRule(){
        if(enableRuleRun!=null){enableRuleRun.close();enableRuleRun=null;}
    }

    private void openAfterEnableRule(Entry app,int mode) {
        if(app==null||panel==null)return;
        try {
            if (app.action != null) {
                if (app.action.contact && !ContactSearch.allowed(this)) {
                    ManualData.clearContacts();
                    contactMatches=java.util.Collections.emptyList();
                    renderList();
                    return;
                }
                if(!app.action.contact&&SearchAction.frozen(this,app.action.packageName)) {
                    SavedShortcuts.remember(this,java.util.Collections.singletonMap(app.key,app.action));
                    if(SavedShortcuts.find(this,app.key)==null) {
                        Toast.makeText(this,"This app is frozen and the shortcut could not be saved.",Toast.LENGTH_LONG).show();
                        return;
                    }
                    startActivity(EnableActivity.forShortcut(this,app.key,mode));
                    closePanel();
                    return;
                }
                if(mode!=FloatActivity.NORMAL) {
                    startActionWindow(app,null,mode);
                    return;
                }
                if(!app.action.contact&&app.action.shortcutId()!=null){
                    SearchAction saved=SavedShortcuts.find(this,app.key);
                    if(saved==null){
                        SavedShortcuts.remember(this,java.util.Collections.singletonMap(app.key,app.action));
                        saved=SavedShortcuts.find(this,app.key);
                    }
                    if(saved==null){
                        Toast.makeText(this,"This shortcut identity is no longer available.",Toast.LENGTH_SHORT).show();
                        return;
                    }
                    // Don't leave the existing task in front while asking Android
                    // to launch as the package that published this shortcut.
                    startActivity(SavedShortcutLaunchActivity.intent(this,app.key));
                    closePanel();
                    return;
                }
                Panel lockOwner=panel;
                if(!app.action.contact&&AppLockController.intercept(this,app.action.packageName,
                        AppLockController.componentClass(this,app.action),()->{
                    if(panel==lockOwner&&!destroyed)openAfterEnableRule(app,mode);
                }))return;
                if (!app.action.open(this)) {
                    Toast.makeText(this,app.action.appFeature?(SearchAction.frozen(this,app.action.packageName)
                            ?"Enable the app to open this feature.":"This app no longer offers that feature. Tap Refresh to update search.")
                            :app.action.savedPin?"Saved shortcut unavailable. Reconnect or recreate it in its original app.":"This shortcut is no longer available.",Toast.LENGTH_LONG).show();
                    if (app.action.contact) { updateContactSearch(); renderList(); }
                    else renderList();
                    return;
                }
                AppLaunch.remember(this,app.key,app.action.packageName);
                closePanel();
                return;
            }
            if (app.name == null) {
                Intent shortcut = app.page != null ? SystemPages.resolve(this,app.page) : SystemPages.appSettings(this,app.infoPackage,app.appPage);
                if (shortcut == null) {
                    Toast.makeText(this,"This Settings route is no longer available. Tap Refresh to update search.",Toast.LENGTH_SHORT).show();
                    renderList();
                    return;
                }
                if(mode!=FloatActivity.NORMAL) {
                    startActionWindow(app,shortcut,mode);
                    return;
                }
                ComponentName destination=shortcut.resolveActivity(getPackageManager());
                startActivity(shortcut);
                AppLaunch.remember(this,app.key,destination==null?null:destination.getPackageName());
                closePanel();
                return;
            }
            PackageManager pm = getPackageManager();
            String name=app.name.getPackageName();
            // Device-policy hidden packages do not resolve until defrosted.
            if (DhizukuFreezer.owns(this,name)
                    ||AppLaunch.isDisabled(pm,pm.getApplicationInfo(name,AppLaunch.MATCH_INACTIVE))) {
                Intent recovery = new Intent(this,EnableActivity.class)
                        .putExtra(EnableActivity.TARGET,app.key).putExtra(FloatActivity.MODE,mode)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(recovery);
            } else {
                Intent intent = AppLaunch.enabledIntent(pm,app.name);
                if (intent == null) throw new android.content.ActivityNotFoundException("No launcher activity");
                dispatchEnabledApp(intent,mode);
            }
            closePanel();
        } catch (RuntimeException | PackageManager.NameNotFoundException ex) {
            if(app.action!=null && app.action.contact) {
                // Contact labels and addresses must not appear in logs or persistent history.
                Toast.makeText(this,"Could not open this contact action.",Toast.LENGTH_SHORT).show();
                updateContactSearch();
                renderList();
                return;
            }
            Log.w("EdgeSwitch","Could not open a chosen launcher activity",ex);
            Toast.makeText(this,"Could not open " + app.label,Toast.LENGTH_SHORT).show();
            renderList();
        }
    }

    private void dispatchEnabledApp(Intent intent,int mode){
        ComponentName target=intent.getComponent();
        if(mode==FloatActivity.NORMAL&&!FloatActivity.manages(target)
                &&AppLockController.intercept(this,target.getPackageName(),target.getClassName(),
                    ()->{if(!destroyed)dispatchEnabledApp(intent,mode);}))return;
        if(mode!=FloatActivity.NORMAL||FloatActivity.manages(intent.getComponent()))
            startActivity(FloatActivity.intent(this,intent.getComponent(),mode));
        else {
            startActivity(intent);
            AppLaunch.remember(this,intent.getComponent());
        }
    }

    private void startActionWindow(Entry app,Intent settings,int mode) {
        Intent handoff=FloatActivity.actionIntent(this,app.action,settings,app.key,mode);
        if(handoff==null) {
            Toast.makeText(this,"This action needs an Android handler. Open it normally or set a default first.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        startActivity(handoff);
        closePanel();
    }

    private void hideKeyboard() {
        if(panel!=null)panel.cancelKeyboardRequest();
        if (search == null || search.getWindowToken() == null) return;
        InputMethodManager ime = windowContext.getSystemService(InputMethodManager.class);
        if (ime != null) ime.hideSoftInputFromWindow(search.getWindowToken(),0);
    }

    /** Explicit handoff state overrides the restored default Files subtab. */
    private void restoreFiles(Bundle state) {
        if(state!=null&&filesPanel!=null)leaveFiles();
        showFiles(state);
    }

    private void showFiles(Bundle state) {
        if(panel==null||inSplitPicker()||filesPanel!=null)return;
        if(hasViewer())leaveViewer();
        hideKeyboard();
        panel.pendingEditor=null;
        panel.requestFocus();
        dismissItemMenu();
        panel.searchBar.setVisibility(View.GONE);
        panel.pinnedTools.setVisibility(View.GONE);
        panel.footer.setVisibility(View.VISIBLE);
        if(panel.hiddenPanel!=null) {
            previousHiddenVisibility=panel.hiddenPanel.getVisibility();
            panel.hiddenPanel.setVisibility(View.GONE);
        }
        setResultsVisibility(View.GONE);
        clearWebFallback();
        hideRecentUsageAccess();
        empty.setVisibility(View.GONE);
        refreshButton.setContentDescription("Refresh files");
        refreshButton.setTooltipText("Refresh files");
        panel.tabs.showTab(filesTab);
        filesPanel=new FilePanel(windowContext,colors,new FilePanel.Host() {
            @Override public void pickFolder(){pickFolder(null);}
            @Override public void pickFolder(String volume){launchFileWindow(FilesFolderPickerActivity.choose(SidebarService.this,volume));}
            @Override public void storagePermission(){ launchFileWindow(FilesFolderPickerActivity.storage(SidebarService.this)); }
            @Override public void fullscreen(Bundle state){launchFileWindow(FilesActivity.fullscreen(SidebarService.this,state));}
            @Override public void floating(Bundle state){openFloatingFiles(state);}
            @Override public void externalOpened(){ closePanel(); }
        },false,state);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,0,1);
        params.topMargin=dp(5);
        if(panelAppearance.floatingCards())filesPanel.setBackground(Ui.shape(windowContext,colors.panel,18));
        panel.addView(filesPanel,panel.indexOfChild(panel.lowerControls),params);
        renderList();
    }

    private void openFloatingFiles(Bundle state){
        if(destroyed||!Settings.canDrawOverlays(this))return;
        detachFloatingFiles();
        FloatingFilesWindow window=new FloatingFilesWindow(windowContext,wm,this::safeSize,new FilePanel.Host(){
            @Override public void pickFolder(){pickFolder(null);}
            @Override public void pickFolder(String volume){
                launchFromFloatingFiles(FilesFolderPickerActivity.floating(SidebarService.this,false,
                        floatingFiles==null?null:floatingFiles.state()).putExtra(FilesFolderPickerActivity.VOLUME,volume));
            }
            @Override public void storagePermission(){
                launchFromFloatingFiles(FilesFolderPickerActivity.floating(SidebarService.this,true,
                        floatingFiles==null?null:floatingFiles.state()));
            }
            @Override public void fullscreen(Bundle state){
                launchFromFloatingFiles(FilesActivity.fullscreen(SidebarService.this,state).putExtra(FilesActivity.FLOATING,true));
            }
            @Override public void externalOpened(){closeFloatingFiles();}
        },this::closeFloatingFiles,this::noteSidebarUse,state);
        if(!window.show()){
            Toast.makeText(this,"Couldn’t open a floating Files window.",Toast.LENGTH_SHORT).show();
            if(panel==null&&searchOnly)stopSelfResult(lastStartId);
            return;
        }
        floatingFiles=window;
        closePanelWithoutStopping();
        noteSidebarUse();
    }

    private void launchFromFloatingFiles(Intent intent){
        try{startActivity(intent);closeFloatingFiles();}
        catch(RuntimeException blocked){Toast.makeText(this,"Android couldn’t open that screen.",Toast.LENGTH_SHORT).show();}
    }

    private void detachFloatingFiles(){
        FloatingFilesWindow window=floatingFiles;floatingFiles=null;
        if(window!=null)window.dispose();
    }

    private void closeFloatingFiles(){
        detachFloatingFiles();
        if(searchOnly&&panel==null&&!destroyed)stopSelfResult(lastStartId);
    }

    private void launchFileWindow(Intent intent){
        try {startActivity(intent);closePanel();}
        catch(RuntimeException blocked){Toast.makeText(this,"Android couldn’t open that screen.",Toast.LENGTH_SHORT).show();}
    }

    private void leaveFiles() {
        if(filesPanel==null||panel==null)return;
        hideKeyboard();
        filesPanel.close();
        panel.removeView(filesPanel);
        filesPanel=null;
        panel.searchBar.setVisibility(View.VISIBLE);
        panel.footer.setVisibility(View.VISIBLE);
        if(panel.hiddenPanel!=null)panel.hiddenPanel.setVisibility(previousHiddenVisibility);
        setResultsVisibility(View.VISIBLE);
        refreshButton.setContentDescription("Refresh EdgeSwitch data");
        refreshButton.setTooltipText("Refresh EdgeSwitch data");
        renderList();
    }

    private boolean hasViewer() { return usageViewer!=null||archiveViewer!=null; }

    private boolean prepareViewer() {
        if(panel==null||inSplitPicker())return false;
        if(hasViewer())leaveViewer();
        filesBeforeViewer=filesPanel==null?null:filesPanel.state();
        if(filesPanel!=null)leaveFiles();
        hideKeyboard();
        panel.pendingEditor=null;
        panel.requestFocus();
        dismissItemMenu();
        WindowManager.LayoutParams current=(WindowManager.LayoutParams)panel.getLayoutParams();
        viewerSecureWasSet=(current.flags&WindowManager.LayoutParams.FLAG_SECURE)!=0;
        current.flags|=WindowManager.LayoutParams.FLAG_SECURE;
        try {wm.updateViewLayout(panel,current);}
        catch (RuntimeException unavailable) {
            Bundle restore=filesBeforeViewer;
            filesBeforeViewer=null;
            if(!viewerSecureWasSet)current.flags&=~WindowManager.LayoutParams.FLAG_SECURE;
            if(restore!=null) showFiles(restore);
            Toast.makeText(this,"Couldn’t secure the floating viewer.",Toast.LENGTH_SHORT).show();
            return false;
        }
        panel.header.setVisibility(View.GONE);
        panel.compactGrip.setVisibility(View.GONE);
        panel.quickLinks.setVisibility(View.GONE);
        panel.panelProfile.setVisibility(View.GONE);
        panel.endSession.setVisibility(View.GONE);
        panel.pinUndo.setAvailable(false);
        panel.tabs.setVisibility(View.GONE);
        panel.pinnedTools.setVisibility(View.GONE);
        panel.archiveTimestamp.setVisibility(View.GONE);
        panel.footer.setVisibility(View.GONE);
        if(panel.hiddenPanel!=null) {
            viewerHiddenMiniatures=panel.hiddenPanel.getVisibility();
            panel.hiddenPanel.setVisibility(View.GONE);
        }
        setResultsVisibility(View.GONE);
        clearWebFallback();
        hideRecentUsageAccess();
        empty.setVisibility(View.GONE);
        return true;
    }

    private void showUsage(Bundle state) {
        if(!prepareViewer())return;
        final Panel owner=panel;
        usageViewer=new AppUsageView(windowContext,new AppUsageView.Host(){
            @Override public void closeUsage(){if(panel==owner)leaveViewer();}
            @Override public void fullscreenUsage(Bundle state){
                if(panel==owner) launchFileWindow(AppUsageActivity.fullscreenIntent(SidebarService.this,state));
            }
            @Override public void requestUsageAccess(){
                if(panel==owner&&usageViewer!=null)
                    launchFileWindow(UsageAccessHandoffActivity.open(SidebarService.this,usageViewer.handoff()));
            }
            @Override public void externalOpened(){if(panel==owner)closePanel();}
        },state,false);
        if(panelAppearance.floatingCards())usageViewer.setBackground(Ui.shape(windowContext,colors.panel,18));
        panel.addView(usageViewer,panel.indexOfChild(panel.lowerControls),new LinearLayout.LayoutParams(-1,0,1));
    }

    private void showArchive(Bundle state) {
        if(!prepareViewer())return;
        final Panel owner=panel;
        archiveViewer=new NotificationArchiveView(windowContext,true,state,new NotificationArchiveView.Host(){
            @Override public void closeArchive(){if(panel==owner)leaveViewer();}
            @Override public void switchMode(Bundle state){
                if(panel==owner) launchFileWindow(NotificationArchiveActivity.panelTaskIntent(SidebarService.this,state));
            }
            @Override public void launchExternal(Intent intent){
                if(panel==owner) {
                    startActivity(new Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    closePanel();
                }
            }
            @Override public void launchExternal(android.content.IntentSender sender)
                    throws android.content.IntentSender.SendIntentException {
                if(panel==owner) {
                    startIntentSender(sender,null,Intent.FLAG_ACTIVITY_NEW_TASK,Intent.FLAG_ACTIVITY_NEW_TASK,0);
                    closePanel();
                }
            }
        });
        if(panelAppearance.floatingCards())archiveViewer.setBackground(Ui.shape(windowContext,colors.panel,18));
        panel.addView(archiveViewer,panel.indexOfChild(panel.lowerControls),new LinearLayout.LayoutParams(-1,0,1));
    }

    private void disposeViewers() {
        if(usageViewer!=null) {
            usageViewer.close();
            if(panel!=null)panel.removeView(usageViewer);
            usageViewer=null;
        }
        if(archiveViewer!=null){
            archiveViewer.dispose();
            if(panel!=null)panel.removeView(archiveViewer);
            archiveViewer=null;
        }
    }

    private void leaveViewer() {
        if(!hasViewer()||panel==null)return;
        hideKeyboard();
        disposeViewers();
        WindowManager.LayoutParams current=(WindowManager.LayoutParams)panel.getLayoutParams();
        if(!viewerSecureWasSet) current.flags&=~WindowManager.LayoutParams.FLAG_SECURE;
        try {wm.updateViewLayout(panel,current);}
        catch(IllegalArgumentException detached){return;}
        panel.header.setVisibility(View.VISIBLE);
        panel.tabs.setVisibility(View.VISIBLE);
        panel.updateArchiveTimestampVisibility();
        panel.footer.setVisibility(View.VISIBLE);
        if(panel.hiddenPanel!=null)panel.hiddenPanel.setVisibility(viewerHiddenMiniatures);
        setResultsVisibility(View.VISIBLE);
        Bundle restore=filesBeforeViewer;
        filesBeforeViewer=null;
        if(restore!=null) showFiles(restore);
        else renderList();
    }

    private boolean hasPanelSubpage() {
        return panel!=null&&(filesPanel!=null||inSplitPicker()||hasViewer()||pinnedFolderId!=null
                ||panel.actions!=null&&panel.actions.getVisibility()==View.VISIBLE);
    }

    private void updatePanelBackButton() {
        if(panel==null||panel.dismissButton==null)return;
        boolean files=filesPanel!=null;
        boolean back=hasPanelSubpage();
        panel.keyboardButton.setVisibility(files?View.GONE:View.VISIBLE);
        panel.dismissButton.setText(back?"Back":panel.simple?"×":getString(R.string.sidebar_close));
        panel.dismissButton.setContentDescription(back?"Back":getString(R.string.sidebar_close_panel));
    }

    private void backInPanel() {
        if(panel==null)return;
        if(usageViewer!=null) {if(!usageViewer.back())leaveViewer();}
        else if(archiveViewer!=null) {if(!archiveViewer.consumeBack())leaveViewer();}
        else if(filesPanel!=null) {
            if(!filesPanel.back()){
                prefs.edit().remove(PANEL_SUBTAB).apply();
                leaveFiles();
            }
        }
        else if(tagChoicesParent!=null) showResultTagChoices(tagChoicesParent);
        else if(renameParent!=null) showItemMenu(renameParent);
        else if(panel.actions.getVisibility()==View.VISIBLE) dismissItemMenuFromBack();
        else if(inSplitPicker()) {
            if(splitFromTray&&splitFirst!=null&&!splitLaunching) {
                splitFirst=null;
                updateSplitSearch();
                search.setText("");
                renderSplit();
            } else cancelSplit();
        } else if(search!=null && search.length()!=0) {
            hideKeyboard();
            panel.requestFocus();
            search.setText("");
        } else if(pinnedFolderId!=null){
            pinnedFolderId=null;renderList();
        } else closePanel();
    }

    private void systemBack(Panel origin) {
        if(panel!=origin)return;
        if(prefs.getBoolean(PanelPreferences.BACK_NAVIGATION,true)) backInPanel();
        else closePanel();
    }

    private void closePanel() {
        closePanelWithoutStopping();
        // A quick new swipe can enqueue another service start before this panel has finished.
        if (searchOnly && !destroyed&&floatingFiles==null) stopSelfResult(lastStartId);
    }

    private void registerHomeReceiver() {
        if (homeRegistered) return;
        try {
            registerLocal(homeReceiver, new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS));
            homeRegistered = true;
        } catch (RuntimeException unavailable) {
            Log.w("EdgeSwitch", "Android did not allow the Home dismissal receiver", unavailable);
        }
    }

    private void closePanelWithoutStopping() {
        main.removeCallbacks(historyRowsRefresh);
        clearPackagePresentation();
        cancelPanelIcons(false);
        if(ScreenAiPrefs.enabled(this))ScreenAiController.cancel();
        PanelNotifications.forget(onPanelNotificationsChanged);
        PanelNotifications.forgetAvatars(onAvatarChanged);
        if(resultAvatars!=null){resultAvatars.close();resultAvatars=null;}
        simpleRecentKeys=java.util.Collections.emptySet();
        main.removeCallbacks(refreshNotificationBadges);
        closeRunningIcons();
        dismissGeneration++;
        closingBackgroundRecent=false;
        filesBeforeViewer=null;
        appNames=java.util.Collections.emptyMap();
        clearRecentDurations();
        stopRecentTasks();
        cancelEnableRule();
        if (homeRegistered) {
            unregisterReceiver(homeReceiver);
            homeRegistered = false;
        }
        hideKeyboard();
        dismissItemMenu();
        if(filesPanel!=null){filesPanel.close();filesPanel=null;}
        disposeViewers();
        clearSplitState();
        splitCaption=null;splitDiagnostic=null;
        cancelRefresh();
        if(ManualData.current.catalog==null)initialRequested=false;
        clearDescriptionIndex();
        clearWebFallback();
        clearArchiveLookup();
        if(webWorker!=null){webWorker.shutdownNow();webWorker=null;}
        webPane=null;
        webRows=null;
        if(worker!=null) {worker.shutdownNow();worker=null;}
        contactMatches=java.util.Collections.emptyList();
        refreshButton=null;
        Panel old = panel;
        if(old!=null)old.useOnceActive.set(false);
        panel = null;
        pinnedFolderId=null;
        detach(old);
        if (list != null) list.setAdapter(null);
        list = null;
        recentSummary=null;
        closeAllApps=null;
        recentUsageAccess=null;
        search = null;
        searchKey = "";
        smartSearch=SmartSearchScope.parse("","");
        runningSearchRequested=false;
        itemMenu = null;
        empty = null;
        pinnedTab = recentTab = allTab = disabledTab = settingsTab = filesTab = pairsTab = runningTab = null;
        restoreRunning=false;
        runningEntries=java.util.Collections.emptyList();
        long finishedSearch = launcherSearchId;
        launcherSearchId = 0;
        OpenSearchActivity.SESSION.panelClosed(finishedSearch);
    }

    private void detach(View v) {
        if (v == null) return;
        try { wm.removeViewImmediate(v); }
        catch (IllegalArgumentException ignored) { /* Window already removed by Android. */ }
    }

    private WindowManager.LayoutParams panelParams(Panel frame) {
        Point size=safeSize();
        boolean wide=SidebarGeometry.widePanel(size.x,size.y,dp(510));
        if(frame.horizontalSimple){
            String prefix=resizePrefs(size,frame);
            int savedW=prefs.getInt(prefix+"width",0),savedH=prefs.getInt(prefix+"height",0);
            frame.customSize=savedW>0&&savedH>0;
            int w=frame.customSize?SidebarResize.bound(dp(savedW),Math.min(size.x,dp(300)),size.x):size.x;
            int h=frame.customSize?SidebarResize.bound(dp(savedH),Math.min(size.y,dp(300)),size.y)
                    :Math.min(size.y,Math.max(dp(355),Math.min(dp(448),size.y*54/100)));
            frame.reflow(false,w);frame.normalHeight=h;
            WindowManager.LayoutParams lp=params(w,h,true);
            int x=frame.customSize?SidebarResize.offset(prefs.getInt(prefix+"x",5000),size.x-w):(size.x-w)/2;
            int y=frame.customSize?SidebarResize.offset(prefs.getInt(prefix+"y",5000),size.y-h):SidebarResize.bound((int)(size.y*.62)-h/2,0,size.y-h);
            setPanelFrame(lp,new SidebarResize.Frame(x,y,w,h));
            if(hasViewer())lp.flags|=WindowManager.LayoutParams.FLAG_SECURE;
            return lp;
        }
        if(frame.simple){
            String prefix=resizePrefs(size,frame);
            int savedW=prefs.getInt(prefix+"width",0),savedH=prefs.getInt(prefix+"height",0);
            frame.customSize=savedW>0&&savedH>0;
            int w=frame.customSize?SidebarResize.bound(dp(savedW),Math.min(size.x,dp(218)),size.x)
                    :Math.min(size.x,Math.min(dp(255),Math.max(dp(218),size.x*3/5)));
            int h=frame.customSize?SidebarResize.bound(dp(savedH),Math.min(size.y,dp(300)),size.y)
                    :Math.max(1,size.y-dp(24));
            frame.reflow(false,w);frame.normalHeight=h;
            WindowManager.LayoutParams lp=params(w,h,true);
            lp.gravity=Gravity.CENTER_VERTICAL|(new HandleSettings(prefs).left()?Gravity.LEFT:Gravity.RIGHT);
            lp.x=0;
            if(frame.customSize)setPanelFrame(lp,new SidebarResize.Frame(
                    SidebarResize.offset(prefs.getInt(prefix+"x",5000),size.x-w),
                    SidebarResize.offset(prefs.getInt(prefix+"y",5000),size.y-h),w,h));
            if(hasViewer())lp.flags|=WindowManager.LayoutParams.FLAG_SECURE;
            return lp;
        }
        String prefix=resizePrefs(size,frame);
        int savedW=prefs.getInt(prefix+"width",0),savedH=prefs.getInt(prefix+"height",0);
        frame.customSize=savedW>0&&savedH>0;
        int w=frame.customSize ? SidebarResize.bound(dp(savedW),Math.min(size.x,dp(296)),size.x)
                : SidebarGeometry.width(size.x,dp(wide?20:25),dp(348),dp(570),wide);
        int h=frame.customSize ? SidebarResize.bound(dp(savedH),Math.min(size.y,dp(300)),size.y)
                : SidebarGeometry.height(size.y,dp(wide?16:28),dp(610));
        frame.reflow(wide&&w>=dp(352),w);
        frame.normalHeight=h;
        WindowManager.LayoutParams lp=params(w,h,true);
        if(hasViewer())lp.flags|=WindowManager.LayoutParams.FLAG_SECURE;
        if(frame.customSize) {
            int dock=panelPosition();
            int x=prefs.getInt(prefix+"dock",-1)==dock
                    ? SidebarResize.offset(prefs.getInt(prefix+"x",5000),size.x-w) : dockedLeft(dock,size.x-w);
            setPanelFrame(lp,new SidebarResize.Frame(x,
                    SidebarResize.offset(prefs.getInt(prefix+"y",5000),size.y-h),w,h));
        }
        return lp;
    }

    private String resizePrefs(Point size,Panel frame) {
        return (frame.horizontalSimple?"horizontal_panel_":frame.simple?"simple_panel_":"panel_")+(size.x>size.y?"landscape_":"portrait_");
    }

    private int dockedLeft(int dock,int travel) {
        travel=Math.max(0,travel);
        return dock==SidebarPlacement.LEFT?Math.min(dp(9),travel)
                :dock==SidebarPlacement.RIGHT?Math.max(0,travel-dp(9)):travel/2;
    }

    private SidebarResize.Frame panelFrame(WindowManager.LayoutParams lp,Point size) {
        int h=Math.max(1,Math.min(lp.height,size.y)),w=Math.max(1,Math.min(lp.width,size.x));
        int x=lp.x,y=lp.y, roomX=size.x-w,roomY=size.y-h;
        int gravity=lp.gravity&Gravity.HORIZONTAL_GRAVITY_MASK;
        if(gravity==Gravity.RIGHT) x=roomX-x;
        else if(gravity==Gravity.CENTER_HORIZONTAL) x=roomX/2+x;
        if((lp.gravity&Gravity.VERTICAL_GRAVITY_MASK)==Gravity.CENTER_VERTICAL) y=roomY/2+y;
        return new SidebarResize.Frame(SidebarResize.bound(x,0,roomX),
                SidebarResize.bound(y,0,roomY),w,h);
    }

    private static void setPanelFrame(WindowManager.LayoutParams lp,SidebarResize.Frame r) {
        lp.gravity=Gravity.TOP|Gravity.LEFT;
        lp.x=r.left; lp.y=r.top; lp.width=r.width; lp.height=r.height;
    }

    private void savePanelFrame(Panel owner,WindowManager.LayoutParams lp,Point size) {
        owner.customSize=true;
        WindowManager.LayoutParams base=new WindowManager.LayoutParams();
        base.copyFrom(lp);
        base.height=owner.normalHeight;
        SidebarResize.Frame r=panelFrame(base,size);
        float density=windowContext.getResources().getDisplayMetrics().density;
        String prefix=resizePrefs(size,owner);
        prefs.edit().putInt(prefix+"width",Math.round(r.width/density))
                .putInt(prefix+"height",Math.round(r.height/density))
                .putInt(prefix+"dock",panelPosition())
                .putInt(prefix+"x",SidebarResize.fraction(r.left,size.x-r.width))
                .putInt(prefix+"y",SidebarResize.fraction(r.top,size.y-r.height)).apply();
    }

    @Override public void onConfigurationChanged(Configuration change) {
        super.onConfigurationChanged(change);
        cancelPanelIcons(true);
        // Wait for the window context's configuration, not a second catalog/index load.
        main.removeCallbacks(resizeOverlays);
        main.post(resizeOverlays);
        invalidateAppearance();
    }

    private final Runnable resizeOverlays=()->{
        if((!running&&!searchOnly)||destroyed||!ManualData.interactive(this)) return;
        fitCurrentHandle();
        if(floatingFiles!=null)floatingFiles.fit();
        if(runningIconList!=null||runningIconRead!=null)closeRunningIcons();
        if(panel!=null&&panel.isAttachedToWindow()) {
            try {
                panel.cancelResize(false);
                // A configuration dispatch can resize the overlay during its first
                // frames. Preserve the same timeline and its fade through the relayout.
                WindowManager.LayoutParams layout=panelParams(panel);
                panel.updateEntranceLayout(layout);
                wm.updateViewLayout(panel,layout);
                if(Build.VERSION.SDK_INT>=30)panel.fitAfterInsets();
                if(inSplitPicker()) renderSplit();
            }
            catch(IllegalArgumentException ignored) { /* Overlay removed while rotation was applied. */ }
        }
    };

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (panel==null&&level>=TRIM_MEMORY_RUNNING_LOW&&level!=TRIM_MEMORY_UI_HIDDEN) {
            SavedShortcuts.clearReadCache();
            clearPanelReadCaches();
            catalog=null;clearQuickGroups();
            iconPack=null;
            ManualData.clearContacts();
        }
    }
    @Override public void onDestroy() {
        destroyed = true;
        if(presentationService.get()==this)presentationService=new java.lang.ref.WeakReference<>(null);
        if(!foregroundRecoveryDeferred)HonorWatchdog.stop(this);
        main.removeCallbacks(retryHandle);
        if(running)ForegroundEnableService.observeHandle(null);
        SleepRadios.get(this).screenOrSleepChanged(false);
        if(bluetoothRules!=null){bluetoothRules.close();bluetoothRules=null;}
        main.removeCallbacks(applyPanelAppearance);
        main.removeCallbacks(resizeOverlays);
        if(running)AutoFreeze.cancel(this);
        running = false;
        detachFloatingFiles();
        closePanel();
        clearPanelReadCaches();
        detach(handle);
        handle = null;
        handleDrag = null;
        if (watching) ops.stopWatchingMode(opListener);
        if (screenRegistered) unregisterReceiver(screenReceiver);
        main.removeCallbacks(idleCheck);
        cancelIdleProbe();
        watchPackages(false);
        AutoFreeze.prefs(this).unregisterOnSharedPreferenceChangeListener(idleFreezePrefs);
        prefs.unregisterOnSharedPreferenceChangeListener(prefListener);
        NotificationArchiveStore.prefs(this).unregisterOnSharedPreferenceChangeListener(archivePrefs);
        AppLockController.forget(this,appLockChanged);
        listenForArchivePower();
        stopForeground(STOP_FOREGROUND_REMOVE);
        announce();
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }

    private final class PanelDrag implements View.OnTouchListener {
        private final Panel owner;
        private float start;
        private int slot,initialX,initialWidth;
        private int pointer=-1;
        private boolean moving;
        PanelDrag(Panel owner){this.owner=owner;}
        @Override public boolean onTouch(View grip,MotionEvent event) {
            int type=event.getActionMasked();
            if(type==MotionEvent.ACTION_DOWN) {
                owner.finishEntrance(true);
                start=event.getRawX();
                slot=panelPosition();
                initialWidth=safeSize().x;
                WindowManager.LayoutParams lp=(WindowManager.LayoutParams)owner.getLayoutParams();
                initialX=panelFrame(lp,safeSize()).left;
                pointer=event.getPointerId(0);
                moving=false;
                grip.setPressed(true);
                return true;
            }
            if(type==MotionEvent.ACTION_CANCEL || type==MotionEvent.ACTION_POINTER_DOWN
                    || pointer==-1 || event.getPointerId(0)!=pointer || initialWidth!=safeSize().x) {
                pointer=-1;
                grip.setPressed(false);
                if(moving) dockPanel(owner,slot,false);
                moving=false;
                return true;
            }
            float delta=event.getRawX()-start;
            if(type==MotionEvent.ACTION_MOVE && panel==owner) {
                if(!moving && Math.abs(delta)>ViewConfiguration.get(windowContext).getScaledTouchSlop()) moving=true;
                if(moving) {
                    WindowManager.LayoutParams lp=(WindowManager.LayoutParams)owner.getLayoutParams();
                    lp.gravity=(lp.gravity&Gravity.VERTICAL_GRAVITY_MASK)|Gravity.LEFT;
                    lp.x=HandlePosition.bound(initialX+Math.round(delta),0,Math.max(0,initialWidth-owner.getWidth()));
                    try {wm.updateViewLayout(owner,lp);} catch(IllegalArgumentException ignored) {}
                }
            } else if(type==MotionEvent.ACTION_UP) {
                pointer=-1;
                grip.setPressed(false);
                if(moving) {
                    float stride=Math.max(dp(58),(initialWidth-owner.getWidth())*.5f);
                    float projected=initialWidth*(slot+.5f)/3f+delta*initialWidth/(3*stride);
                    dockPanel(owner,SidebarPlacement.choose(projected,initialWidth),true);
                } else grip.performClick();
                moving=false;
            }
            return true;
        }
    }

    private final class ActionsScroll extends android.widget.ScrollView {
        int limit;
        ActionsScroll(Context context) { super(context); }
        @Override protected void onMeasure(int w,int h) {
            if(limit>0) h=MeasureSpec.makeMeasureSpec(limit,MeasureSpec.AT_MOST);
            super.onMeasure(w,h);
        }
    }

    private final class Panel extends LinearLayout {
        private final boolean bottomUp=prefs.getBoolean(PanelPreferences.BOTTOM_UP,false);
        private final boolean simple=PanelModes.simple(prefs);
        private final boolean horizontalSimple=PanelModes.horizontal(prefs);
        private HorizontalSimpleStrip carousel;
        private Rows carouselRows;
        private LinearLayout horizontalFooter;
        private final boolean searchAtBottom=simple||prefs.getBoolean(PanelPreferences.SEARCH_BOTTOM,false);
        private final boolean buttonsAtTop=!simple&&prefs.getBoolean(PanelPreferences.BUTTONS_TOP,false);
        private LinearLayout header,titleBar,searchBar,footer,lowerControls;
        private SidebarTabStrip tabs;
        private TextView pinnedFolders;
        private LinearLayout pinnedTools;
        private View brandBadge,brandTitle,results,compactGrip;
        private final int buttonSize=PanelButtonSize.selected(windowContext);
        private ActionsScroll actions;
        private boolean wide, compact, inlineHeader, reflowed, customSize, compactSearchRequested, simpleTwoColumns,horizontalFooterInline;
        private View[] headerActions;
        private View freezeButton;
        private SidebarResize.Frame resizeStart;
        private Point resizeScreen;
        private int resizeEdges,resizePointer,originalGravity,originalX,originalY,originalW,originalH;
        private float resizeX,resizeY;
        private boolean resizing;
        private final android.graphics.Paint resizeMarks=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private PanelMotion entrance;
        private RecentSwipeList enteringCards;
        private Runnable finishKeyboard;
        private Runnable openWork;
        private int entryDirection=PanelEntrance.NONE;
        private int entranceTravelX,entranceTravelY;
        private float entranceProgress;
        private EditText pendingEditor;
        private long keyboardDeadline;
        private int keyboardAttempts;
        private boolean suppressLaunchKeyboard;
        private TextView keyboardButton,dismissButton,modeButton,archiveTimestamp,clearSearch,compactTitle,simpleRefresh,shortcutVisibility,aiButton,screenAiButton;
        private LinearLayout quickLinks,compactTabs,runningControls;
        private TextView compactRecent,compactRunning;
        private android.widget.Switch autoLinks;
        private TextView endSession,panelProfile;
        private final java.util.concurrent.atomic.AtomicBoolean useOnceActive=
                new java.util.concurrent.atomic.AtomicBoolean(true);
        private boolean compactImeSeen;
        private android.window.OnBackInvokedDispatcher backDispatcher;
        private android.window.OnBackInvokedCallback backCallback;
        private boolean runningFirst;
        private int normalHeight;
        private boolean refreshedForKeyboard;
        private final Runnable refreshForKeyboard = () -> {
            if(refreshedForKeyboard || panel!=this || !isAttachedToWindow() || !hasWindowFocus()
                    || search==null || !search.isFocused() || tagEditor!=null
                    || filesPanel!=null || hasViewer() || inSplitPicker()
                    || !ManualData.interactive(SidebarService.this)) return;
            refreshedForKeyboard=true;
            if(PanelRefreshPolicy.keyboardDue(lastFullSearchRefresh,android.os.SystemClock.elapsedRealtime()))
                refreshData(true,true);
        };
        private final Runnable fitKeyboard = () -> {
            if(panel!=this || !isAttachedToWindow() || normalHeight<=0 || Build.VERSION.SDK_INT<30) return;
            android.view.WindowMetrics metrics=wm.getCurrentWindowMetrics();
            WindowInsets current=metrics.getWindowInsets();
            int target=normalHeight;
            if(current.isVisible(WindowInsets.Type.ime())) {
                cancelResize(true);
                android.graphics.Insets reserved=current.getInsets(WindowInsets.Type.systemBars()
                        |WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                target=Math.min(normalHeight,Math.max(1,
                        metrics.getBounds().height()-reserved.top-reserved.bottom));
            }
            WindowManager.LayoutParams lp=(WindowManager.LayoutParams)getLayoutParams();
            if(lp.height==target)return;
            // Insets fitting clips the surface; changing the requested height also
            // tells the root layout to measure its footer/results inside that frame.
            lp.height=target;
            try {wm.updateViewLayout(this,lp);} catch(IllegalArgumentException ignored) {}
        };
        private void fitAfterInsets() {
            removeCallbacks(fitKeyboard);
            post(fitKeyboard);
        }
        private final ViewTreeObserver.OnGlobalLayoutListener legacyLayout=() -> {
            if(isAttachedToWindow()) onKeyboardVisibility(keyboardVisible());
        };
        // Some ROMs report overlay focus before the IME has connected to
        // the editor. Hold a bounded request until the actual IME is visible,
        // rather than discarding it after a single show() call.
        private final Runnable showLaunchKeyboard = this::tryLaunchKeyboard;

        private void tryLaunchKeyboard() {
            EditText editor=pendingEditor;
            if(editor==null)return;
            if(panel!=this||(search!=editor&&tagEditor!=editor)
                    ||(editor==search&&(filesPanel!=null||hasViewer()))) {
                cancelKeyboardRequest();return;
            }
            if(android.os.SystemClock.uptimeMillis()>=keyboardDeadline){
                cancelKeyboardRequest();
                if(compact&&!keyboardVisible()){
                    compactSearchRequested=false;updateCompactVisibility();
                }
                return;
            }
            // WindowManager.addView can return before attach, especially
            // without an entrance animation. Keep the requested keyboard
            // pending through attach/focus; never discard it at that boundary.
            if(isAttachedToWindow()&&editor.isAttachedToWindow()&&hasWindowFocus()
                    &&editor.isShown()&&(editor.isFocused()||editor.requestFocus())){
                if(keyboardVisible()){cancelKeyboardRequest();return;}
                if(Build.VERSION.SDK_INT>=30&&keyboardAttempts%2==0){
                    WindowInsetsController controller=editor.getWindowInsetsController();
                    if(controller!=null)controller.show(WindowInsets.Type.ime());
                }else{
                    InputMethodManager ime=windowContext.getSystemService(InputMethodManager.class);
                    if(ime!=null)ime.showSoftInput(editor,InputMethodManager.SHOW_IMPLICIT);
                }
                keyboardAttempts++;
            }
            main.removeCallbacks(showLaunchKeyboard);
            main.postDelayed(showLaunchKeyboard,260);
        }

        void cancelKeyboardRequest(){
            pendingEditor=null;finishKeyboard=null;
            main.removeCallbacks(showLaunchKeyboard);
        }

        LinearLayout hiddenPanel;
        UndoBanner pinUndo;
        Panel(Context context) { super(context); }

        void prepareEntrance(int direction,WindowManager.LayoutParams layout) {
            int speed=Ui.panelEntranceSpeed(SidebarService.this);
            if(direction==PanelEntrance.NONE||PanelEntrance.opensImmediately(speed)
                    ||prefs.getBoolean(Ui.REDUCE_MOTION,false))return;
            entrance=new PanelMotion(panelClock,PanelEntrance.durationMs(speed),this::drawEntranceFrame);
            entryDirection=direction;
            if(panelAppearance.floatingCards()&&list instanceof RecentSwipeList){
                enteringCards=(RecentSwipeList)list;
                enteringCards.cardEntrance(direction,0f);
            }
            updateEntranceLayout(layout);
        }

        private void updateEntranceLayout(WindowManager.LayoutParams layout) {
            if(entrance==null)return;
            entranceTravelX=PanelEntrance.travel(layout.width);
            entranceTravelY=PanelEntrance.travel(layout.height);
            if(enteringCards==null&&entryDirection==PanelEntrance.FADE)layout.alpha=entranceOpacity();
        }

        private float entranceOpacity() {
            return Math.max(.01f,PanelEntrance.fadeOpacity(entranceProgress));
        }

        @Override public void draw(Canvas canvas) {
            if(entrance!=null&&enteringCards==null&&entryDirection!=PanelEntrance.FADE) {
                int checkpoint=canvas.save();
                canvas.translate(PanelEntrance.offset(entryDirection,true,entranceTravelX,entranceProgress),
                        PanelEntrance.offset(entryDirection,false,entranceTravelY,entranceProgress));
                super.draw(canvas);
                canvas.restoreToCount(checkpoint);
            } else super.draw(canvas);
            if(entrance!=null)entrance.start();
            else if(openWork!=null) {
                main.post(openWork);
                openWork=null;
            }
        }

        void reveal(Runnable onDone) {
            if(entrance==null)onDone.run();
            else finishKeyboard=onDone;
        }

        private void setEntranceOpacity(float alpha) {
            WindowManager.LayoutParams layout=(WindowManager.LayoutParams)getLayoutParams();
            if(layout.alpha==alpha)return;
            layout.alpha=alpha;
            wm.updateViewLayout(this,layout);
        }

        private void drawEntranceFrame(float progress) {
            if(panel!=this||!isAttachedToWindow()){finishEntrance(false);return;}
            if(progress>=1f){finishEntrance(true);return;}
            entranceProgress=progress;
            if(enteringCards!=null){
                enteringCards.cardEntrance(entryDirection,progress);
            } else if(entryDirection==PanelEntrance.FADE) {
                // Apply our opacity directly to the surface without repainting the panel content.
                setEntranceOpacity(entranceOpacity());
            } else invalidate();
        }

        void finishEntrance(boolean complete) {
            if(entrance==null)return;
            entrance.cancel();
            entrance=null;
            if(enteringCards!=null){enteringCards.cardEntrance(PanelEntrance.NONE,1f);enteringCards=null;}
            if(panel==this&&isAttachedToWindow()) {
                if(entryDirection==PanelEntrance.FADE)setEntranceOpacity(1f);
                invalidate();
            }
            Runnable callback=finishKeyboard;
            finishKeyboard=null;
            if(complete&&panel==this&&isAttachedToWindow()) {
                main.removeCallbacks(drainPackageReads);main.post(drainPackageReads);
                if(callback!=null)callback.run();
                if(panelAppearanceDirty) {
                    main.removeCallbacks(applyPanelAppearance);
                    main.post(applyPanelAppearance);
                }
            }
        }

        String refreshLabel(boolean ready) {
            return compact ? (ready ? "↻" : "…") : (ready ? "Refresh" : "Updating");
        }

        void updateArchiveTimestampVisibility() {
            archiveTimestamp.setVisibility(compact || inSplitPicker() || hasViewer() ? View.GONE : View.VISIBLE);
            freezeButton.setVisibility(inSplitPicker()||filesPanel!=null||hasViewer()?View.GONE:View.VISIBLE);
            String archive=getString(R.string.sidebar_archive);
            headerActions[1].setTooltipText(compact ? archive+" · "+archiveTimestamp.getText() : archive);
        }

        void reflow(boolean landscape,int width) {
            // Width changes naturally resize each weighted button; rebind only when
            // crossing the comfortable two-column breakpoint, not each drag frame.
            boolean two=simple&&(horizontalSimple||width>=dp(324));
            if(simpleTwoColumns!=two){
                simpleTwoColumns=two;
                if(panel==this&&list!=null&&list.getAdapter() instanceof Rows)
                    ((Rows)list.getAdapter()).notifyDataSetChanged();
            }
            if(horizontalSimple)arrangeHorizontalFooter(width);
            if(simple)landscape=false;
            boolean desiredCompact=!simple&&prefs.getBoolean(Ui.COMPACT_PANEL,false);
            boolean inline=!searchAtBottom&&((landscape && width>=dp(450)) || (desiredCompact && width>=dp(440)));
            if(reflowed&&wide==landscape&&compact==desiredCompact&&inlineHeader==inline)return;
            reflowed=true;
            wide=landscape;
            compact=desiredCompact;
            inlineHeader=inline;
            setClipToOutline(!panelAppearance.floatingCards()&&(compact||simple));
            setPadding(compact?0:dp(12),compact?0:dp(12),compact?0:dp(12),compact?0:dp(12));
            setBackground(Ui.panelSurface(windowContext,colors,panelAppearance,compact||simple));
            boolean separated=panelAppearance.separateCards();
            list.setDivider(new android.graphics.drawable.ColorDrawable(compact&&!separated
                    ?PanelTones.blend(colors.bg,colors.outline,.26):android.graphics.Color.TRANSPARENT));
            list.setDividerHeight(dp(panelAppearance.floatingCards()?8:separated?10:compact?1:3));
            if(panelAppearance.floatingCards()){
                list.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                list.setCacheColorHint(android.graphics.Color.TRANSPARENT);
            }
            list.setPadding(dp(separated?6:0),dp(separated?4:0),dp(separated?6:0),dp(separated?4:0));
            // Keep the viewport clipped even for glass/separated cards. Drawing
            // outside a recycled ListView child can leave gaps on some ROMs.
            list.setClipToPadding(true);
            list.setClipChildren(true);
            header.setOrientation(inline?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
            brandBadge.setVisibility(wide||compact?View.GONE:View.VISIBLE);
            brandTitle.setVisibility(wide||compact?View.GONE:View.VISIBLE);
            titleBar.setGravity(Gravity.CENTER_VERTICAL | (compact ? Gravity.END : Gravity.START));
            for(int i=0;i<headerActions.length;i++) {
                View item=headerActions[i];
                final boolean refresh=i==headerActions.length-1;
                LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)item.getLayoutParams();
                lp.width=refresh&&!compact?dp(72):PanelButtonSize.pixels(windowContext,48);
                lp.height=PanelButtonSize.pixels(windowContext,48);
                lp.setMarginEnd(dp(refresh?0:compact?3:5));
                item.setLayoutParams(lp);
                if(refresh)((TextView)item).setText(refreshLabel(item.isEnabled()));
            }
            updateArchiveTimestampVisibility();
            LinearLayout.LayoutParams barLp=new LinearLayout.LayoutParams(inline?-2:-1,-2);
            if(inline) barLp.rightMargin=dp(6);
            titleBar.setLayoutParams(barLp);
            if(!horizontalSimple){
                LinearLayout.LayoutParams searchLp=new LinearLayout.LayoutParams(inline?0:-1,-2,inline?1:0);
                searchLp.topMargin=dp(inline?0:compact?3:7);
                searchBar.setLayoutParams(searchLp);
            }
            LinearLayout.LayoutParams clearLp=(LinearLayout.LayoutParams)clearSearch.getLayoutParams();
            clearLp.width=PanelButtonSize.pixels(windowContext,compact||simple?42:64);
            clearSearch.setLayoutParams(clearLp);
            clearSearch.setText(compact||simple?"×":"Clear");
            clearSearch.setTooltipText(compact||simple?"Clear search":null);
            gap(tabs,panelAppearance.floatingCards()?5:wide||compact?3:7);
            if (hiddenPanel != null) gap(hiddenPanel,wide||compact?3:7);
            gap(results,panelAppearance.floatingCards()?5:compact?0:wide?2:6);
            if(!horizontalSimple)gap(footer,panelAppearance.floatingCards()?5:buttonsAtTop?0:compact?0:wide?3:6);
            if(simple&&!horizontalSimple){
                modeButton.setText("Horizontal");
                modeButton.setContentDescription("Horizontal Simple");
                modeButton.setTooltipText("Horizontal Simple");
            }else{
                modeButton.setText(horizontalSimple?R.string.sidebar_go_full:compact?R.string.sidebar_go_simple:R.string.sidebar_go_compact);
                modeButton.setContentDescription(modeButton.getText());
                modeButton.setTooltipText(modeButton.getText());
                if(horizontalSimple)modeButton.setText("Full");
            }
            updateCompactVisibility();
        }

        private void arrangeHorizontalFooter(int width){
            boolean inline=width>=dp(335);
            if(horizontalFooter==null||horizontalFooter.getChildCount()>0&&horizontalFooterInline==inline)return;
            horizontalFooterInline=inline;
            if(searchBar.getParent() instanceof ViewGroup)((ViewGroup)searchBar.getParent()).removeView(searchBar);
            if(footer.getParent() instanceof ViewGroup)((ViewGroup)footer.getParent()).removeView(footer);
            horizontalFooter.removeAllViews();horizontalFooter.setOrientation(inline?HORIZONTAL:VERTICAL);
            if(inline){
                horizontalFooter.addView(searchBar,new LinearLayout.LayoutParams(0,-2,1));
                LinearLayout.LayoutParams f=new LinearLayout.LayoutParams(dp(174),-2);f.leftMargin=dp(4);
                horizontalFooter.addView(footer,f);
                for(int i=0;i<footer.getChildCount();i++){
                    LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)footer.getChildAt(i).getLayoutParams();
                    if(i!=2)lp.width=dp(38);lp.height=dp(42);footer.getChildAt(i).setLayoutParams(lp);
                }
            }else{
                horizontalFooter.addView(searchBar,new LinearLayout.LayoutParams(-1,-2));
                LinearLayout.LayoutParams f=new LinearLayout.LayoutParams(-1,-2);f.topMargin=dp(4);
                horizontalFooter.addView(footer,f);
            }
        }

        void updateCompactVisibility() {
            boolean mainPage=!inSplitPicker()&&filesPanel==null&&!hasViewer();
            boolean typing=compactSearchRequested||search!=null&&search.length()!=0;
            if(!hasViewer()) {
                titleBar.setVisibility(!compact&&!simple&&!inSplitPicker()?View.VISIBLE:View.GONE);
                View grip=searchBar.getChildAt(0);
                grip.setVisibility(compact||simple?View.GONE:View.VISIBLE);
                searchBar.setVisibility(filesPanel==null&&(!compact||!mainPage||typing)?View.VISIBLE:View.GONE);
                tabs.setVisibility(!compact&&(!simple||horizontalSimple)&&!inSplitPicker()?View.VISIBLE:View.GONE);
            }
            compactGrip.setVisibility((compact||horizontalSimple)&&mainPage?View.VISIBLE:View.GONE);
            updateCompactHeader();
        }

        private void updateShortcutVisibilityButton(){
            if(shortcutVisibility==null)return;
            boolean show=PanelPreferences.showAppShortcuts(prefs);
            String action=show?"Hide app shortcuts":"Show app shortcuts";
            shortcutVisibility.setSelected(show);
            setControlGlyph(shortcutVisibility,show?R.drawable.ic_app_shortcuts:R.drawable.ic_app_shortcuts_hidden);
            shortcutVisibility.setContentDescription(action);
            shortcutVisibility.setTooltipText(action+" · hold to refresh app shortcuts");
        }

        private void updateAiButton(){
            if(aiButton==null)return;
            boolean on=SemanticModels.panelEnabled(SidebarService.this);
            aiButton.setSelected(on);
            int ink=on?colors.onAccent:colors.text;
            aiButton.setTextColor(ink);
            Ui.ripple(aiButton,Ui.styled(windowContext,on?colors.accent:colors.surface,
                    panelAppearance.radius(18),colors.outline,panelAppearance.style),ink);
            aiButton.setPadding(0,0,0,0);
            String label="AI semantic search "+(on?"on":"off")+". Hold to refresh all search indexes.";
            aiButton.setContentDescription(label);aiButton.setTooltipText(label);
        }

        private void syncRunningControlRow(){
            if((!panelAppearance.floatingCards()&&!horizontalSimple)||runningControls==null)return;
            boolean visible=recentSummary!=null&&recentSummary.getVisibility()==View.VISIBLE
                    ||!horizontalSimple&&closeAllApps!=null&&closeAllApps.getVisibility()==View.VISIBLE;
            runningControls.setVisibility(visible?View.VISIBLE:View.GONE);
        }

        private void updateCompactHeader(){
            boolean mainPage=!inSplitPicker()&&filesPanel==null&&!hasViewer();
            boolean hasCompactTabs=compact&&mainPage&&searchKey.isEmpty()&&!runningEntries.isEmpty();
            quickLinks.setVisibility(mainPage?View.VISIBLE:View.GONE);
            if(screenAiButton!=null)screenAiButton.setVisibility(mainPage&&running&&!searchOnly&&ScreenAiPrefs.enabled(SidebarService.this)?View.VISIBLE:View.GONE);
            endSession.setVisibility(mainPage&&UseOnceSession.hasActive(SidebarService.this)?View.VISIBLE:View.GONE);
            compactTabs.setVisibility(hasCompactTabs?View.VISIBLE:View.GONE);
            autoLinks.setVisibility(simple?View.GONE:View.VISIBLE);
            compactTitle.setVisibility((simple||compact)&&mainPage&&!hasCompactTabs?View.VISIBLE:View.GONE);
            if(simple){compactTitle.setText(searchKey.isEmpty()?"EdgeSwitch":"Search results");simpleRefresh.setVisibility(mainPage?View.VISIBLE:View.GONE);}
            if(compact&&mainPage) {
                String heading=searchKey.isEmpty()?"Recents":"Search results";
                if(!TextUtils.equals(compactTitle.getText(),heading))compactTitle.setText(heading);
            }
            if(hasCompactTabs){
                compactTabStyle(compactRecent,selected!=RUNNING_TAB);
                compactTabStyle(compactRunning,selected==RUNNING_TAB);
            }
        }

        private void compactTabStyle(TextView tab,boolean active){
            if(tab.getTag()!=null&&tab.isSelected()==active)return;
            tab.setTag(Boolean.TRUE);
            tab.setSelected(active);
            int fg=active?colors.onAccent:colors.text;
            tab.setTextColor(fg);
            Ui.ripple(tab,Ui.shape(windowContext,active?colors.accent:colors.surface,panelAppearance.radius(23)),fg);
            tab.setPadding(dp(3),dp(4),dp(3),dp(4));
        }

        private void gap(View child,int pixels) {
            LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)child.getLayoutParams();
            p.topMargin=dp(pixels);
            child.setLayoutParams(p);
        }

        @Override protected void onMeasure(int w,int h) {
            if(actions!=null) actions.limit=SidebarGeometry.menuLimit(MeasureSpec.getSize(h),dp(wide?130:260));
            if (hiddenPanel != null) {
                ScrollView rows = (ScrollView) hiddenPanel.getChildAt(1);
                int count = ((LinearLayout)rows.getChildAt(0)).getChildCount();
                ViewGroup.LayoutParams lp = rows.getLayoutParams();
                lp.height = Math.min(Math.min(count,wide ? 2 : 3)*Math.max(PanelButtonSize.pixels(windowContext,48),AppIconSize.pixels(windowContext,26)),
                        Math.max(dp(48),MeasureSpec.getSize(h)/4));
            }
            super.onMeasure(w,h);
        }

        void openKeyboardOnce(EditText editor) {
            if(compact&&editor==search) {
                compactSearchRequested=true;
                updateCompactVisibility();
            }
            if(panel!=this||editor==null)return;
            pendingEditor=editor;
            keyboardDeadline=android.os.SystemClock.uptimeMillis()+5000;
            keyboardAttempts=0;
            main.removeCallbacks(showLaunchKeyboard);
            main.post(showLaunchKeyboard);
        }

        void toggleKeyboard() {
            EditText editor=tagEditor!=null?tagEditor:search;
            if(panel!=this||editor==null||!editor.isAttachedToWindow()) return;
            if(keyboardVisible()) {
                cancelKeyboardRequest();
                if(Build.VERSION.SDK_INT>=30) {
                    WindowInsetsController controller=editor.getWindowInsetsController();
                    if(controller!=null) {
                        controller.hide(WindowInsets.Type.ime());
                        return;
                    }
                }
                hideKeyboard();
            } else {
                openKeyboardOnce(editor);
            }
        }

        private boolean keyboardVisible() {
            WindowInsets insets=getRootWindowInsets();
            if(Build.VERSION.SDK_INT>=30) return insets!=null&&insets.isVisible(WindowInsets.Type.ime());
            Rect visible=new Rect();
            getWindowVisibleDisplayFrame(visible);
            Point display=new Point();
            wm.getDefaultDisplay().getRealSize(display);
            int nav=insets!=null?insets.getStableInsetBottom():0;
            return SidebarImePolicy.legacyVisible(display.y,visible.bottom,nav,dp(80));
        }

        private void refreshKeyboardButton(boolean showing) {
            if(keyboardButton==null) return;
            CharSequence label=getText(showing?R.string.sidebar_hide_keyboard:R.string.sidebar_show_keyboard);
            keyboardButton.setContentDescription(label);
            keyboardButton.setTooltipText(label);
        }

        private void onKeyboardVisibility(boolean showing) {
            refreshKeyboardButton(showing);
            if(showing&&pendingEditor!=null&&pendingEditor.isFocused())cancelKeyboardRequest();
            if(showing&&compactSearchRequested)compactImeSeen=true;
            if(showing && !refreshedForKeyboard) {
                removeCallbacks(refreshForKeyboard);
                post(refreshForKeyboard);
            } else if(!showing) {
                removeCallbacks(refreshForKeyboard);
                if(compactImeSeen) {
                    compactImeSeen=false;
                    compactSearchRequested=false;
                    updateCompactVisibility();
                }
            }
        }

        @Override public WindowInsets onApplyWindowInsets(WindowInsets insets) {
            if(Build.VERSION.SDK_INT>=30) {
                onKeyboardVisibility(insets.isVisible(WindowInsets.Type.ime()));
                fitAfterInsets();
            }
            return super.onApplyWindowInsets(insets);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if(pendingEditor!=null){main.removeCallbacks(showLaunchKeyboard);main.post(showLaunchKeyboard);}
            if(Build.VERSION.SDK_INT>=33) {
                backDispatcher=findOnBackInvokedDispatcher();
                if(backDispatcher!=null) {
                    backCallback=()->post(()->systemBack(this));
                    backDispatcher.registerOnBackInvokedCallback(
                            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,backCallback);
                }
            }
            if(Build.VERSION.SDK_INT<30) getViewTreeObserver().addOnGlobalLayoutListener(legacyLayout);
            else {
                setWindowInsetsAnimationCallback(new android.view.WindowInsetsAnimation.Callback(
                        android.view.WindowInsetsAnimation.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                    @Override public WindowInsets onProgress(WindowInsets insets,
                            List<android.view.WindowInsetsAnimation> animations) {return insets;}
                    @Override public void onEnd(android.view.WindowInsetsAnimation animation) {
                        if((animation.getTypeMask()&WindowInsets.Type.ime())!=0)fitAfterInsets();
                    }
                });
                requestApplyInsets();
            }
        }

        @Override public void onWindowFocusChanged(boolean focused) {
            super.onWindowFocusChanged(focused);
            if(focused&&pendingEditor!=null){main.removeCallbacks(showLaunchKeyboard);main.post(showLaunchKeyboard);}
            if(focused && !refreshedForKeyboard && keyboardVisible()) onKeyboardVisibility(true);
            if(panel==this&&webPane!=null&&webPane.getVisibility()==View.VISIBLE) syncWebFallback(list==null?0:list.getCount());
        }

        @Override protected void onDetachedFromWindow() {
            if(Build.VERSION.SDK_INT>=33 && backDispatcher!=null && backCallback!=null) {
                backDispatcher.unregisterOnBackInvokedCallback(backCallback);
                backDispatcher=null;
                backCallback=null;
            }
            cancelResize(false);
            finishEntrance(false);
            openWork=null;
            cancelKeyboardRequest();
            if(Build.VERSION.SDK_INT<30 && getViewTreeObserver().isAlive())
                getViewTreeObserver().removeOnGlobalLayoutListener(legacyLayout);
            removeCallbacks(fitKeyboard);
            removeCallbacks(refreshForKeyboard);
            super.onDetachedFromWindow();
        }

        @Override protected void dispatchDraw(android.graphics.Canvas canvas) {
            super.dispatchDraw(canvas);
            resizeMarks.setColor(resizing?colors.accent:PanelTones.blend(colors.panel,colors.outline,.68));
            resizeMarks.setStrokeWidth(dp(2));
            resizeMarks.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            float x=getWidth()/2f,y=getHeight()/2f,margin=dp(compact?3:5),length=dp(13);
            if(compact) {
                if(compactGrip.getVisibility()==View.VISIBLE)
                    canvas.drawLine(x-length,dp(7),x+length,dp(7),resizeMarks);
                return;
            }
            canvas.drawLine(x-length,margin,x+length,margin,resizeMarks);
            canvas.drawLine(x-length,getHeight()-margin,x+length,getHeight()-margin,resizeMarks);
            canvas.drawLine(margin,y-length,margin,y+length,resizeMarks);
            canvas.drawLine(getWidth()-margin,y-length,getWidth()-margin,y+length,resizeMarks);
        }

        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
            super.onSizeChanged(w,h,oldW,oldH);
            if(Build.VERSION.SDK_INT>=29) {
                // When stretched flush with a screen edge, reserve only the visible side grips.
                // Leave the rest of the panel edge available for Android's Back gesture.
                int depth=Math.min(w/2,dp(11)), reach=Math.min(h/2,dp(23)), mid=h/2;
                setSystemGestureExclusionRects(java.util.Arrays.asList(
                        new Rect(0,mid-reach,depth,mid+reach),
                        new Rect(w-depth,mid-reach,w,mid+reach)));
            }
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            // Reserve only the padded rim; never take an ongoing list scroll, tab, or text gesture.
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN && panel==this){
                finishEntrance(true);
                cancelKeyboardRequest();
            }
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN && panel==this && !keyboardVisible()) {
                resizeEdges=SidebarResize.hit(e.getX(),e.getY(),getWidth(),getHeight(),dp(compact?4:11),dp(compact?16:32));
                if(resizeEdges!=0) {
                    WindowManager.LayoutParams lp=(WindowManager.LayoutParams)getLayoutParams();
                    originalGravity=lp.gravity; originalX=lp.x; originalY=lp.y;
                    originalW=lp.width; originalH=lp.height;
                    resizeScreen=safeSize();
                    resizeStart=panelFrame(lp,resizeScreen);
                    resizePointer=e.getPointerId(0);
                    resizeX=e.getRawX(); resizeY=e.getRawY();
                    return true;
                }
            }
            return super.onInterceptTouchEvent(e);
        }

        private void cancelResize(boolean restore) {
            if(resizeStart==null)return;
            boolean active=resizing;
            resizeStart=null;
            resizing=false;
            if(active)invalidate();
            if(!active||!restore||panel!=this||!isAttachedToWindow())return;
            WindowManager.LayoutParams lp=(WindowManager.LayoutParams)getLayoutParams();
            lp.gravity=originalGravity;
            lp.x=originalX; lp.y=originalY; lp.width=originalW; lp.height=originalH;
            normalHeight=originalH;
            reflow(SidebarGeometry.widePanel(resizeScreen.x,resizeScreen.y,dp(510))&&lp.width>=dp(352),lp.width);
            try { wm.updateViewLayout(this,lp); } catch(IllegalArgumentException ignored) {}
        }

        private boolean resizeTouch(MotionEvent e) {
            int type=e.getActionMasked();
            if(type==MotionEvent.ACTION_CANCEL||type==MotionEvent.ACTION_POINTER_DOWN
                    ||e.getPointerId(0)!=resizePointer||panel!=this) {
                cancelResize(true);
                return true;
            }
            Point size=resizeScreen; // Configuration changes cancel the in-progress drag.
            if(type==MotionEvent.ACTION_MOVE||type==MotionEvent.ACTION_UP) {
                int dx=Math.round(e.getRawX()-resizeX),dy=Math.round(e.getRawY()-resizeY);
                int slop=ViewConfiguration.get(windowContext).getScaledTouchSlop();
                if(!resizing && (((resizeEdges&(SidebarResize.LEFT|SidebarResize.RIGHT))!=0&&Math.abs(dx)>slop)
                        ||((resizeEdges&(SidebarResize.TOP|SidebarResize.BOTTOM))!=0&&Math.abs(dy)>slop))) {
                    resizing=true;
                    invalidate();
                }
                if(resizing) {
                    SidebarResize.Frame next=SidebarResize.drag(resizeStart,resizeEdges,dx,dy,size.x,size.y,
                            dp(horizontalSimple?300:simple?218:296),dp(300));
                    WindowManager.LayoutParams lp=(WindowManager.LayoutParams)getLayoutParams();
                    SidebarResize.Frame current=panelFrame(lp,size);
                    if(next.left!=current.left||next.top!=current.top
                            ||next.width!=current.width||next.height!=current.height) {
                        setPanelFrame(lp,next);
                        normalHeight=next.height;
                        reflow(SidebarGeometry.widePanel(size.x,size.y,dp(510))&&lp.width>=dp(352),lp.width);
                        try {wm.updateViewLayout(this,lp);}
                        catch(IllegalArgumentException ignored) {cancelResize(false);return true;}
                    }
                    if(type==MotionEvent.ACTION_UP) {
                        if(next.left!=resizeStart.left||next.top!=resizeStart.top
                                ||next.width!=resizeStart.width||next.height!=resizeStart.height) {
                            savePanelFrame(this,lp,size);
                            announceForAccessibility(getString(R.string.sidebar_resized));
                        } else cancelResize(true);
                    }
                }
                if(type==MotionEvent.ACTION_UP) cancelResize(false);
            }
            return true;
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if(resizeStart!=null) return resizeTouch(e);
            if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
                // Let the user reach Appearance controls without dismissing the previewable panel.
                if(AppearanceActivity.showing())return true;
                // An edge Back gesture can start outside this overlay. Do not dismiss the
                // whole panel on that initial down event before Android delivers Back.
                if(!prefs.getBoolean(PanelPreferences.BACK_NAVIGATION,true) || !hasPanelSubpage())
                    post(()->{if(panel==this)closePanel();});
                return true;
            }
            return super.onTouchEvent(e);
        }
        @Override public boolean dispatchTouchEvent(MotionEvent event){
            // Finish a partially drawn stack before handling a real tap/swipe.
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN&&enteringCards!=null)finishEntrance(true);
            if(panel==this&&(event.getActionMasked()==MotionEvent.ACTION_DOWN
                    ||event.getActionMasked()==MotionEvent.ACTION_UP))noteSidebarUse();
            return super.dispatchTouchEvent(event);
        }
        @Override public boolean dispatchKeyEvent(KeyEvent e) {
            if(this==panel&&e.getAction()==KeyEvent.ACTION_DOWN)noteSidebarUse();
            if(this==panel&&search!=null&&search.hasFocus()
                    &&(e.getKeyCode()==KeyEvent.KEYCODE_ENTER||e.getKeyCode()==KeyEvent.KEYCODE_NUMPAD_ENTER)){
                if(e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled())submitPanelSearch();
                return true;
            }
            if (e.getKeyCode() == KeyEvent.KEYCODE_BACK || e.getKeyCode() == KeyEvent.KEYCODE_ESCAPE) {
                if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled())
                    post(() -> systemBack(this));
                return true;
            }
            return super.dispatchKeyEvent(e);
        }
    }
    static final class Entry {
        final ComponentName name;
        final String label,key,searchLabel,searchPackage,infoPackage;
        final SystemPages.Page page;
        final SettingsSearch.AppPage appPage;
        final String[] aliases;
        final String settingsPath;
        final boolean disabled;
        final SearchAction action;
        final WebRecents.Item web;
        final boolean archived,phoneHistory;
        Entry(SearchArchive.Item item) {
            archived=true;phoneHistory=item.engine==null;
            web=phoneHistory?null:new WebRecents.Item(item.engine,item.query,item.stamp);
            action=null;name=null;page=null;infoPackage=null;appPage=null;aliases=null;
            disabled=false;label=item.query;key=(phoneHistory?"phone-history:":"web-archive:"+item.engine.id+":")+label;
            searchLabel="";searchPackage="";settingsPath="";
        }
        Entry(WebRecents.Item item) {
            archived=false;phoneHistory=false;
            web=item; action=null; name=null; page=null; infoPackage=null; appPage=null; aliases=null;
            disabled=false; label=item.query; key="web-recent:"+item.engine.id+":"+item.query;
            searchLabel="";searchPackage="";settingsPath="";
        }
        Entry(ComponentName n,String s,boolean d) {
            archived=false;phoneHistory=false;
            web=null; action=null; name=n; label=s; key=n.flattenToString(); disabled=d; page=null; infoPackage=null; aliases=null; appPage=null;
            searchLabel=SearchRank.key(s);
            searchPackage=SearchRank.key(n.getPackageName());settingsPath="";
        }
        Entry(SystemPages.Page p,String stableSettingsId) {
            archived=false;phoneHistory=false;
            web=null; action=null; name=null;page=p;infoPackage=null;appPage=null;label=p.title;key="settings:"+stableSettingsId;disabled=false;
            searchLabel=SearchRank.key(label);searchPackage="";
            settingsPath=p.parent==null?"":SearchRank.key(p.parent+" "+label);
            aliases=new String[p.aliases.length];
            for(int i=0;i<aliases.length;i++) aliases[i]=SearchRank.key(p.aliases[i]);
        }
        Entry(String appLabel,String pkg,SettingsSearch.AppPage destination) {
            archived=false;phoneHistory=false;
            web=null; action=null; name=null;page=null;infoPackage=pkg;appPage=destination;label=appLabel+" · "+destination.title;
            key=destination==SettingsSearch.AppPage.INFO?"info:"+pkg:"app-settings:"+destination.name()+":"+pkg;
            disabled=false;
            searchLabel=SearchRank.key(appLabel);searchPackage=SearchRank.key(pkg);aliases=null;settingsPath="";
        }
        Entry(SearchAction a) { this(a,false); }
        Entry(SearchAction a,boolean frozen) {
            archived=false;phoneHistory=false;
            web=null; action=a; name=null; page=null; infoPackage=null; appPage=null; aliases=null;
            disabled=frozen; key=a.key; label=a.label; searchLabel=SearchRank.key(label);
            searchPackage=SearchRank.key(a.owner); settingsPath="";
        }
        boolean isSetting(boolean hasTerm){
            return page!=null||hasTerm&&appPage!=null||action!=null&&action.appFeature;
        }
        int match(String query,String infoQuery) {
            return match(SearchRank.query(query),SearchRank.query(infoQuery));
        }
        int match(SearchRank.Query query,SearchRank.Query infoQuery) {
            if(action!=null){
                if(action.bulkAction()==FreezerBulkAction.DEFROST && ("unfreeze all".equals(query.key)||"thaw all".equals(query.key)))
                    return 0;
                return action.appFeature?action.featureRank(query)
                        :ContactSearchPolicy.shortcutRank(query,searchLabel,searchPackage);
            }
            if(page!=null) return SettingsSearch.withParent(query,searchLabel,aliases,settingsPath);
            if(infoPackage!=null) return infoQuery==null?SearchRank.NO_MATCH:infoQuery.score(searchLabel,searchPackage);
            return query.score(searchLabel,searchPackage);
        }
    }
    private static String presentationPackage(Entry item){
        return item.name!=null?item.name.getPackageName():item.action!=null?item.action.packageName:null;
    }
    private PanelPackageState.State presentationState(Entry item){
        String pkg=presentationPackage(item);
        if(pkg==null||pkg.isEmpty())return null;
        PanelPackageState.State state=packagePresentation.get(pkg);
        if(state==null)requestPackagePresentation(pkg,item.disabled);
        return state;
    }
    private boolean currentlyDisabled(Entry item){
        return PanelPackageState.disabled(presentationState(item),item.disabled);
    }
    private final class Rows extends BaseAdapter {
        private List<Entry> timeline;
        private List<Entry> entries;
        private List<String> pins;
        private final boolean pickingSplit,reversed,scopeSimple,scopeCompact;
        private final int scopeTab;
        private final String scopeQuery,scopeFolder;
        private int profilePrefix;
        private final Map<Entry,Integer> runningRows=new HashMap<>();
        Rows(List<Entry> e,List<String> p,boolean split){this(e,p,split,0);}
        Rows(List<Entry> e,List<String> p,boolean split,int prefix) {
            timeline=e; pins=p; pickingSplit=split; reversed=bottomUpSearch()&&!panel.horizontalSimple;profilePrefix=prefix;
            scopeSimple=panel.simple;scopeCompact=panel.compact;scopeTab=selected;
            scopeQuery=searchKey;scopeFolder=pinnedFolderId;
            rebuildRecentOrder();
        }
        boolean sameScope(Rows other){
            return pickingSplit==other.pickingSplit&&reversed==other.reversed
                    &&scopeSimple==other.scopeSimple&&scopeCompact==other.scopeCompact&&scopeTab==other.scopeTab
                    &&TextUtils.equals(scopeQuery,other.scopeQuery)&&TextUtils.equals(scopeFolder,other.scopeFolder);
        }
        private final Object orderRefresh=new Object(),viewRefresh=new Object();
        void replaceFrom(Rows next){
            if(horizontalShelfVisible()){
                timeline=next.timeline;pins=next.pins;profilePrefix=next.profilePrefix;notificationBadges=next.notificationBadges;
                rebuildRecentOrder();super.notifyDataSetChanged();return;
            }
            int position=list.getFirstVisiblePosition();
            View first=list.getChildAt(0);
            int offset=first==null?list.getPaddingTop():first.getTop();
            String key=position>=0&&position<getCount()?getItem(position).key:null;
            timeline=next.timeline;pins=next.pins;profilePrefix=next.profilePrefix;
            notificationBadges=next.notificationBadges;
            rebuildRecentOrder();
            super.notifyDataSetChanged();
            if(getCount()>0){
                int anchor=-1;
                if(key!=null)for(int i=0;i<getCount();i++)if(key.equals(getItem(i).key)){anchor=i;break;}
                if(anchor>=0){
                    // ListView's ordinary data-change sync preserves this position
                    // automatically. Reposition only when the app actually moved.
                    if(anchor!=position)list.setSelectionFromTop(anchor,offset-list.getPaddingTop());
                }else if(key!=null)list.setSelectionFromTop(Math.min(position,getCount()-1),offset-list.getPaddingTop());
                else if(reversed)list.setSelection(scopeSimple&&panel.runningFirst&&!smartSearch.scoped()?0:getCount()-1);
            }
        }
        @Override public void notifyDataSetChanged(){
            RecentSwipeList owner=list;
            if(owner!=null&&owner.getAdapter()==this){
                whenRowsSettled(owner,viewRefresh,()->{
                    if(list==owner&&owner.getAdapter()==this)super.notifyDataSetChanged();
                });
            }else super.notifyDataSetChanged();
        }
        void updatePins(List<String> p) { pins=p; notifyDataSetChanged(); }
        int runningCount(){return runningRows.size();}
        int runningAt(int index){return runningRows.getOrDefault(getItem(index),RecentTaskState.NOT_RUNNING);}
        void updateRunningOrder(){
            RecentSwipeList owner=list;
            if(owner==null||owner.getAdapter()!=this)return;
            whenRowsSettled(owner,orderRefresh,()->{
                if(list==owner&&owner.getAdapter()==this){updateRunningOrderNow();updateRecentSummary();}
            });
        }
        void updateRunningOrderNow(){
            List<Entry> previous=entries;
            Map<Entry,Integer> oldRunning=new HashMap<>(runningRows);
            rebuildRecentOrder();
            if(!previous.equals(entries)||!oldRunning.equals(runningRows))super.notifyDataSetChanged();
        }
        private void rebuildRecentOrder(){
            entries=timeline;
            runningRows.clear();
            if(pickingSplit||(!recentTaskListVisible()&&!runningSearchVisible())||recentTasks.isEmpty())return;
            java.util.Set<String> marked=new java.util.HashSet<>();
            List<Entry> first=!smartSearch.scoped()&&(selected==1||panel.simple)&&panel.runningFirst
                    ?new ArrayList<>(timeline.subList(0,profilePrefix)):null;
            for(int index=0;index<timeline.size();index++){
                Entry entry=timeline.get(index);
                String target=entry.name!=null?entry.name.getPackageName()
                        :AppLaunch.recentTarget(prefs,entry.key);
                Integer live=target==null?null:recentTasks.get(target);
                if(live==null||live==RecentTaskState.NOT_RUNNING||currentlyDisabled(entry)||!marked.add(target))continue;
                runningRows.put(entry,live);
                if(first!=null&&index>=profilePrefix)first.add(entry);
            }
            if(first!=null&&first.size()>profilePrefix){
                // Simple's green-dot group belongs at the visible top, including
                // bottom-up search layouts whose adapter order is reversed.
                if(panel.simple&&reversed){
                    List<Entry> rest=new ArrayList<>();
                    for(Entry entry:timeline)if(!runningRows.containsKey(entry))rest.add(entry);
                    rest.addAll(first.subList(profilePrefix,first.size()));
                    entries=rest;
                }else{
                    for(Entry entry:timeline.subList(profilePrefix,timeline.size()))
                        if(!runningRows.containsKey(entry))first.add(entry);
                    entries=first;
                }
            }
        }
        @Override public int getCount() { return entries.size(); }
        @Override public Entry getItem(int index) { return entries.get(reversed?entries.size()-1-index:index); }
        @Override public long getItemId(int index) { return index; }
        @Override public int getViewTypeCount() { return 4; }
        private boolean quickRow(int index){
            return !pickingSplit && (panel==null||!panel.simple) && getItem(index).name!=null
                    &&(windowFloatingReady||windowSplitReady);
        }
        @Override public int getItemViewType(int index) {
            Entry entry=getItem(index);
            List<SearchAction> actions=!pickingSplit&&entry.name!=null
                    ?shortcutGroups().get(entry.name.getPackageName()):null;
            // Separate the actual row hierarchies so variable-height cards
            // can reuse matching views without inheriting incompatible layouts.
            boolean roomy=panelAppearance.floatingCards()||actions!=null&&!actions.isEmpty();
            return (quickRow(index)?1:0)+(roomy?2:0);
        }
        private Map<String,Integer> notificationBadges=java.util.Collections.emptyMap();
        void readNotificationBadges(){
            notificationBadges=pickingSplit?java.util.Collections.emptyMap()
                    :PanelNotifications.counts(SidebarService.this);
        }
        int notificationCount(Entry entry){
            return entry.name==null?0:notificationBadges.getOrDefault(entry.name.getPackageName(),0);
        }
        void bindNotificationBadge(Row row,Entry entry){
            int count=notificationCount(entry);
            row.notificationBadge.setVisibility(count>0?View.VISIBLE:View.GONE);
            row.notificationBadge.setOnClickListener(count>0?v->showNotificationPreview(entry):null);
            row.notificationBadge.setContentDescription(count>0?displayName(entry)+": "+count
                    +(count==1?" active notification":" active notifications")+". View notifications.":null);
            textIfChanged(row.notificationBadge,count>99?"99+":String.valueOf(count));
        }
        private boolean currentlyDisabled(Entry item){return SidebarService.this.currentlyDisabled(item);}
        @Override public View getView(int index,View recycled,ViewGroup parent) {
            boolean quick=quickRow(index);
            int iconStep=AppIconSize.step(windowContext);
            PanelRowLayout layout=PanelRowLayout.selected(windowContext);
            boolean simple=panel!=null&&panel.simple&&!pickingSplit;
            Entry e = getItem(index);
            List<SearchAction> appShortcuts=!pickingSplit&&e.name!=null?shortcutGroups().get(e.name.getPackageName()):null;
            // Keep the established layout for ordinary rows; give shortcut-bearing rows the whole card width.
            boolean roomy=panelAppearance.floatingCards()||appShortcuts!=null&&!appShortcuts.isEmpty();
            Row row = recycled instanceof Row && ((Row)recycled).quick==quick
                    && ((Row)recycled).layout==layout&&((Row)recycled).simple==simple
                    && ((Row)recycled).roomy==roomy
                    ? (Row)recycled : new Row(quick,iconStep,layout,simple,roomy);
            row.swipeEntryKey=e.key;
            row.applyIconSize(iconStep);
            row.setTranslationX(0);row.setTranslationY(0);
            String label=displayName(e);
            textIfChanged(row.label,label);
            bindNotificationBadge(row,e);
            boolean savedSearch=e.archived||e.web!=null||e.phoneHistory;
            row.label.setTextColor(savedSearch?colors.savedSearch:colors.text);
            row.detail.setTextColor(savedSearch?colors.savedSearch:colors.sub);
            boolean disabled=currentlyDisabled(e);
            row.bindShortcuts(appShortcuts,e,disabled);
            long launched=selected==1&&!pickingSplit&&searchKey.isEmpty()
                    &&(!simple||panel.horizontalSimple||simpleRecentKeys.contains(e.key))?recentStamp(e):0;
            String launchTime=formatRecentLaunch(launched);
            textIfChanged(row.launchTime,launchTime.replace('\n',' '));
            row.launchTime.setContentDescription(launchTime.isEmpty()?null
                    :getString(R.string.recent_launch_description,launchTime.replace('\n',' ')));
            row.launchTime.setVisibility(launchTime.isEmpty()?View.GONE:View.VISIBLE);
            long duration=selected==1&&!pickingSplit&&searchKey.isEmpty()?recentDurations.getOrDefault(e.key,0L):0L;
            String elapsed=duration==0?"":formatRecentDuration(Math.abs(duration));
            row.launchDuration.setMaxLines(duration<0?2:1);
            textIfChanged(row.launchDuration,duration<0?"Last use\n"+elapsed:elapsed);
            row.launchDuration.setContentDescription(elapsed.isEmpty()?null
                    :getString(R.string.recent_duration_description,elapsed));
            row.launchDuration.setVisibility(elapsed.isEmpty()?View.GONE:View.VISIBLE);
            row.launchTimes.setVisibility(launchTime.isEmpty()&&elapsed.isEmpty()?View.GONE:View.VISIBLE);
            List<String> resultTags=searchKey.isEmpty()||pickingSplit?java.util.Collections.emptyList()
                    :tagSnapshot.getOrDefault(e.key,java.util.Collections.emptyList());
            row.tags.setVisibility(resultTags.isEmpty()?View.GONE:View.VISIBLE);
            textIfChanged(row.tags,resultTags.isEmpty()?"":"Tags: "+TextUtils.join(" · ",resultTags));
            String kind = e.action!=null ? e.action.detail+(disabled?" · App frozen":"") : disabled ? "Disabled app" : e.page != null
                    ? SystemPages.detail(e.page) : e.infoPackage != null ? "Android Settings" : e.web!=null?e.web.engine.label+" search":e.phoneHistory?"Phone search":"";
            if(kind==null)kind="Android Settings";
            int live=runningAt(index);
            String runningText=live==RecentTaskState.FOREGROUND?"In foreground":live==RecentTaskState.IN_MEMORY?"Running in background":"";
            row.running.setVisibility(runningText.isEmpty()||disabled?View.GONE:View.VISIBLE);
            boolean reason=!runningText.isEmpty()&&!disabled&&!pickingSplit&&e.name!=null
                    &&FreezeControls.greenDot(SidebarService.this);
            row.running.setOnLongClickListener(reason?v->{showFreezeReason(e);return true;}:null);
            row.running.setLongClickable(reason);
            row.running.setImportantForAccessibility(reason?View.IMPORTANT_FOR_ACCESSIBILITY_YES
                    :View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.running.setContentDescription(reason?"Why is "+label+" still awake? Touch and hold.":null);
            if(!runningText.isEmpty()&&!disabled)kind=runningText;
            if(pickingSplit && inSplitPicker()) {
                String blocked=splitBlock(e);
                if(blocked!=null) kind=blocked;
                row.setAlpha(blocked==null?1f:.57f);
            } else row.setAlpha(1f);
            if(!pickingSplit&&semanticOnly.contains(e.key))kind=kind.isEmpty()?"Meaning match":kind+" · Meaning match";
            boolean pin = pins.contains(e.key);
            textIfChanged(row.detail,pin ? kind.isEmpty() ? "Pinned" : kind + " · Pinned" : kind);
            row.detail.setVisibility(!pin && kind.isEmpty() ? View.GONE : View.VISIBLE);
            if(quick) {
                boolean splitReady=windowSplitReady;
                boolean floatingReady=canFloat(e);
                if(layout==PanelRowLayout.MENU) {
                    row.more.setVisibility(splitReady||floatingReady?View.VISIBLE:View.GONE);
                    row.more.setContentDescription("Window actions for "+label);
                    row.more.setOnClickListener(splitReady||floatingReady?v->showWindowMenu(e):null);
                } else {
                    row.split.setVisibility(splitReady?View.VISIBLE:View.GONE);
                    row.split.setContentDescription(splitReady?"Split screen with "+label:null);
                    row.split.setOnClickListener(splitReady?v->beginSplit(e,false):null);
                    row.floating.setVisibility(floatingReady?View.VISIBLE:View.GONE);
                    row.floating.setContentDescription(floatingReady?"Open "+label+" in floating window":null);
                    row.floating.setOnClickListener(floatingReady?v->openFloatingApp(e):null);
                    row.commands.setVisibility(splitReady||floatingReady?View.VISIBLE:View.GONE);
                }
            }
            boolean editTags=!pickingSplit && !searchKey.isEmpty() && e.web==null && !e.archived;
            boolean editSaved=!pickingSplit && e.web!=null;
            row.tagButton.setVisibility((editTags||editSaved) ? View.VISIBLE : View.GONE);
            textIfChanged(row.tagButton,editSaved?"↖":"Tags");
            row.tagButton.setTextSize(editSaved?18+PanelButtonSize.selected(windowContext)*2:12+PanelButtonSize.selected(windowContext));
            row.tagButton.setContentDescription(editSaved?"Edit saved web search: "+label:editTags?"Tags for "+label:null);
            row.tagButton.setOnClickListener(editSaved?v->editSavedWeb(e):editTags?v->showResultTagChoices(e):null);
            boolean first = index == 0, last = index == getCount()-1;
            int position = (first ? 1 : 0) | (last ? 2 : 0);
            boolean flush=panel!=null&&panel.compact&&!pickingSplit;
            boolean horizontal=horizontalShelfVisible();
            position|=flush?4:0;position|=horizontal?8:0;
            if (!Integer.valueOf(position).equals(row.getTag())) {
                row.setTag(position);
                row.setElevation(panelAppearance.separateCards()?dp(3):0);
                row.setBackground(horizontal?Ui.styled(windowContext,colors.bg,22,colors.outline,panelAppearance.style):
                        panelAppearance.separateCards()?Ui.cardSurface(windowContext,colors,panelAppearance):
                        flush?new android.graphics.drawable.ColorDrawable(colors.bg):panelAppearance.style==0
                        ? Ui.segmented(windowContext,colors.bg,22,8,first,last)
                        : Ui.styled(windowContext,colors.bg,panelAppearance.radius(18),colors.outline,panelAppearance.style));
            }
            bindPanelIcon(row,e);
            row.icon.setContentDescription(e.name==null&&e.page==null?null:(disabled?"Frozen icon: ":e.page!=null?"Settings icon: ":"App icon: ")+label);
            if(disabled) row.icon.setColorFilter(PanelPreferences.FROZEN_FILTER);
            else row.icon.clearColorFilter();
            boolean setting = e.page != null||e.web!=null||e.phoneHistory;
            if(setting!=row.iconInset){
                if(setting&&row.iconContainerBackground==null)
                    row.iconContainerBackground=Ui.shape(windowContext,colors.container,13);
                row.icon.setBackground(setting?row.iconContainerBackground:null);
                row.iconInset=setting;
            }
            row.applyIconPadding(row.icon.getLayoutParams().width);
            return row;
        }
    }
    private long recentStamp(Entry e){
        return e.web!=null?e.web.stamp:RecentLaunchTime.parse(prefs.getString(RecentLaunchTime.key(e.key),null));
    }
    private String formatRecentDuration(long millis){
        int seconds=(int)(millis/1000L);
        if(seconds<1)return getString(R.string.recent_duration_under_second);
        if(seconds<60)return getString(R.string.recent_duration_seconds,seconds);
        if(seconds<3600)return getString(R.string.recent_duration_minutes,seconds/60,seconds%60);
        return getString(R.string.recent_duration_hours,seconds/3600,(seconds%3600)/60);
    }

    private String formatRecentLaunch(long launched) {
        long now=System.currentTimeMillis();
        int minutes=RecentLaunchTime.minutes(launched,now);
        if(minutes==RecentLaunchTime.UNKNOWN)return "";
        if(minutes==0)return getString(R.string.recent_launch_now);
        if(minutes>0)return getResources().getQuantityString(R.plurals.recent_launch_minutes,minutes,minutes);
        String time=android.text.format.DateFormat.getTimeFormat(windowContext).format(new java.util.Date(launched));
        java.time.ZoneId zone=java.time.ZoneId.systemDefault();
        java.time.LocalDate day=RecentLaunchTime.day(launched,zone);
        java.time.LocalDate today=RecentLaunchTime.day(now,zone);
        if(day.equals(today))return time;
        int fields=android.text.format.DateUtils.FORMAT_SHOW_DATE|android.text.format.DateUtils.FORMAT_ABBREV_MONTH
                |(day.getYear()==today.getYear()?android.text.format.DateUtils.FORMAT_NO_YEAR
                :android.text.format.DateUtils.FORMAT_SHOW_YEAR);
        return android.text.format.DateUtils.formatDateTime(windowContext,launched,fields)+"\n"+time;
    }

    // Resource and PackageManager icon resolution can block on Binder or
    // decode large app assets. Bind text immediately and load only visible row
    // artwork on a short-lived bounded worker, not on the layout thread.
    private java.util.concurrent.ThreadPoolExecutor panelIconWorker;
    private int panelIconEpoch;
    private void cancelPanelIcons(boolean clearCache){
        ++panelIconEpoch;
        if(panelIconWorker!=null){panelIconWorker.shutdownNow();panelIconWorker=null;}
        if(clearCache)nativeIconStates.evictAll();
    }
    private Drawable cachedIcon(String key){
        Drawable.ConstantState state=nativeIconStates.get(key);
        if(state!=null)try{return state.newDrawable().mutate();}
        catch(RuntimeException invalid){nativeIconStates.remove(key);}
        return null;
    }
    private void paintPanelIcon(Row row,Entry entry,Drawable image){
        if(resultAvatars==null)resultAvatars=new ResultAvatars(this);
        resultAvatars.bind(row.icon,entry.action,image);
    }
    private void bindPanelIcon(Row row,Entry entry){
        final Panel owner=panel;
        final IconPacks.Pack pack=iconPack;
        final String key=(pack==null?"":"pack:"+IconPacks.selected(this)+":")+nativeIconKey(entry);
        // For a normal app row the already painted, immutable cache identity is
        // sufficient. Never bypass ResultAvatars for contacts or shortcuts:
        // their separate private-grant checks must always run on rebinding.
        Drawable.ConstantState state=nativeIconStates.get(key);
        if(entry.name!=null&&entry.action==null&&state!=null&&state==row.paintedIconState
                &&TextUtils.equals(key,row.paintedIconKey)&&row.paintedIconEpoch==panelIconEpoch)return;
        row.paintedIconState=null;row.paintedIconKey=null;
        if(row.iconWork!=null){row.iconWork.cancel(false);row.iconWork=null;}
        final int token=++row.iconToken,epoch=panelIconEpoch;
        Drawable hit=cachedIcon(key);
        if(hit!=null){
            paintPanelIcon(row,entry,hit);
            rememberPaintedIcon(row,entry,key,epoch);return;
        }
        // Generic web/settings glyphs have no expensive external resources.
        if(entry.name==null&&entry.page==null&&entry.infoPackage==null
                &&(entry.action==null||entry.action.packageName==null)){
            paintPanelIcon(row,entry,loadNativeIcon(entry));return;
        }
        Drawable placeholder=windowContext.getDrawable(R.drawable.ic_tune).mutate();
        placeholder.setTint(colors.onContainer);
        paintPanelIcon(row,entry,placeholder);
        requestPanelIcon(row,entry,owner,pack,key,token,epoch);
    }
    private void requestPanelIcon(Row row,Entry entry,Panel owner,IconPacks.Pack pack,String key,int token,int epoch){
        if(panel!=owner||row.iconToken!=token||panelIconEpoch!=epoch||iconPack!=pack)return;
        if(panelIconWorker==null)panelIconWorker=new java.util.concurrent.ThreadPoolExecutor(1,1,0L,
                java.util.concurrent.TimeUnit.MILLISECONDS,new java.util.concurrent.ArrayBlockingQueue<>(32),
                r->new Thread(r,"EdgeSwitch visible icons"));
        panelIconWorker.purge();
        try{
            row.iconWork=panelIconWorker.submit(()->{
                Drawable image=null;
                if(pack!=null){
                    if(entry.name!=null)image=pack.resolve(entry.name.getPackageName(),entry.name.getClassName());
                    else if(entry.infoPackage!=null)image=pack.resolve(entry.infoPackage,null);
                    else if(entry.action!=null)image=pack.resolve(entry.action.packageName,null);
                }
                if(image==null)image=loadNativeIcon(entry);
                final Drawable result=image;
                main.post(()->{
                    if(panel!=owner||panelIconEpoch!=epoch||iconPack!=pack||result==null)return;
                    rememberNativeIcon(key,entry,result);
                    // Recycled rows must never receive a different app's icon.
                    if(row.iconToken==token){row.iconWork=null;paintPanelIcon(row,entry,result);
                        rememberPaintedIcon(row,entry,key,epoch);}
                });
            });
        }catch(java.util.concurrent.RejectedExecutionException full){
            // At most visible rows retry; scrolling or closing invalidates tokens.
            row.postDelayed(()->{
                if(row.isAttachedToWindow())requestPanelIcon(row,entry,owner,pack,key,token,epoch);
            },80);
        }
    }
    private void rememberPaintedIcon(Row row,Entry entry,String key,int epoch){
        if(entry.name==null||entry.action!=null)return;
        row.paintedIconState=nativeIconStates.get(key);row.paintedIconKey=key;row.paintedIconEpoch=epoch;
    }
    private final Map<String,String> nativeIconOwners=new HashMap<>();
    private final android.util.LruCache<String,Drawable.ConstantState> nativeIconStates=
            new android.util.LruCache<String,Drawable.ConstantState>(64){
                @Override protected void entryRemoved(boolean evicted,String key,Drawable.ConstantState old,Drawable.ConstantState replacement){
                    if(replacement==null)nativeIconOwners.remove(key);
                }
            };
    private void rememberNativeIcon(String key,Entry entry,Drawable image){
        Drawable.ConstantState state=image.getConstantState();if(state==null)return;
        String pkg=presentationPackage(entry);
        if(pkg==null)pkg=entry.infoPackage;
        nativeIconOwners.put(key,pkg);
        nativeIconStates.put(key,state);
    }
    private void invalidatePackageIcons(String pkg){
        if(pkg==null){nativeIconStates.evictAll();return;}
        // Cache holds at most 64 entries, including icon-pack variants.
        for(String key:new ArrayList<>(nativeIconOwners.keySet()))
            if(pkg.equals(nativeIconOwners.get(key)))nativeIconStates.remove(key);
    }
    private String nativeIconKey(Entry entry) {
        return entry.name!=null?"app:"+entry.key+":"+entry.disabled
                :entry.page!=null||entry.action!=null&&entry.action.appFeature?"route:"+entry.key
                :entry.infoPackage!=null?"pkg:"+entry.infoPackage
                :entry.action!=null&&entry.action.packageName!=null?"pkg:"+entry.action.packageName
                :entry.web!=null?"glyph:web":"glyph:tune";
    }
    private Drawable nativeIcon(Entry entry) {
        String key=nativeIconKey(entry);
        Drawable cached=cachedIcon(key);
        if(cached!=null)return cached;
        Drawable fresh=loadNativeIcon(entry);
        if(fresh!=null)rememberNativeIcon(key,entry,fresh);
        return fresh;
    }
    private Drawable loadNativeIcon(Entry entry) {
        PackageManager pm=getPackageManager();
        if(entry.page!=null){
            Drawable deviceIcon=SystemSettingsIndex.nativeIcon(windowContext,entry.page);
            if(deviceIcon!=null)return deviceIcon;
        }
        if(entry.action!=null&&entry.action.appFeature){
            try{
                Intent route=entry.action.publicIntent();
                ComponentName component=route==null?null:route.getComponent();
                if(component!=null){
                    ActivityInfo info=pm.getActivityInfo(component,AppLaunch.MATCH_INACTIVE);
                    if(info.icon!=0){
                        Drawable nativeFeature=pm.getDrawable(info.packageName,info.icon,info.applicationInfo);
                        if(nativeFeature!=null)return nativeFeature;
                    }
                }
            }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){}
        }
        String pkg=entry.name!=null?entry.name.getPackageName()
                :entry.infoPackage!=null?entry.infoPackage
                :entry.action!=null?entry.action.packageName:null;
        if(pkg==null) {
            Drawable glyph=windowContext.getDrawable(entry.web==null?R.drawable.ic_tune:R.drawable.ic_web_recent).mutate();
            glyph.setTint(colors.onContainer);
            return glyph;
        }
        if(!entry.disabled&&entry.name!=null) try {
            return pm.getActivityIcon(entry.name);
        } catch(PackageManager.NameNotFoundException|RuntimeException unavailable) {}
        if(entry.name!=null) try {
            android.content.pm.ActivityInfo info=pm.getActivityInfo(entry.name,AppLaunch.MATCH_INACTIVE);
            // Read the declared resource even when the launcher component is disabled.
            int icon=info.getIconResource();
            if(icon!=0) {
                Drawable original=pm.getDrawable(pkg,icon,info.applicationInfo);
                if(original!=null)return original;
            }
            return info.loadIcon(pm);
        } catch(PackageManager.NameNotFoundException|RuntimeException unavailable) {}
        try {
            android.content.pm.ApplicationInfo info=pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
            return info.loadIcon(pm);
        } catch(PackageManager.NameNotFoundException|RuntimeException unavailable) {
            return pm.getDefaultActivityIcon();
        }
    }

    private static void textIfChanged(TextView view,CharSequence text){
        if(!TextUtils.equals(view.getText(),text))view.setText(text);
    }

    private final class Row extends LinearLayout {
        final TextView notificationBadge;
        final TextView label,detail,tags,tagButton,running,launchTime,launchDuration,more;
        final LinearLayout launchTimes,commands,shortcuts;
        private Future<?> iconWork;
        private int iconToken;
        private String swipeEntryKey;
        private int paintedIconEpoch;
        private String paintedIconKey;
        private Drawable.ConstantState paintedIconState;
        private List<SearchAction> boundShortcuts;
        private String boundApp,boundQuery;
        private boolean boundFrozen,boundTwo;
        private final List<LinearLayout> shortcutLines=new ArrayList<>();
        private final List<TextView> shortcutButtons=new ArrayList<>();
        private TextView shortcutMore;
        final ImageView icon;
        final View split,floating;
        final boolean quick,simple,roomy;
        int iconStep;
        private final LinearLayout iconBand,copyColumn;
        private boolean iconInset;
        private Drawable iconContainerBackground;
        final PanelRowLayout layout;

        Row(boolean quick,int iconStep,PanelRowLayout layout,boolean simple,boolean roomy) {
            super(windowContext);
            this.quick=quick;this.simple=simple;this.roomy=roomy;
            this.iconStep=iconStep;
            this.layout=layout;
            boolean grouped=layout==PanelRowLayout.GROUPED;
            int align=simple?Gravity.CENTER_HORIZONTAL:grouped?Gravity.LEFT:Gravity.RIGHT;
            int iconSize=AppIconSize.scaled(dp(simple?(panel!=null&&panel.horizontalSimple?76:50):34),iconStep);
            int rowButton=PanelButtonSize.pixels(windowContext,48);
            boolean floatingStyle=panelAppearance.floatingCards();
            int verticalPadding=dp((floatingStyle?8:3)+PanelButtonSize.selected(windowContext));
            setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            setOrientation(simple||roomy?VERTICAL:HORIZONTAL);
            setGravity(simple?Gravity.CENTER_HORIZONTAL:Gravity.CENTER_VERTICAL);
            setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            setPadding(dp(floatingStyle?10:8),verticalPadding,dp(floatingStyle?10:8),verticalPadding);
            LinearLayout mainRow=this;
            if(roomy&&!simple){
                mainRow=new LinearLayout(windowContext);
                mainRow.setOrientation(HORIZONTAL);
                mainRow.setGravity(Gravity.CENTER_VERTICAL);
                addView(mainRow,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
            }
            setMinimumHeight(Math.max(dp(44),rowButton+2*verticalPadding));

            iconBand=mainRow;
            LinearLayout copy=new LinearLayout(windowContext);
            copyColumn=copy;
            copy.setOrientation(VERTICAL);
            copy.setGravity(align);
            LinearLayout title=new LinearLayout(windowContext);
            title.setGravity(align|Gravity.CENTER_VERTICAL);
            label=Ui.label(windowContext,"",13+PanelButtonSize.selected(windowContext),colors.text);
            Ui.emphasize(label);
            label.setMaxLines(2);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setGravity(align);
            running=Ui.label(windowContext,"●",12,colors.night?0xff55ef91:0xff138341);
            running.setGravity(Gravity.CENTER);
            running.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            title.addView(running,new LayoutParams(dp(17),LayoutParams.WRAP_CONTENT));
            title.addView(label,new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
            copy.addView(title,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));

            detail=Ui.label(windowContext,"",12,colors.sub);
            detail.setGravity(align);
            detail.setMaxLines(2);
            detail.setEllipsize(TextUtils.TruncateAt.END);
            copy.addView(detail);
            tags=Ui.label(windowContext,"",11,colors.accent);
            tags.setGravity(align);
            tags.setMaxLines(2);
            tags.setEllipsize(TextUtils.TruncateAt.END);
            copy.addView(tags);

            launchTimes=new LinearLayout(windowContext);
            launchTimes.setGravity(align|Gravity.TOP);
            launchTime=Ui.label(windowContext,"",11,colors.sub);
            launchTime.setMaxWidth(dp(110));
            launchDuration=Ui.label(windowContext,"",11,colors.sub);
            launchDuration.setMaxWidth(dp(85));
            launchDuration.setPadding(dp(6),0,0,0);
            launchDuration.setEllipsize(TextUtils.TruncateAt.END);
            launchTimes.addView(launchTime,new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
            launchTimes.addView(launchDuration,new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
            copy.addView(launchTimes,new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));

            tagButton=PanelButtonSize.action(windowContext,"Tags",false,colors);
            tagButton.setSingleLine(true);
            tagButton.setPadding(dp(4),0,dp(4),0);
            tagButton.setFocusable(false);
            if(quick||simple)copy.addView(tagButton,new LayoutParams(LayoutParams.WRAP_CONTENT,rowButton));
            else mainRow.addView(tagButton,new LayoutParams(rowButton,rowButton));

            shortcuts=new LinearLayout(windowContext);
            shortcuts.setOrientation(VERTICAL);
            shortcuts.setVisibility(View.GONE);
            if(!roomy)copy.addView(shortcuts,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));

            commands=new LinearLayout(windowContext);
            commands.setOrientation(grouped?HORIZONTAL:VERTICAL);
            commands.setGravity(Gravity.CENTER_VERTICAL);
            if(quick&&layout!=PanelRowLayout.MENU) {
                split=grouped?labelledWindowAction(R.drawable.ic_row_split,"Split screen"):rowWindowAction(R.drawable.ic_row_split);
                floating=grouped?labelledWindowAction(R.drawable.ic_row_floating,"Floating window"):rowWindowAction(R.drawable.ic_row_floating);
                commands.addView(split,new LayoutParams(grouped?0:rowButton,rowButton,grouped?1:0));
                LayoutParams second=new LayoutParams(grouped?0:rowButton,rowButton,grouped?1:0);
                if(grouped)second.leftMargin=dp(4);
                else second.topMargin=dp(5);
                commands.addView(floating,second);
                if(grouped){if(!roomy)copy.addView(commands,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));}
                else mainRow.addView(commands,new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
            } else {
                split=null;
                floating=null;
            }
            if(quick&&layout==PanelRowLayout.MENU) {
                more=PanelButtonSize.action(windowContext,"⋯",false,colors);
                more.setTextSize(20);
                more.setPadding(0,0,0,0);
                more.setFocusable(false);
                mainRow.addView(more,new LayoutParams(rowButton,rowButton));
            } else more=null;

            LayoutParams copySize=simple?new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT)
                    :new LayoutParams(0,LayoutParams.WRAP_CONTENT,1);
            if(!simple){
                if(!grouped||!quick)copySize.leftMargin=dp(6);
                copySize.rightMargin=dp(8);
            }
            mainRow.addView(copy,copySize);
            icon=new ImageView(windowContext);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if(simple){
                LayoutParams iconParams=new LayoutParams(iconSize,iconSize);
                iconParams.bottomMargin=dp(5);
                mainRow.addView(icon,0,iconParams);
            }else mainRow.addView(icon,new LayoutParams(iconSize,iconSize));

            notificationBadge=Ui.label(windowContext,"",12,colors.onAccent);
            notificationBadge.setGravity(Gravity.CENTER);
            notificationBadge.setBackground(new android.graphics.drawable.InsetDrawable(
                    Ui.shape(windowContext,colors.accent,12),dp(9),dp(10),dp(9),dp(10)));
            notificationBadge.setFocusable(false);
            notificationBadge.setVisibility(View.GONE);
            mainRow.addView(notificationBadge,new LayoutParams(dp(48),dp(44)));
            if(roomy){
                LayoutParams shortcutSize=new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
                shortcutSize.topMargin=dp(2);
                addView(shortcuts,shortcutSize);
                if(quick&&grouped&&layout!=PanelRowLayout.MENU){
                    LayoutParams windowSize=new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
                    windowSize.topMargin=dp(6);
                    addView(commands,windowSize);
                }
            }
        }

        void applyIconSize(int step){
            if(iconStep==step)return;
            iconStep=step;
            // Layout width is re-evaluated against actual current panel width
            // in onMeasure, including the adjacent visible controls.
            requestLayout();
        }
        private void applyIconPadding(int size){
            int inset=iconInset?Math.min(AppIconSize.scaled(dp(8),iconStep),Math.max(0,size/4)):0;
            if(icon.getPaddingLeft()!=inset)icon.setPadding(inset,inset,inset,inset);
        }
        @Override protected void onMeasure(int widthSpec,int heightSpec){
            int requested=AppIconSize.scaled(dp(simple?(panel!=null&&panel.horizontalSimple?76:50):34),iconStep);
            int rowWidth=View.MeasureSpec.getSize(widthSpec);
            int use=requested;
            if(View.MeasureSpec.getMode(widthSpec)!=View.MeasureSpec.UNSPECIFIED&&rowWidth>0){
                int available=Math.max(1,rowWidth-getPaddingLeft()-getPaddingRight());
                if(iconBand!=this)available=Math.max(1,available-iconBand.getPaddingLeft()-iconBand.getPaddingRight());
                int occupied=0;
                if(!simple){
                    for(int i=0;i<iconBand.getChildCount();i++){
                        View child=iconBand.getChildAt(i);
                        if(child==icon||child.getVisibility()==GONE)continue;
                        android.view.ViewGroup.LayoutParams params=child.getLayoutParams();
                        if(params instanceof LinearLayout.LayoutParams){
                            LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)params;
                            occupied+=p.leftMargin+p.rightMargin;
                            // The weighted text column is accounted for separately.
                            if(child!=copyColumn){
                                if(p.width>0)occupied+=p.width;
                                else if(child==commands)occupied+=PanelButtonSize.pixels(windowContext,48);
                                else occupied+=Math.max(0,child.getMeasuredWidth());
                            }
                        }
                    }
                }
                use=AppIconSize.fitted(requested,available,occupied,simple?0:Math.min(dp(64),available/3));
            }
            ViewGroup.LayoutParams params=icon.getLayoutParams();
            if(params.width!=use||params.height!=use){params.width=use;params.height=use;}
            applyIconPadding(use);
            super.onMeasure(widthSpec,heightSpec);
        }

        void bindShortcuts(List<SearchAction> actions,Entry app,boolean frozen){
            String query=searchKey;
            boolean two=!simple||panel!=null&&panel.simpleTwoColumns;
            if(boundShortcuts==actions&&TextUtils.equals(boundApp,app.key)
                    &&TextUtils.equals(boundQuery,query)&&boundFrozen==frozen&&boundTwo==two)return;
            boundShortcuts=actions;boundApp=app.key;boundQuery=query;boundFrozen=frozen;boundTwo=two;
            // Reuse the row's small fixed shortcut view pool across recycled
            // owners, rather than repeatedly allocating and inflating buttons
            // during fast scrolling. Only width configuration changes rebuild it.
            if(!shortcutButtons.isEmpty()&&shortcutButtons.get(0).getLayoutParams().width!=(two?0:LayoutParams.MATCH_PARENT)){
                shortcuts.removeAllViews();shortcutLines.clear();shortcutButtons.clear();shortcutMore=null;
            }
            shortcuts.setVisibility(actions==null||actions.isEmpty()?View.GONE:View.VISIBLE);
            List<SearchAction> ordered=actions==null?java.util.Collections.emptyList():actions;
            if(!query.isEmpty()&&!ordered.isEmpty()){
                ordered=new ArrayList<>(ordered);
                Map<SearchAction,Integer> ranks=new HashMap<>();
                for(SearchAction a:ordered)ranks.put(a,SearchRank.score(query,SearchRank.key(a.label),""));
                ordered.sort((a,b)->Integer.compare(ranks.get(a),ranks.get(b)));
            }
            final int limit=Math.min(4,ordered.size());
            for(int i=shortcutButtons.size();i<limit;i++){
                int index=two?i/2:i;
                LinearLayout line;
                if(index==shortcutLines.size()){
                    line=new LinearLayout(windowContext);line.setOrientation(HORIZONTAL);
                    LayoutParams p=new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
                    p.topMargin=dp(7);shortcutLines.add(line);
                    shortcuts.addView(line,shortcutMore==null?shortcuts.getChildCount():shortcuts.getChildCount()-1,p);
                }else line=shortcutLines.get(index);
                TextView button=PanelButtonSize.action(windowContext,"",false,colors);
                button.setTextSize(14+PanelButtonSize.selected(windowContext));
                button.setMinHeight(dp(44));button.setMaxLines(2);
                button.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
                button.setEllipsize(TextUtils.TruncateAt.END);button.setPadding(dp(8),dp(4),dp(8),dp(4));
                button.setFocusable(false);
                LayoutParams placement=new LayoutParams(two?0:LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT,two?1:0);
                if(two&&i%2==1)placement.leftMargin=dp(7);
                line.addView(button,placement);shortcutButtons.add(button);
            }
            for(int i=0;i<shortcutButtons.size();i++){
                TextView button=shortcutButtons.get(i);
                boolean visible=i<limit;
                button.setVisibility(visible?View.VISIBLE:View.GONE);
                if(visible){
                    final SearchAction action=ordered.get(i);
                    textIfChanged(button,action.label);
                    button.setContentDescription(action.label+" · "+app.label+" shortcut");
                    button.setOnClickListener(v->open(new Entry(action,frozen)));
                }else{
                    button.setOnClickListener(null);button.setContentDescription(null);
                    textIfChanged(button,"");
                }
            }
            int visibleLines=two?(limit+1)/2:limit;
            for(int i=0;i<shortcutLines.size();i++)
                shortcutLines.get(i).setVisibility(i<visibleLines?View.VISIBLE:View.GONE);
            if(ordered.size()>limit&&shortcutMore==null){
                shortcutMore=PanelButtonSize.action(windowContext,"More shortcuts",false,colors);
                shortcutMore.setTextSize(14+PanelButtonSize.selected(windowContext));shortcutMore.setMinHeight(dp(44));shortcutMore.setFocusable(false);
                LayoutParams size=new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
                size.topMargin=dp(7);shortcuts.addView(shortcutMore,size);
            }
            if(shortcutMore!=null){
                shortcutMore.setVisibility(ordered.size()>limit?View.VISIBLE:View.GONE);
                shortcutMore.setOnClickListener(ordered.size()>limit?v->showItemMenu(app):null);
            }
        }

        private TextView labelledWindowAction(int drawable,String caption) {
            TextView button=PanelButtonSize.action(windowContext,caption,false,colors);
            button.setTextSize(11);
            button.setSingleLine(true);
            button.setEllipsize(TextUtils.TruncateAt.END);
            button.setPadding(dp(4),0,dp(4),0);
            button.setCompoundDrawablesRelativeWithIntrinsicBounds(drawable,0,0,0);
            button.setCompoundDrawablePadding(dp(3));
            button.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(colors.text));
            button.setFocusable(false);
            return button;
        }

        private ImageView rowWindowAction(int drawable) {
            ImageView button=new ImageView(windowContext);
            button.setImageResource(drawable);
            button.setImageTintList(android.content.res.ColorStateList.valueOf(colors.text));
            button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            button.setPadding(dp(6),dp(6),dp(6),dp(6));
            button.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf((colors.text&0x00ffffff)|0x25000000),
                    new android.graphics.drawable.InsetDrawable(Ui.shape(windowContext,colors.container,12),dp(3)),null));
            button.setFocusable(false);
            return button;
        }
    }
}
