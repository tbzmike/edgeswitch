package fr.neamar.kiss.freeform;

import za.co.edgeswitch.sidebar.AppIconSize;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import za.co.edgeswitch.sidebar.MainActivity;
import za.co.edgeswitch.sidebar.R;

/**
 * Explicitly started only for managed freeform sessions. Controls are small, separate overlays;
 * the application content remains the real Android task. No screen capture or accessibility
 * service. Reconciliation is paused when the screen is off/locked and ends when no tasks remain.
 */
public final class FreeformOverlayService extends Service {
    public static final int OPEN_FAILED = 0, OPEN_VERIFIED = 1, OPEN_UNVERIFIED = 2, OPEN_AMBIGUOUS = -2;
    private static final String CHANNEL = "smart-native-freeform";
    private static final int NOTIFICATION_ID = 20615;
    private static final String STOP = "fr.neamar.kiss.freeform.RESTORE_AND_STOP";
    private static final AtomicInteger PENDING_OPEN = new AtomicInteger();
    private static final java.util.concurrent.atomic.AtomicLong OPEN_GENERATION = new java.util.concurrent.atomic.AtomicLong();
    private int latestStartId;
    private static volatile java.lang.ref.WeakReference<FreeformOverlayService> active =
            new java.lang.ref.WeakReference<>(null);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final List<View> overlays = new ArrayList<>();
    private final java.util.Map<Integer, LiveMiniWindow> miniatures = new java.util.LinkedHashMap<>();
    private final java.util.Map<Integer, NativeTaskClient.Task> hiddenMiniatures = new java.util.LinkedHashMap<>();
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener appLockChanged=(prefs,key)->{
        redactLivePreviews();
        signature="";
        requestRefresh();
    };
    private boolean protectedPreview(NativeTaskClient.Task task){
        return za.co.edgeswitch.sidebar.AppLockController.suppressPreview(this,task.pkg);
    }
    private void redactLivePreviews(){
        for(int id:new ArrayList<>(miniatures.keySet())){
            LiveMiniWindow window=miniatures.get(id);
            if(window!=null&&protectedPreview(window.task))removeMiniature(id);
        }
    }

    /** A UI projection of one verified task. The task handle never leaves this process. */
    public static final class HiddenMiniature {
        public final CharSequence label;
        public final Drawable icon;
        private final NativeTaskClient.Task task;

        private HiddenMiniature(NativeTaskClient.Task task, CharSequence label, Drawable icon) {
            this.task = task;
            this.label = label;
            this.icon = icon;
        }
    }

    // Called on the application's main thread only, while opening the sidebar by its handle.
    public static java.util.List<HiddenMiniature> listHiddenMiniatures() {
        FreeformOverlayService service = active.get();
        if (service == null || service.destroyed || service.stopping || !service.isScreenReady())
            return java.util.Collections.emptyList();
        if (!service.screenReady) service.observeScreenState(false);
        java.util.List<HiddenMiniature> items = new ArrayList<>();
        for (NativeTaskClient.Task task : service.hiddenMiniatures.values())
            items.add(new HiddenMiniature(task, service.nativeLabel(task), service.nativeIcon(task)));
        return items;
    }

    public static boolean showHiddenMiniature(HiddenMiniature item) {
        FreeformOverlayService service = active.get();
        if (item == null || service == null || service.destroyed || service.stopping || !service.isScreenReady())
            return false;
        NativeTaskClient.Task current = service.hiddenMiniatures.get(item.task.id);
        if (current == null || !FreeformTaskPolicy.same(item.task.id, item.task.component,
                current.id, current.component) || current.user != item.task.user) return false;
        service.operate(current, "showMiniature", null);
        return true;
    }

    private final java.util.Map<Integer, Decoration> decorations = new java.util.HashMap<>();
    private final java.util.Map<View, android.graphics.Point> overlayOrigins = new java.util.IdentityHashMap<>();
    private GestureRun activeGesture;
    private boolean normalizeOnRefresh = true;
    private boolean framesRequired = true;
    private int pendingNormalizationRetries;
    private final Rect lastDisplayArea=new Rect();
    private boolean visibilityPending=true;
    private static long homeUntil;
    // Only an explicit Home delivery may authorize parking the last verified
    // managed fullscreen task even if the ROM keeps that task focused.
    private NativeTaskClient.Task lastMaximized;
    private NativeTaskClient.Task maximizing;
    private NativeTaskClient.Task homeTarget;
    public static void onHomePressed(Context context){
        FreeformOverlayService service=active.get();
        if(service!=null&&!service.destroyed){
            NativeTaskClient.Task target = service.maximizing != null ? service.maximizing : service.lastMaximized;
            if(target!=null){
                homeUntil=SystemClock.elapsedRealtime()+10000;
                service.homeTarget=target;
            }
            service.requestRefresh();
        }
        else if(FreeformSession.hasJournal(context))resumeIfNeeded(context);
    }
    static void onHomeWindowObserved(){
        FreeformOverlayService service=active.get();
        if(service!=null&&!service.destroyed&&service.lastMaximized!=null
                &&SystemClock.elapsedRealtime()>=homeUntil){
            // An observed Home window is not an explicit key event. It must
            // still satisfy the normal focused-Home gate on the worker.
            homeUntil=SystemClock.elapsedRealtime()+6000;
            service.requestRefresh();
        }
    }
    static void nativeWindowFocusChanged() {
        FreeformOverlayService service = active.get();
        if (service != null && service.hasOverlappingNativeWindows && !service.busy && service.dragging == 0)
            service.requestRefresh();
    }

    static void editableFocused(int display,String pkg){
        FreeformOverlayService service=active.get();
        if(service==null||service.destroyed||service.busy||service.stopping||!LiveWindowInput.recentInput())return;
        for(LiveMiniWindow mini:service.miniatures.values()){
            if(!mini.dead&&!mini.miniature&&mini.task.display==display&&mini.task.pkg.equals(pkg)){
                service.operate(mini.task,"nativeInput",null);return;
            }
        }
    }
    static void previewVisibilityRestored() {
        FreeformOverlayService service=active.get();
        if (service!=null && !service.destroyed) service.requestRefresh();
    }
    static void temporaryVisibilityChanged(){
        FreeformOverlayService service=active.get();
        if(service!=null&&!service.destroyed){
            if(TemporaryFloatingVisibility.hidden())
                for(LiveMiniWindow mini:service.miniatures.values())mini.input.cancel();
            service.visibilityPending=true;
            service.requestRefresh();
        }
    }
    private final Runnable poll = this::refresh;
    private FreeformSession.Snapshot previousWindowState;
    private long previousWindowGeneration;
    private long liveLaunchWatchUntil;
    private long periodicDeadline;
    private final Runnable periodicPoll=this::periodicRefresh;
    private void periodicRefresh(){
        if (!screenReady || destroyed || stopping) return;
        if(LiveWindowInput.recentInput() && SystemClock.elapsedRealtime() >= liveLaunchWatchUntil
                && SystemClock.elapsedRealtime()<periodicDeadline){
            main.postDelayed(periodicPoll,250);return;
        }
        refresh();
    }
    private Context windowContext;
    private BubbleFolder folder;
    private WindowManager wm;
    private boolean destroyed, busy, refreshing, stopping, receiverRegistered;
    private volatile boolean screenReady;
    private volatile long screenEpoch;
    public static final String KEEP_LIVE_SCREEN_OFF="keep_live_windows_screen_off";
    public static boolean keepLiveScreenOff(Context context){
        return context.getSharedPreferences("sidebar",Context.MODE_PRIVATE).getBoolean(KEEP_LIVE_SCREEN_OFF,false);
    }
    private int dragging;
    private long lastOpen;
    private String signature = "";
    private int reuseCompletedGestureTask = -1;
    // Some builds report screen-on before keyguard is dismissed, then do not
    // deliver USER_PRESENT promptly. Follow only that wake, never poll asleep.
    private static final long[] WAKE_CHECK_DELAYS = {150, 250, 500, 1000, 2000, 4000, 4000};
    private int wakeCheck;
    private boolean checkingWake;
    private DisplayManager displayManager;
    private final Runnable checkWake = () -> observeScreenState(false);
    private final DisplayManager.DisplayListener displayEvents = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) {}
        @Override public void onDisplayRemoved(int id) {}
        @Override public void onDisplayChanged(int id) {
            if (id != Display.DEFAULT_DISPLAY || destroyed || stopping) return;
            Display display = displayManager == null ? null : displayManager.getDisplay(id);
            if (display != null && display.getState() == Display.STATE_ON && !screenReady)
                beginWakeCheck();
        }
    };
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_CLOSE_SYSTEM_DIALOGS.equals(intent.getAction())) {
                if ("homekey".equals(intent.getStringExtra("reason"))) onHomePressed(context);
                return;
            }
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) observeScreenState(true);
            else beginWakeCheck();
        }
    };

    /** This is an ordinary user-granted Android overlay permission, not silently granted by root. */
    public static void askPermission(Context context, Runnable basicLaunch) {
        new AlertDialog.Builder(context)
                .setTitle(R.string.freeform_overlay_title)
                .setMessage(R.string.freeform_overlay_explanation)
                .setPositiveButton(R.string.freeform_allow_controls, (dialog, which) -> {
                    try {
                        context.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + context.getPackageName())));
                        Toast.makeText(context, R.string.freeform_permission_retry, Toast.LENGTH_LONG).show();
                    } catch (RuntimeException unavailable) {
                        Toast.makeText(context, R.string.freeform_control_failed, Toast.LENGTH_LONG).show();
                    }
                })
                .setNeutralButton(R.string.freeform_basic_launch, (dialog, which) -> basicLaunch.run())
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    /** Called on the visible launcher before handing control to another app. */
    public static boolean prepare(Context context) {
        if (!Settings.canDrawOverlays(context)) return false;
        PENDING_OPEN.incrementAndGet();
        OPEN_GENERATION.incrementAndGet();
        try {
            context.startForegroundService(new Intent(context, FreeformOverlayService.class));
            return true;
        } catch (RuntimeException failure) {
            PENDING_OPEN.decrementAndGet();
            return false;
        }
    }

    /** Balance a successfully prepared launch when its exact frozen target cannot be enabled. */
    public static void cancelPreparedOpen(){
        PENDING_OPEN.decrementAndGet();
        FreeformOverlayService service=active.get();
        if(service!=null)service.main.post(service::requestRefresh);
    }

    /** Called by the existing app-launch worker; no repeated start on verification failure. */
    static boolean floatExact(Context c,NativeTaskClient.Task t){
        if(!prepare(c))return false;
        try { return FreeformSession.floatExact(c,t,displayArea(c)); }
        finally {
            PENDING_OPEN.decrementAndGet();
            FreeformOverlayService service=active.get();
            if(service!=null)service.main.post(service::requestRefresh);
        }
    }

    public static int openManaged(Context context, ComponentName component) {
        return openManaged(context,component,false);
    }

    /** Use the upstream session for both expanded and miniature modes. */
    public static int openManaged(Context context, ComponentName component, boolean miniature) {
        try {
            Rect area=displayArea(context);
            FreeformSession.OpenResult result = FreeformSession.open(context, component, area, true, miniature);
            if (miniature && result == FreeformSession.OpenResult.VERIFIED
                    && !FreeformSession.minimizeSelected(context,component,area)) return OPEN_UNVERIFIED;
            switch (result) {
                case REVEALED_MINIATURE:
                case VERIFIED: return OPEN_VERIFIED;
                case REQUESTED_UNVERIFIED: return OPEN_UNVERIFIED;
                case AMBIGUOUS: return OPEN_AMBIGUOUS;
                default: return OPEN_FAILED;
            }
        } catch (RuntimeException failure) {
            return OPEN_FAILED;
        } finally {
            PENDING_OPEN.decrementAndGet();
            FreeformOverlayService service = active.get();
            if (service != null) service.main.post(() -> {
                service.lastOpen = SystemClock.elapsedRealtime();
                service.requestRefresh();
            });
        }
    }

    public static int openManagedAction(Context context,String pkg,boolean miniature,
                                        java.util.function.BooleanSupplier launch) {
        try {
            FreeformSession.OpenResult result=FreeformSession.openAction(context,pkg,displayArea(context),miniature,launch);
            switch(result) {
                case VERIFIED:return OPEN_VERIFIED;
                case REQUESTED_UNVERIFIED:return OPEN_UNVERIFIED;
                default:return OPEN_FAILED;
            }
        }catch(RuntimeException failure) {return OPEN_FAILED;}
        finally {
            PENDING_OPEN.decrementAndGet();
            FreeformOverlayService service=active.get();
            if(service!=null) service.main.post(()->{
                service.lastOpen=SystemClock.elapsedRealtime();
                service.requestRefresh();
            });
        }
    }

    /** Permission-denied basic mode still deduplicates via the same task-ID bridge. */
    public static int openBasic(Context context, ComponentName component) {
        try {
            FreeformSession.OpenResult result = FreeformSession.open(context, component, displayArea(context), false);
            switch (result) {
                case VERIFIED: return OPEN_UNVERIFIED; // No overlay controls were requested.
                case REQUESTED_UNVERIFIED: return OPEN_UNVERIFIED;
                case AMBIGUOUS: return OPEN_AMBIGUOUS;
                default: return OPEN_FAILED;
            }
        } catch (RuntimeException failure) { return OPEN_FAILED; }
    }

    public static boolean hasManaged(Context context){return FreeformSession.hasJournal(context);}
    public static boolean manages(ComponentName component) { return FreeformSession.manages(component); }
    public static int launcherSelected(Context context,ComponentName component){
        OPEN_GENERATION.incrementAndGet();
        try{return FreeformSession.launcherSelected(context,component,displayArea(context));}
        finally {
            FreeformOverlayService service=active.get();
            if(service!=null)service.main.post(service::requestRefresh);
        }
    }
    public static void restoreAndStop(Context context){
        if(!FreeformSession.hasJournal(context)&&active.get()==null)return;
        try{context.startForegroundService(new Intent(context,FreeformOverlayService.class).setAction(STOP));}
        catch(RuntimeException unavailable){/* Keep recovery journal; retry from visible settings. */}
    }
    public static void observedHome(Context context){
        TemporaryFloatingVisibility.restoreOnHome();
        onHomeWindowObserved();
    }

    /** Recover a same-boot journal after process death. Nothing starts on a clean install/boot. */
    public static void resumeIfNeeded(Context context) {
        FreeformOverlayService service = active.get();
        // Settings/launcher onResume can call this repeatedly. An existing service already
        // owns its journal; only real window actions, Home or screen state events wake it.
        if (service != null && !service.destroyed) {
            if (!service.screenReady) service.main.post(() -> service.observeScreenState(false));
            return;
        }
        if (!FreeformSession.hasJournal(context)
                || !EdgeWindowRoot.authorized()) return;
        try { context.startForegroundService(new Intent(context, FreeformOverlayService.class)); }
        catch (RuntimeException ignored) { /* The journal is retained for the next explicit launch. */ }
    }

    static Context overlayContext(Context context) {
        DisplayManager dm = context.getSystemService(DisplayManager.class);
        Display display = dm == null ? null : dm.getDisplay(Display.DEFAULT_DISPLAY);
        if (display == null) throw new IllegalStateException("No default display");
        return context.createDisplayContext(display)
                .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
    }

    static Rect displayArea(Context context) {
        WindowManager manager = overlayContext(context).getSystemService(WindowManager.class);
        return displayAreaFor(manager);
    }

    private static Rect displayAreaFor(WindowManager manager) {
        if (manager == null) return new Rect();
        WindowMetrics metrics = manager.getMaximumWindowMetrics();
        Rect area = new Rect(metrics.getBounds());
        Insets insets = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        area.inset(insets.left, insets.top, insets.right, insets.bottom);
        return area;
    }

    @Override public void onCreate() {
        super.onCreate();
        active = new java.lang.ref.WeakReference<>(this);
        za.co.edgeswitch.sidebar.AppLockController.observe(this,appLockChanged);
        EdgeWindowRoot.restoreConsent(this);
        lastOpen = SystemClock.elapsedRealtime();
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,
                getString(R.string.freeform_overlay_title), NotificationManager.IMPORTANCE_LOW));
        Intent stop = new Intent(this, FreeformOverlayService.class).setAction(STOP);
        PendingIntent stopIntent = PendingIntent.getService(this, 2061, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(this, 2062, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle(getString(R.string.freeform_overlay_title))
                .setContentText(getString(R.string.freeform_overlay_notification))
                .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, getString(R.string.freeform_restore_all), stopIntent).build())
                .build();
        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        try {
            windowContext = overlayContext(this);
            wm = windowContext.getSystemService(WindowManager.class);
            folder = new BubbleFolder(windowContext, wm, true, new BubbleFolder.Actions() {
                public void open(NativeTaskClient.Task t) { operate(t,"restore",null); }
                public void floating(NativeTaskClient.Task t) { operate(t,"restore",null); }
                public void fullscreen(NativeTaskClient.Task t) { operate(t,"maximize",null); }
                public void close(java.util.List<NativeTaskClient.Task> selected) {
                    if (busy || stopping || destroyed) return;
                    Rect area = displayAreaFor(wm);
                    busy = true;
                    worker.execute(() -> {
                        boolean all = true;
                        try {
                            for (NativeTaskClient.Task t : selected)
                                all &= FreeformSession.closeMinimized(FreeformOverlayService.this,t,area);
                        } finally {
                            final boolean result = all;
                            main.post(() -> complete(result));
                        }
                    });
                }
            }, () -> { signature = ""; requestRefresh(); });
        } catch (RuntimeException unavailable) {
            // Keep recovery available through the notification even if overlay setup fails.
        }
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
        registerReceiver(screen, filter, Context.RECEIVER_NOT_EXPORTED);
        receiverRegistered = true;
        displayManager = getSystemService(DisplayManager.class);
        if (displayManager != null) displayManager.registerDisplayListener(displayEvents, main);
        screenReady = isScreenReady();
        if(!screenReady)suspendScreenOverlays();
        else LiveBubbleDisplays.windowScreenState(false,keepLiveScreenOff(this));
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        latestStartId=startId;
        lastOpen = SystemClock.elapsedRealtime();
        if (intent != null && STOP.equals(intent.getAction())) stopAndRestore();
        else requestRefresh();
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        signature = "";
        // The overlay WindowManager can report the old metrics during this callback.
        normalizeOnRefresh = true;
        if (activeGesture != null) activeGesture.cancel();
        if (dragging == 0) requestRefresh();
    }

    @Override public void onDestroy() {
        destroyed = true;
        za.co.edgeswitch.sidebar.AppLockController.forget(this,appLockChanged);
        if (folder != null) folder.destroy();
        main.removeCallbacksAndMessages(null);
        removeOverlays();
        LiveBubbleDisplays.releaseFamily("windows");
        if (receiverRegistered) unregisterReceiver(screen);
        if (displayManager != null) displayManager.unregisterDisplayListener(displayEvents);
        worker.shutdown();
        if (active.get() == this) active.clear();
        super.onDestroy();
    }

    private boolean isInteractive() {
        PowerManager power = getSystemService(PowerManager.class);
        return power != null && power.isInteractive();
    }

    private boolean isScreenReady() {
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        return isInteractive() && keyguard != null && !keyguard.isKeyguardLocked();
    }

    private void beginWakeCheck() {
        if (!checkingWake) {
            checkingWake = true;
            wakeCheck = 0;
        }
        observeScreenState(false);
    }

    private void observeScreenState(boolean screenOff) {
        main.removeCallbacks(checkWake);
        if (destroyed || stopping) return;
        boolean ready = !screenOff && isScreenReady();
        boolean wasReady = screenReady;
        updateScreenReady(ready);
        if (ready) {
            checkingWake = false;
            if (!wasReady) {
                LiveBubbleDisplays.windowScreenState(false, keepLiveScreenOff(this));
                framesRequired = true;
                requestRefresh();
            }
            return;
        }
        if (wasReady || screenOff) {
            homeUntil=0;
            homeTarget=null;
            main.removeCallbacks(poll);
            main.removeCallbacks(periodicPoll);
            suspendScreenOverlays();
        }
        if (!screenOff && isInteractive() && checkingWake && wakeCheck < WAKE_CHECK_DELAYS.length
                && FreeformSession.hasJournal(this)) {
            main.postDelayed(checkWake, WAKE_CHECK_DELAYS[wakeCheck++]);
        } else checkingWake = false;
    }

    private void updateScreenReady(boolean ready) {
        if (screenReady != ready) {
            // Never publish a result from an earlier screen session after relock/unlock.
            ++screenEpoch;
            screenReady = ready;
            previousWindowState = null;
            liveLaunchWatchUntil = 0;
        }
    }

    private void requestRefresh() {
        main.removeCallbacks(poll); main.removeCallbacks(periodicPoll);
        if (!destroyed && !stopping && screenReady) {
            failedSnapshots=0;
            main.post(poll);
        }
    }

    private void stopWhenUnmanaged() {
        long remaining = 6000 - (SystemClock.elapsedRealtime() - lastOpen);
        if (remaining <= 0 && PENDING_OPEN.get()==0 && !FreeformSession.hasJournal(this))
            stopSelf(latestStartId);
        else if (remaining > 0) later(remaining);
    }

    private void later(long millis) {
        main.removeCallbacks(poll); main.removeCallbacks(periodicPoll);
        if (!destroyed && !stopping && screenReady) {
            periodicDeadline=SystemClock.elapsedRealtime()+millis+1500;
            main.postDelayed(periodicPoll,millis);
        }
    }

    private void refresh() {
        if (destroyed || stopping) return;
        if (!screenReady) return;
        if (!isScreenReady()) { observeScreenState(false); return; }
        if (PENDING_OPEN.get() > 0 || busy || refreshing || dragging > 0) { later(650); return; }
        if (!EdgeWindowRoot.authorized()) {
            removeOverlays();
            return;
        }
        if (!Settings.canDrawOverlays(this) || wm == null) {
            stopAndRestore();
            return;
        }
        if (!FreeformSession.hasJournal(this)) {
            stopWhenUnmanaged();
            return;
        }
        Rect area = displayAreaFor(wm);
        if (!area.equals(lastDisplayArea)) pendingNormalizationRetries = 3;
        boolean normalize = normalizeOnRefresh || pendingNormalizationRetries > 0;
        lastDisplayArea.set(area);
        normalizeOnRefresh = false;
        final boolean includeFrames = framesRequired || keyboardPlacement != null;
        final long generation=OPEN_GENERATION.get();
        final FreeformSession.Snapshot previous =
                previousWindowGeneration == generation ? previousWindowState : null;
        final long epoch=screenEpoch;
        final boolean visibilityChange=visibilityPending;
        final boolean hide=TemporaryFloatingVisibility.hidden();
        final long homeRequest=homeUntil;
        final boolean home=SystemClock.elapsedRealtime()<homeRequest;
        final NativeTaskClient.Task target=home?homeTarget:null;
        visibilityPending=false;
        refreshing = true;
        worker.execute(() -> {
            FreeformSession.Snapshot snapshot = null;
            try {
                if (screenReady && screenEpoch == epoch && isScreenReady()) {
                    if(visibilityChange)FreeformSession.temporaryVisibility(this,area,hide);
                    if (screenReady && screenEpoch == epoch) {
                        snapshot = FreeformSession.snapshot(this, area, normalize, includeFrames);
                        if (!visibilityChange && !home && screenReady && screenEpoch == epoch
                                && generation == OPEN_GENERATION.get()
                                && FreeformSession.keepChildFloating(this, area, previous, snapshot))
                            snapshot = FreeformSession.snapshot(this, area, false, true);
                        if (screenReady && screenEpoch == epoch && fitKeyboardWindow(snapshot, area)
                                && screenReady && screenEpoch == epoch)
                            snapshot = FreeformSession.snapshot(this,area,false,true);
                        if (screenReady && screenEpoch == epoch && snapshot!=null
                                && ((home && target!=null) || FreeformSession.homeFocused(snapshot))
                                && FreeformSession.minimizeMaximizedOnHome(this,area,snapshot,target)
                                && screenReady && screenEpoch == epoch)
                            snapshot=FreeformSession.snapshot(this,area,false,false);
                    }
                }
            }
            catch (RuntimeException failure) { snapshot = null; }
            final FreeformSession.Snapshot state = snapshot;
            main.post(() -> {
                if (destroyed) return;
                refreshing = false;
                if (!screenReady || screenEpoch != epoch || !isScreenReady()) {
                    if (normalize) normalizeOnRefresh=true;
                    if (visibilityChange) visibilityPending=true;
                    if (screenReady && screenEpoch != epoch) requestRefresh();
                    return;
                }
                // A touch or command can start during a background read. Its worker is queued
                // after this read; never replace controls or clear command ownership mid-gesture.
                if (busy || dragging > 0 || stopping || PENDING_OPEN.get() > 0
                        || generation!=OPEN_GENERATION.get()) {
                    if (normalize) normalizeOnRefresh = true;
                    later(650);
                    return;
                }
                if (state == null) {
                    if(visibilityChange)visibilityPending=true;
                    // Commands recheck task identity. Tolerate a single transient read failure.
                    if (++failedSnapshots >= 2) removeOverlays();
                    if (failedSnapshots < 3) later(failedSnapshots == 1 ? 300 : 1800);
                    return;
                }
                failedSnapshots = 0;
                if (!area.equals(displayAreaFor(wm))) {
                    normalizeOnRefresh = true;
                    requestRefresh();
                    return;
                }
                if (state.entries.isEmpty()) {
                    previousWindowState = null;
                    // An empty read started before a new launch must never stop
                    // the service or remove its newly registered decorations.
                    if(FreeformSession.hasJournal(this)){requestRefresh();return;}
                    removeOverlays();
                    stopWhenUnmanaged();
                    return;
                }
                previousWindowState = state;
                previousWindowGeneration = generation;
                if(home&&homeUntil==homeRequest){
                    FreeformSession.Entry pending=target==null?null:state.entries.get(target.id);
                    if((target!=null&&(pending==null||pending.minimized))
                            ||(target==null&&FreeformSession.homeFocused(state))){
                        homeUntil=0;homeTarget=null;
                    }
                }
                if(homeUntil<=SystemClock.elapsedRealtime())homeTarget=null;
                if (screenReady && dragging == 0) render(state);
                if (normalize && pendingNormalizationRetries > 0) {
                    Rect safe = FreeformGeometry.contentArea(area, dp(40));
                    boolean outside = state.tasks.stream().anyMatch(task -> {
                        FreeformSession.Entry entry = state.entries.get(task.id);
                        return entry != null && entry.component.equals(task.component) && !entry.minimized
                                && !entry.liveWindow && task.display == 0 && task.mode == 5 && task.visible
                                && !safe.contains(task.bounds);
                    });
                    if (outside) {
                        pendingNormalizationRetries--;
                        later(350);
                        return;
                    }
                    pendingNormalizationRetries = 0;
                }
                if(visibilityPending){requestRefresh();return;}
                if(homeUntil>SystemClock.elapsedRealtime() && (homeTarget!=null || lastMaximized!=null)){later(250);return;}
                framesRequired = false;
                boolean livePreview = false;
                boolean hidden = TemporaryFloatingVisibility.hidden();
                if (!hidden) {
                    for (NativeTaskClient.Task task : state.tasks) {
                        FreeformSession.Entry entry = state.entries.get(task.id);
                        if (entry == null || entry.minimized || entry.temporarilyHidden || !task.visible
                                || !entry.component.equals(task.component)) continue;
                        if (task.display == 0 && (task.mode == 5 || task.mode == 1)) framesRequired = true;
                    }
                    for (LiveMiniWindow miniature : miniatures.values()) {
                        if (!miniature.dead && TemporaryFloatingVisibility.isShown(miniature.view)) {
                            livePreview = true; break;
                        }
                    }
                }
                // A visible preview is fed by Android's surface, not by these reads.
                // Idle journals and icon-only bubbles wake from explicit actions and screen/Home
                // events. Only keep a short run of reads when confirming a disappearing task.
                boolean confirmMissing=state.entries.values().stream().anyMatch(entry -> entry.missingReads > 0);
                long interval=FreeformRefreshPolicy.next(screenReady,framesRequired,livePreview,confirmMissing,
                        keyboardPlacement!=null,hasOverlappingNativeWindows);
                if (SystemClock.elapsedRealtime() < liveLaunchWatchUntil) later(280);
                else if (interval > 0) later(interval);
            });
        });
    }

    private void stopAndRestore() {
        if (destroyed || stopping) return;
        if (busy || refreshing || PENDING_OPEN.get() > 0 || dragging > 0) {
            main.postDelayed(this::stopAndRestore, 500);
            return;
        }
        stopping = true;
        main.removeCallbacks(poll); main.removeCallbacks(periodicPoll);
        removeOverlays();
        worker.execute(() -> {
            boolean restored;
            try { restored = !FreeformSession.hasJournal(this)
                    || FreeformSession.restoreAllAndForget(this, wm == null ? displayArea(this) : displayAreaFor(wm)); }
            catch (RuntimeException failure) { restored = false; }
            final boolean ok = restored;
            main.post(() -> {
                if (destroyed) return;
                if (ok) { stopSelf(); return; }
                stopping = false;
                Toast.makeText(this, R.string.freeform_recovery_pending, Toast.LENGTH_LONG).show();
                // Recovery journal stays intact. Don't poll or repeatedly ask for root if the
                // permission was revoked; the notification still offers a manual retry.
            });
        });
    }

    private int dp(float value) {
        Context context = windowContext == null ? this : windowContext;
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private void suspendScreenOverlays(){
        LiveBubbleDisplays.windowScreenState(true,keepLiveScreenOff(this));
        for(LiveMiniWindow mini:miniatures.values()){
            mini.input.cancel();
            mini.screenSuspended=true;
            TemporaryFloatingVisibility.suspendForScreen(mini.view,true);
        }
        if(folder!=null)folder.clear();
        removeWindowControls();
    }

    private void removeOverlays() {
        hiddenMiniatures.clear();
        if (folder != null) folder.clear();
        for (int id : new ArrayList<>(miniatures.keySet())) removeMiniature(id);
        removeWindowControls();
    }

    private void removeWindowControls() {
        for (View view : new ArrayList<>(overlays)) {
            if (miniatures.values().stream().anyMatch(mini -> mini.view == view)) continue;
            try { if (wm != null) wm.removeViewImmediate(view); }
            catch (RuntimeException ignored) { }
        }
        overlays.removeIf(view -> miniatures.values().stream().noneMatch(mini -> mini.view == view));
        decorations.clear();
        reuseCompletedGestureTask = -1;
        hasOverlappingNativeWindows = false;
        overlayOrigins.keySet().retainAll(overlays);
        if (activeGesture != null) activeGesture.cancel();
        signature = "";
        dragging = 0;
    }

    @SuppressLint("RtlHardcoded") // Native bounds are absolute screen coordinates, not RTL offsets.
    private WindowManager.LayoutParams params(int width, int height, int x, int y) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(width, height,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.x = x; lp.y = y;
        lp.setFitInsetsTypes(0);
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        lp.setTitle("EdgeSwitch native freeform control");
        return lp;
    }

    private boolean add(View view, WindowManager.LayoutParams lp) {
        try { TemporaryFloatingVisibility.add(wm,view, lp); overlays.add(view); return true; }
        catch (RuntimeException failure) { return false; }
    }

    private GradientDrawable background(boolean round) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(0xff20252e);
        drawable.setStroke(dp(1), 0xff8ca9df);
        if (round) drawable.setShape(GradientDrawable.OVAL);
        else drawable.setCornerRadius(dp(9));
        return drawable;
    }

    private Drawable nativeIcon(NativeTaskClient.Task task) {
        PackageManager pm = getPackageManager();
        ComponentName component = ComponentName.unflattenFromString(task.component);
        if (component != null) {
            try { return pm.getActivityIcon(component); }
            catch (PackageManager.NameNotFoundException ignored) { }
        }
        try { return pm.getApplicationIcon(task.pkg); }
        catch (PackageManager.NameNotFoundException ignored) { return pm.getDefaultActivityIcon(); }
    }

    private CharSequence nativeLabel(NativeTaskClient.Task task) {
        try { return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(task.pkg, 0)); }
        catch (PackageManager.NameNotFoundException ignored) { return task.pkg; }
    }

    private TextView control(String glyph, int label, Runnable action) {
        TextView button = new TextView(windowContext);
        button.setText(glyph);
        button.setTextColor(Color.WHITE);
        button.setTextSize(20f);
        button.setGravity(Gravity.CENTER);
        button.setContentDescription(getString(label));
        android.util.TypedValue feedback = new android.util.TypedValue();
        if (windowContext.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, feedback, true)
                && feedback.resourceId != 0) button.setBackgroundResource(feedback.resourceId);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private boolean hasOverlappingNativeWindows;
    private volatile KeyboardPlacement keyboardPlacement;
    private static final class KeyboardPlacement {
        final NativeTaskClient.Task original;
        final long deadline = SystemClock.elapsedRealtime() + 9000;
        Rect before, adjusted;

        KeyboardPlacement(NativeTaskClient.Task original) {
            this.original = original;
        }
    }

    // Runs on the task worker. Use the observed IME edge and retain the saved popup geometry.
    private boolean fitKeyboardWindow(FreeformSession.Snapshot snapshot, Rect usable) {
        KeyboardPlacement placement = keyboardPlacement;
        if (placement == null || snapshot == null) return false;
        NativeTaskClient.Task target = null;
        for (NativeTaskClient.Task candidate : snapshot.tasks) {
            if (candidate.id == placement.original.id && candidate.user == placement.original.user
                    && candidate.component.equals(placement.original.component)) {
                target = candidate;
                break;
            }
        }
        if (target == null || target.mode != 5 || target.display != 0) {
            keyboardPlacement = null;
            return false;
        }
        Rect bounds = target.bounds;
        NativeTaskClient client = new NativeTaskClient(this);
        if (placement.adjusted != null) {
            if (snapshot.imeTop != 0) return false;
            keyboardPlacement = null;
            return bounds.equals(placement.adjusted) && client.action("resize", target, placement.before);
        }
        if (SystemClock.elapsedRealtime() >= placement.deadline) {
            keyboardPlacement = null;
            return false;
        }
        if (!target.focused || snapshot.imeTop <= 0 || bounds.bottom <= snapshot.imeTop) return false;
        Rect fitted = aboveKeyboard(bounds, usable, snapshot.imeTop, dp(40), dp(120));
        if (fitted.equals(bounds) || !client.action("resize", target, fitted)) return false;
        placement.before = new Rect(bounds);
        placement.adjusted = fitted;
        return true;
    }

    static Rect aboveKeyboard(Rect window, Rect screen, int keyboardTop, int captionHeight, int minimumHeight) {
        Rect available = FreeformGeometry.contentArea(screen, captionHeight);
        available.bottom = Math.min(available.bottom, keyboardTop);
        if (available.height() < minimumHeight) return new Rect(window);
        return FreeformGeometry.fit(window, available, 1);
    }

    private int failedSnapshots;
    private final java.util.List<Occluder> occluders = new ArrayList<>();

    private static final class Occluder {
        final int order;
        final boolean focused;
        final int layer;
        final Rect frame;
        final Rect caption;
        Occluder(int order, boolean focused, int layer, Rect frame, Rect caption) {
            this.order = order;
            this.focused = focused;
            this.layer = layer;
            this.frame = frame;
            this.caption = caption;
        }
    }

    private void render(FreeformSession.Snapshot state) {
        redactLivePreviews();
        if (destroyed || stopping || !screenReady || wm == null || dragging > 0) return;
        Rect area;
        try { area = displayAreaFor(wm); }
        catch (RuntimeException unavailable) { return; }
        if (area.isEmpty()) return;
        hiddenMiniatures.entrySet().removeIf(item -> {
            FreeformSession.Entry e = state.entries.get(item.getKey());
            return e == null || !e.liveWindow || !e.minimized || !e.miniatureHidden
                    || e.missingReads == 0 || !e.component.equals(item.getValue().component)
                    || LiveBubbleDisplays.previewSize(item.getValue()) == null;
        });
        for (NativeTaskClient.Task task : state.tasks) {
            FreeformSession.Entry entry = state.entries.get(task.id);
            if (entry != null && entry.liveWindow && entry.minimized && entry.miniatureHidden
                    && entry.component.equals(task.component) && task.type == 1 && task.user == NativeTaskClient.USER)
                hiddenMiniatures.put(task.id, task);
        }
        syncMiniatures(state,area);
        lastMaximized=null;
        for(NativeTaskClient.Task t:state.tasks){
            FreeformSession.Entry entry=state.entries.get(t.id);
            if(entry!=null&&entry.component.equals(t.component)&&!entry.minimized
                    &&t.display==0&&t.mode==1&&t.focused&&t.visible){lastMaximized=t;break;}
        }
        StringBuilder key = new StringBuilder(area.toString());
        int freeformCount = 0;
        for (NativeTaskClient.Task task : state.tasks) if (task.display == 0 && task.mode == 5 && task.visible) freeformCount++;
        for (NativeTaskClient.Task task : state.tasks) {
            if (!state.entries.containsKey(task.id)
                    && (task.display != 0 || !task.visible || task.mode != 5)) continue;
            key.append('|').append(task.id).append(':').append(task.component)
                    .append(':').append(task.display).append(':').append(task.mode).append(':')
                    .append(task.visible).append(':').append(freeformCount > 1 && task.focused).append(':').append(task.bounds)
                    .append(':').append(task.frame).append(':').append(task.layerOrder);
        }
        for (FreeformSession.Entry e : state.entries.values()) {
            key.append('|').append(e.id).append(':').append(e.component).append(':')
                    .append(e.minimized).append(':').append(e.liveWindow).append(':').append(e.miniatureHidden).append(':').append(e.bubbleX).append(':').append(e.bubbleY);
        }
        for (LiveMiniWindow live : miniatures.values()) {
            if (!live.miniature) key.append('|').append(live.task.id).append(':').append(live.bounds);
        }
        String next = key.toString();
        if (next.equals(signature) && overlays.stream().allMatch(View::isAttachedToWindow)) return;
        if (reuseCompletedGesture(state, area, freeformCount)) {
            signature = next;
            return;
        }
        removeWindowControls();
        signature = next;
        occluders.clear();
        for (int i = 0; i < state.tasks.size(); i++) {
            NativeTaskClient.Task t = state.tasks.get(i);
            if (t.display != 0 || !t.visible || t.mode != 5) continue;
            Rect frame = new Rect(t.frame.isEmpty() ? t.bounds : t.frame);
            if (!frame.intersect(area)) continue;
            FreeformSession.Entry owner = state.entries.get(t.id);
            Rect caption = owner != null && !owner.minimized && owner.component.equals(t.component)
                    ? FreeformGeometry.caption(frame, area, dp(40)) : new Rect();
            for (Occluder previous : occluders) {
                if (Rect.intersects(previous.frame, frame) || Rect.intersects(previous.caption, frame)
                        || Rect.intersects(previous.frame, caption)) hasOverlappingNativeWindows = true;
            }
            occluders.add(new Occluder(i, t.focused, t.layerOrder, frame, caption));
        }
        boolean ok = true;
        int bubbleIndex = 0;
        // Back-to-front order keeps controls available for each visible managed app.
        for (int i = state.tasks.size() - 1; i >= 0; i--) {
            NativeTaskClient.Task task = state.tasks.get(i);
            FreeformSession.Entry entry = state.entries.get(task.id);
            if (entry == null || !entry.component.equals(task.component) || entry.minimized
                    || task.display != 0 || !task.visible || (task.mode != 5 && task.mode != 1)) continue;
            // Never put a caption at a guessed task/configuration rectangle. Use the actual
            // visible application frame, including compositor position, in display coordinates.
            Rect frame = new Rect(task.frame.isEmpty()&&task.mode==5?task.bounds:task.frame);
            if (frame.isEmpty() || !frame.intersect(area)) continue;
            if (task.mode == 1) {
                if (FreeformGeometry.fullscreen(task.frame, area, dp(8))) ok &= addFullscreenRestore(task, area);
                continue;
            }
            Rect title = FreeformGeometry.caption(frame, area, dp(40));
            Rect handle = FreeformGeometry.corner(frame, dp(30));
            Decoration decor = new Decoration(task, area);
            decorations.put(task.id, decor);
            decor.frame.set(frame);
            decor.focused = task.focused;
            decor.order = i;
            decor.layer = task.layerOrder;
            // Keep the controls as a pair; never leave an orphan title or resize handle.
            // The focused task is in front even when a ROM reports stale task ordering.
            // Keep each visible managed window controllable; build back-to-front.
            ok &= addTitle(task, title, area, decor);
            ok &= addResize(task, handle, area, decor);
        }
        ok &= updateBorders();
        java.util.List<NativeTaskClient.Task> minimized = new java.util.ArrayList<>();
        for (NativeTaskClient.Task task : state.tasks) {
            FreeformSession.Entry e = state.entries.get(task.id);
            if (e != null && !e.miniatureHidden && e.component.equals(task.component)
                    && ((e.temporarilyHidden && task.display>0) || (e.minimized && !e.liveWindow) || (e.liveWindow && task.display>0
                    && (LiveBubbleDisplays.previewSize(task)==null||protectedPreview(task))))) minimized.add(task);
        }
        boolean grouped = folder != null && folder.show(minimized,area);
        // Individual controls keep their existing behavior in separate mode.
        for (NativeTaskClient.Task task : state.tasks) {
            FreeformSession.Entry entry = state.entries.get(task.id);
            if (grouped || entry == null || entry.miniatureHidden || !entry.component.equals(task.component)) continue;
            boolean recoverLive=task.display>0&&(entry.temporarilyHidden||(entry.liveWindow&&(LiveBubbleDisplays.previewSize(task)==null||protectedPreview(task))));
            if (!recoverLive && (!entry.minimized || entry.liveWindow)) continue;
            int sameApp = 0;
            for (NativeTaskClient.Task other : state.tasks) {
                if (task.pkg.equals(other.pkg) && state.entries.containsKey(other.id)) sameApp++;
            }
            ok &= addBubble(task, entry, area, bubbleIndex++, sameApp > 1);
        }
        if (!ok) {
            // Retry the missing attachment on the next snapshot. Retain working windows.
            signature = "";
        }
    }

    private void removeMiniature(int id) {
        LiveMiniWindow mini=miniatures.remove(id);
        if(mini==null)return;
        mini.destroy();
        overlays.remove(mini.view);overlayOrigins.remove(mini.view);
        try{wm.removeViewImmediate(mini.view);}catch(RuntimeException ignored){}
    }

    private void syncMiniatures(FreeformSession.Snapshot state,Rect area) {
        if (miniatures.isEmpty() && state.entries.values().stream().noneMatch(entry -> entry.liveWindow)) return;
        List<Rect> occupied = new ArrayList<>();
        for (NativeTaskClient.Task task : state.tasks) {
            if (task.display != 0 || task.mode != 5 || !task.visible) continue;
            Rect frame = new Rect(task.frame.isEmpty() ? task.bounds : task.frame);
            if (!frame.intersect(area)) continue;
            FreeformSession.Entry owner = state.entries.get(task.id);
            if (owner != null && !owner.minimized && owner.component.equals(task.component))
                frame.union(FreeformGeometry.caption(frame, area, dp(40)));
            occupied.add(frame);
        }
        java.util.Set<Integer> wanted=new java.util.HashSet<>();
        for(NativeTaskClient.Task task:state.tasks){
            FreeformSession.Entry entry=state.entries.get(task.id);
            if(entry==null || !entry.liveWindow || task.display<=0 || !entry.component.equals(task.component)||protectedPreview(task))continue;
            android.util.Size size=LiveBubbleDisplays.previewSize(task);
            if(size==null)continue;
            wanted.add(task.id);
            LiveMiniWindow mini=miniatures.get(task.id);
            if(mini!=null && (mini.view.getParent()==null || mini.task.display!=task.display || !mini.task.component.equals(task.component))){
                removeMiniature(task.id);mini=null;
            }
            if(mini==null){
                mini=new LiveMiniWindow(task,size);
                miniatures.put(task.id,mini);
                if(!add(mini.view,mini.lp)){
                    removeMiniature(task.id);
                    Toast.makeText(this,R.string.freeform_live_unavailable,Toast.LENGTH_LONG).show();
                    continue;
                }
            }
            mini.update(entry, area, occupied);
            if (TemporaryFloatingVisibility.isShown(mini.view)) occupied.add(new Rect(mini.bounds));
        }
        for (int id : new ArrayList<>(miniatures.keySet())) {
            if (wanted.contains(id)) continue;
            LiveMiniWindow present = miniatures.get(id);
            FreeformSession.Entry entry = state.entries.get(id);
            // A verified live display can outlast a transient task-list omission.
            // Keep its thumbnail through the journal's existing confirmation reads.
            if (present != null && entry != null && entry.liveWindow && entry.minimized
                    && entry.missingReads > 0 && entry.component.equals(present.task.component)
                    && LiveBubbleDisplays.previewSize(present.task) != null&&!protectedPreview(present.task)) {
                present.update(entry, area, occupied);
                if (TemporaryFloatingVisibility.isShown(present.view)) occupied.add(new Rect(present.bounds));
            } else removeMiniature(id);
        }
    }

    /** One view, one texture and one exact virtual display. Hang-up is a layout-only operation. */
    @SuppressLint("ClickableViewAccessibility") // Expanded touch is forwarded to the real app; miniature uses performClick.
    private final class LiveMiniWindow {
        final NativeTaskClient.Task task;
        final android.util.Size size;
        final LinearLayout view, bar;
        final android.widget.FrameLayout content;
        final android.view.TextureView texture;
        final ImageView previewPlaceholder;
        final TextView grip;
        final WindowManager.LayoutParams lp;
        final LiveWindowInput input;
        final Rect screen=new Rect(), bounds=new Rect();
        android.view.Surface surface;
        boolean miniature, initialized, dead, screenSuspended;
         LiveMiniWindow(NativeTaskClient.Task task,android.util.Size size){
            this.task=task;this.size=size;
            input=new LiveWindowInput(FreeformOverlayService.this,task,size);
            view=new LinearLayout(windowContext);
            view.setOrientation(LinearLayout.VERTICAL);
            view.setBackground(background(false));
            view.setPadding(dp(2),dp(2),dp(2),dp(2));
            bar=new LinearLayout(windowContext);bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setBackgroundColor(0xff20252e);
            ImageView icon=new ImageView(windowContext);icon.setImageDrawable(nativeIcon(task));
            icon.setContentDescription(getString(R.string.freeform_move));
            int captionIcon=Math.min(AppIconSize.pixels(windowContext,20),dp(36));
            bar.addView(icon,new LinearLayout.LayoutParams(captionIcon,dp(36)));
            TextView label=new TextView(windowContext);label.setText(nativeLabel(task));label.setTextColor(Color.WHITE);
            label.setSingleLine(true);label.setEllipsize(TextUtils.TruncateAt.END);
            bar.addView(label,new LinearLayout.LayoutParams(0,dp(36),1f));
            for(TextView button:new TextView[]{control("‹",R.string.freeform_back,()->operate(task,"back",null)),
                    control("−",R.string.freeform_miniaturize,()->operate(task,"minimize",null)),
                    control("□",R.string.freeform_maximize,()->operate(task,"maximize",null)),
                    control("×",R.string.freeform_close,()->operate(task,"close",null))})
                bar.addView(button,new LinearLayout.LayoutParams(dp(34),dp(36)));
            view.addView(bar,new LinearLayout.LayoutParams(-1,dp(36)));
            content=new FrameLayout(windowContext);content.setBackgroundColor(Color.BLACK);
            previewPlaceholder = new ImageView(windowContext);
            previewPlaceholder.setImageDrawable(nativeIcon(task));
            previewPlaceholder.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            texture=new android.view.TextureView(windowContext);texture.setOpaque(true);
            texture.setSurfaceTextureListener(new android.view.TextureView.SurfaceTextureListener(){
                public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture t,int w,int h){
                    if(dead||protectedPreview(task))return;
                    previewPlaceholder.setVisibility(View.VISIBLE);
                    t.setDefaultBufferSize(size.getWidth(),size.getHeight());
                    surface=new android.view.Surface(t);
                    if(!screenSuspended&&!LiveBubbleDisplays.attachPreview(task,surface)){
                        surface.release();surface=null;
                        Toast.makeText(FreeformOverlayService.this,R.string.freeform_live_unavailable,Toast.LENGTH_LONG).show();
                    }
                }
                public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture t,int w,int h){
                    t.setDefaultBufferSize(size.getWidth(),size.getHeight());
                }
                public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture t){detach();return true;}
                public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture t) {
                    if (!dead && surface != null && !screenSuspended) previewPlaceholder.setVisibility(View.GONE);
                }
            });
            content.addView(texture,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
            int placeholderSize=AppIconSize.pixels(windowContext,32);
            content.addView(previewPlaceholder, new FrameLayout.LayoutParams(placeholderSize,placeholderSize,Gravity.CENTER));
            content.addOnLayoutChangeListener((v,left,top,right,bottom,ol,ot,or,ob)->{
                int w=right-left,h=bottom-top;if(w<=0||h<=0)return;
                float ratio=Math.min((float)w/size.getWidth(),(float)h/size.getHeight());
                int tw=Math.max(1,Math.round(size.getWidth()*ratio)),th=Math.max(1,Math.round(size.getHeight()*ratio));
                FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)texture.getLayoutParams();
                if(p.width!=tw||p.height!=th){p.width=tw;p.height=th;texture.setLayoutParams(p);}
            });
            grip=control("◢",R.string.freeform_resize,()->{});
            grip.setBackground(background(false));
            content.addView(grip,new FrameLayout.LayoutParams(dp(28),dp(28),Gravity.BOTTOM|Gravity.END));
            view.addView(content,new LinearLayout.LayoutParams(-1,0,1f));
            lp=params(dp(180),dp(300),0,0);
            lp.flags|=WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;
            lp.setTitle("EdgeSwitch live window "+task.id);
            // A live texture is not a native editable Android window. Transfer the
            // exact task to a native freeform window for the platform's real input connection.
            TextView keyboard=control("⌨",R.string.freeform_keyboard,()->operate(task,"nativeInput",null));
            bar.addView(keyboard,2,new LinearLayout.LayoutParams(dp(20),dp(36)));
            View.OnTouchListener move=TemporaryFloatingVisibility.hideHold(localGesture(false,false));
            icon.setOnTouchListener(move);label.setOnTouchListener(move);
            grip.setOnTouchListener(localGesture(true,false));
            texture.setOnClickListener(v->{if(miniature)operate(task,"restore",null);});
            View.OnTouchListener miniatureGesture=BubbleMenu.liveMiniature(texture,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    new BubbleMenu.Actions(()->operate(task,"restore",null),()->operate(task,"maximize",null),
                            ()->operate(task,"hideMiniature",null),()->operate(task,"close",null)),miniTouch);
            content.setOnClickListener(v -> { if (miniature) texture.performClick(); });
            content.setOnTouchListener((v, e) -> miniature && miniatureGesture.onTouch(texture, e));
            texture.setOnTouchListener((v,e)->{
                if(dead||stopping||protectedPreview(task)||(!miniature&&TemporaryFloatingVisibility.hidden())){input.cancel();return true;}
                // A miniature tap can queue a restore while the drag position is saved.
                if(miniature)return miniatureGesture.onTouch(v,e);
                if(busy&&e.getActionMasked()==MotionEvent.ACTION_DOWN)return true;
                input.offer(e,texture.getWidth(),texture.getHeight());
                if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    main.post(this::bringForward);
                    liveLaunchWatchUntil = SystemClock.elapsedRealtime() + 1250;
                    later(180);
                }
                return true;
            });
        }
        void bringForward() {
            if (dead || miniature || stopping || !view.isAttachedToWindow()) return;
            LiveMiniWindow front = null;
            for (LiveMiniWindow window : miniatures.values()) {
                if (!window.miniature && window.view.isAttachedToWindow()) front = window;
            }
            if (front == this) return;
            // Android assigns overlay order on attach. The task and its display lease stay alive.
            try {
                wm.removeViewImmediate(view);
            } catch (RuntimeException unavailable) {
                return;
            }
            overlays.remove(view);
            overlayOrigins.remove(view);
            if (add(view, lp)) {
                TemporaryFloatingVisibility.mark(view, false, TemporaryFloatingVisibility.taskKey(task));
                miniatures.remove(task.id);
                miniatures.put(task.id, this);
                alignAfterLayout(view, lp, new Rect(bounds));
            } else {
                requestRefresh();
            }
        }

        private final View.OnTouchListener miniTouch=localGesture(false,true);
        void update(FreeformSession.Entry entry, Rect area, List<Rect> occupied) {
            if(dead)return;
            // Never rescale a live surface in response to transient phone IME insets.
            screen.set(area);
            if(dragging>0)return;
            boolean small=entry.minimized;
            if(initialized && miniature!=small)input.cancel();
            miniature=small;
            TemporaryFloatingVisibility.markLiveMiniature(view,small,entry.miniatureHidden,
                    TemporaryFloatingVisibility.taskKey(task));
            if(screenSuspended && screenReady){
                if(protectedPreview(task)||surface!=null&&!LiveBubbleDisplays.attachPreview(task,surface))return;
                screenSuspended=false;
                TemporaryFloatingVisibility.suspendForScreen(view,false);
            }
            bar.setVisibility(small?View.GONE:View.VISIBLE);
            grip.setVisibility(small?View.GONE:View.VISIBLE);
            Rect target;
            if(small){
                int w=Math.min(dp(120),Math.max(1,area.width()/3));
                int h=Math.max(1,Math.round(w*(float)size.getHeight()/size.getWidth()));
                if(h>area.height()/3){h=Math.max(1,area.height()/3);w=Math.max(1,Math.round(h*(float)size.getWidth()/size.getHeight()));}
                int x=entry.bubbleX<0?area.right-w-dp(4):entry.bubbleX;
                int y=entry.bubbleY<0?area.top+dp(4):entry.bubbleY;
                target = FreeformGeometry.miniaturePosition(new Rect(x, y, x + w, y + h), area, occupied, dp(48));
            }else{
                target=FreeformGeometry.fit(new Rect(entry.popup.left,entry.popup.top-dp(36),
                        entry.popup.right,entry.popup.bottom),area,1);
            }
            if(!initialized){
                initialized=true;bounds.set(target);
                lp.width=target.width();lp.height=target.height();lp.x=target.left;lp.y=target.top;
                try{TemporaryFloatingVisibility.update(wm,view,lp);}catch(RuntimeException ignored){}
                alignAfterLayout(view,lp,target);
            }else if(!bounds.equals(target)){bounds.set(target);align(view,lp,target);}
        }
        private View.OnTouchListener localGesture(boolean resize,boolean tapRestore){
            return new View.OnTouchListener(){
                float x,y;Rect start=new Rect();boolean moved,down;
                @Override public boolean onTouch(View v,MotionEvent e){
                    if(dead)return true;
                    switch(e.getActionMasked()){
                        case MotionEvent.ACTION_DOWN:
                            if(busy||stopping||dragging>0)return true;
                            x=e.getRawX();y=e.getRawY();start.set(bounds);moved=false;down=true;dragging++;return true;
                        case MotionEvent.ACTION_MOVE:
                        case MotionEvent.ACTION_UP:
                            if(!down)return true;
                            int dx=Math.round(e.getRawX()-x),dy=Math.round(e.getRawY()-y);
                            int slop=ViewConfiguration.get(windowContext).getScaledTouchSlop();
                            moved|=Math.abs(dx)>slop||Math.abs(dy)>slop;
                            if(moved){
                                Rect target=new Rect(start);
                                if(resize){target.right=Math.max(target.left+dp(180),target.right+dx);target.bottom=Math.max(target.top+dp(200),target.bottom+dy);}
                                else target.offset(dx,dy);
                                bounds.set(FreeformGeometry.fit(target,screen,1));align(view,lp,bounds);
                            }
                            if(e.getActionMasked()==MotionEvent.ACTION_UP){
                                down=false;dragging=0;
                                if(!moved&&tapRestore){v.performClick();}
                                else if(moved&&miniature)moveBubble(task,bounds.left,bounds.top);
                                else if(moved)operate(task,"resize",new Rect(bounds.left,bounds.top+dp(36),bounds.right,bounds.bottom));
                                else bringForward();
                            }
                            return true;
                        case MotionEvent.ACTION_CANCEL:
                            if(down){down=false;dragging=0;bounds.set(start);align(view,lp,bounds);requestRefresh();}
                            return true;
                        default:return true;
                    }
                }
            };
        }
        private void detach(){
            if(surface!=null){LiveBubbleDisplays.detachPreview(task.id,surface);surface.release();surface=null;}
        }
        void destroy(){dead=true;input.close();detach();}
    }

    private static final class Decoration {
        final Rect frame = new Rect();
        final Rect nativeBounds, area;
        final String component;
        final int user;
        Decoration(NativeTaskClient.Task task, Rect area) {
            nativeBounds = new Rect(task.bounds);
            this.area = new Rect(area);
            component = task.component;
            user = task.user;
        }
        final java.util.List<View> borders = new java.util.ArrayList<>();
        int order, layer;
        boolean focused;
        FrameLayout title, corner;
        WindowManager.LayoutParams titleParams, cornerParams;
    }

    private void subtractFrontWindows(android.graphics.Region visible, Decoration current) {
        for (Occluder other : occluders) {
            if (other.order == current.order) continue;
            boolean inFront = current.layer >= 0 && other.layer >= 0
                    ? other.layer < current.layer
                    : !current.focused && (other.focused || other.order < current.order);
            if (!inFront) continue;
            visible.op(other.frame, android.graphics.Region.Op.DIFFERENCE);
            visible.op(other.caption, android.graphics.Region.Op.DIFFERENCE);
        }
        for (LiveMiniWindow live : miniatures.values()) {
            if (!live.miniature && live.view.isAttachedToWindow())
                visible.op(live.bounds, android.graphics.Region.Op.DIFFERENCE);
        }
    }

    // Crop the actual input window along with its pixels. The exposed drag area remains usable.
    private Rect exposedControl(Rect target, Decoration owner) {
        android.graphics.Region region = new android.graphics.Region(target);
        subtractFrontWindows(region, owner);
        return largestExposedPart(region);
    }

    static Rect largestExposedPart(android.graphics.Region region) {
        android.graphics.RegionIterator pieces = new android.graphics.RegionIterator(region);
        Rect piece = new Rect(), largest = new Rect();
        while (pieces.next(piece)) {
            if ((long) piece.width() * piece.height() > (long) largest.width() * largest.height())
                largest.set(piece);
        }
        return largest;
    }

    private void positionControl(FrameLayout host, WindowManager.LayoutParams lp, Rect target, Decoration owner) {
        Rect exposed = exposedControl(target, owner);
        if (exposed.isEmpty()) {
            host.setVisibility(View.INVISIBLE);
            return;
        }
        host.setVisibility(View.VISIBLE);
        View content = host.getChildAt(0);
        FrameLayout.LayoutParams layout = (FrameLayout.LayoutParams) content.getLayoutParams();
        if (layout.width != target.width() || layout.height != target.height()) {
            layout.width = target.width();
            layout.height = target.height();
            content.setLayoutParams(layout);
        }
        content.setTranslationX(target.left - exposed.left);
        content.setTranslationY(target.top - exposed.top);
        if (host.isAttachedToWindow()) align(host, lp, exposed);
        else {
            lp.x = exposed.left; lp.y = exposed.top;
            lp.width = exposed.width(); lp.height = exposed.height();
        }
    }

    @SuppressLint("RtlHardcoded") // Task coordinates are in physical screen space.
    private FrameLayout controlHost(View content, Rect size) {
        FrameLayout host = new FrameLayout(windowContext);
        host.addView(content, new FrameLayout.LayoutParams(size.width(), size.height(), Gravity.TOP | Gravity.LEFT));
        return host;
    }

    // Draw only exposed edges. Separate thin, non-touchable strips keep the app interior clear.
    private boolean updateBorders() {
        for (java.util.Map.Entry<Integer, Decoration> item : decorations.entrySet()) {
            Decoration current = item.getValue();
            Rect frame = current.frame;
            int width = Math.min(dp(3), Math.min(frame.width(), frame.height()) / 2);
            Rect[] edges = {
                    new Rect(frame.left, frame.top, frame.right, frame.top + width),
                    new Rect(frame.left, frame.bottom - width, frame.right, frame.bottom),
                    new Rect(frame.left, frame.top + width, frame.left + width, frame.bottom - width),
                    new Rect(frame.right - width, frame.top + width, frame.right, frame.bottom - width)
            };
            int used = 0;
            for (int edge = 0; edge < edges.length; edge++) {
                android.graphics.Region visible = new android.graphics.Region(edges[edge]);
                subtractFrontWindows(visible, current);
                android.graphics.RegionIterator pieces = new android.graphics.RegionIterator(visible);
                Rect part = new Rect();
                while (pieces.next(part)) {
                    View strip;
                    if (used < current.borders.size()) {
                        strip = current.borders.get(used);
                        align(strip, (WindowManager.LayoutParams) strip.getLayoutParams(), part);
                    } else {
                        strip = new View(windowContext);
                        strip.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                        WindowManager.LayoutParams lp = params(part.width(), part.height(), part.left, part.top);
                        lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                        lp.alpha = Math.min(0.8f, getSystemService(android.hardware.input.InputManager.class)
                                .getMaximumObscuringOpacityForTouch());
                        lp.setTitle("EdgeSwitch freeform border " + item.getKey());
                        if (!add(strip, lp)) return false;
                        current.borders.add(strip);
                        alignAfterLayout(strip, lp, new Rect(part));
                    }
                    if (!Integer.valueOf(edge).equals(strip.getTag())) {
                        GradientDrawable.Orientation[] directions = {GradientDrawable.Orientation.TOP_BOTTOM,
                                GradientDrawable.Orientation.BOTTOM_TOP, GradientDrawable.Orientation.LEFT_RIGHT,
                                GradientDrawable.Orientation.RIGHT_LEFT};
                        strip.setBackground(new GradientDrawable(directions[edge], new int[]{
                                0xff101824, 0xff101824, current.focused ? 0xff59e8ff : 0xffedf3ff, 0xffffffff}));
                        strip.setTag(edge);
                    }
                    used++;
                }
            }
            while (current.borders.size() > used) {
                View extra = current.borders.remove(current.borders.size() - 1);
                overlays.remove(extra);
                overlayOrigins.remove(extra);
                wm.removeViewImmediate(extra);
            }
        }
        return true;
    }

    private void align(View view, WindowManager.LayoutParams lp, Rect target) {
        if (view == null || lp == null || !view.isAttachedToWindow()) return;
        // Android may translate overlay gravity into its own containing-frame origin. Measure
        // that offset from the actual attached view instead of assuming an origin of (0,0).
        android.graphics.Point origin = overlayOrigins.get(view);
        if (origin == null) {
            if (view.getWidth() <= 0 || view.getHeight() <= 0) return;
            int[] actual = new int[2];
            view.getLocationOnScreen(actual);
            origin = new android.graphics.Point(actual[0] - lp.x, actual[1] - lp.y);
            overlayOrigins.put(view, origin);
        }
        // Use one measured origin per attached view. Never accumulate corrections from a
        // pending layout while processing rapid drag events.
        int nextX = target.left - origin.x;
        int nextY = target.top - origin.y;
        if (nextX == lp.x && nextY == lp.y && lp.width == target.width()
                && lp.height == target.height()) return;
        lp.x = nextX; lp.y = nextY; lp.width = target.width(); lp.height = target.height();
        try { TemporaryFloatingVisibility.update(wm,view, lp); } catch (RuntimeException ignored) { }
    }

    private void alignAfterLayout(View view, WindowManager.LayoutParams lp, Rect target) {
        view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                                                 int ol, int ot, int or, int ob) {
                if (v.getWidth() <= 0 || v.getHeight() <= 0) return;
                v.removeOnLayoutChangeListener(this);
                v.post(() -> { if (!destroyed && overlays.contains(v)) align(v, lp, target); });
            }
        });
        view.post(() -> { if (!destroyed && overlays.contains(view)) align(view, lp, target); });
    }

    private boolean reuseCompletedGesture(FreeformSession.Snapshot state, Rect area, int freeformCount) {
        int id = reuseCompletedGestureTask;
        reuseCompletedGestureTask = -1;
        if (id < 0 || freeformCount != 1 || state.entries.size() != 1
                || decorations.size() != 1 || !miniatures.isEmpty() || occluders.size() != 1
                || TemporaryFloatingVisibility.hidden()) return false;
        Decoration d = decorations.get(id);
        FreeformSession.Entry entry = state.entries.get(id);
        if (d == null || entry == null || entry.minimized || entry.liveWindow || entry.temporarilyHidden
                || !d.area.equals(area) || !d.component.equals(entry.component) || d.title == null || d.corner == null
                || d.borders.size() != 4 || overlays.size() != 6
                || !overlays.stream().allMatch(View::isAttachedToWindow)) return false;
        for (NativeTaskClient.Task task : state.tasks) {
            if (task.id != id || task.user != d.user || !d.component.equals(task.component)
                    || task.display != 0 || task.mode != 5 || !task.visible || task.focused != d.focused
                    || task.layerOrder != d.layer || !d.nativeBounds.equals(task.bounds)) continue;
            Rect actual = new Rect(task.frame.isEmpty() ? task.bounds : task.frame);
            return actual.intersect(area) && d.frame.equals(actual) && entry.popup.equals(task.bounds);
        }
        return false;
    }

    private void alignDecoration(NativeTaskClient.Task observed, Rect area) {
        int id = observed.id;
        Decoration decor = decorations.get(id);
        if (decor == null || !decor.component.equals(observed.component) || decor.user != observed.user
                || observed.mode != 5 || observed.display != 0 || observed.frame.isEmpty()
                || observed.bounds.isEmpty()) return;
        Rect shown = new Rect(observed.frame);
        if (!shown.intersect(area)) return;
        decor.frame.set(shown);
        decor.nativeBounds.set(observed.bounds);
        for (Occluder occluder : occluders) {
            if (occluder.order == decor.order) {
                occluder.frame.set(shown);
                occluder.caption.set(FreeformGeometry.caption(shown, area, dp(40)));
            }
        }
        updateBorders();
        for (Decoration d : decorations.values()) {
            positionControl(d.title, d.titleParams, FreeformGeometry.caption(d.frame, area, dp(40)), d);
            positionControl(d.corner, d.cornerParams, FreeformGeometry.corner(d.frame, dp(30)), d);
        }
    }

    private boolean addFullscreenRestore(NativeTaskClient.Task task, Rect area) {
        // Fullscreen content must not retain the detached title bar or resize handle.
        TextView restore = control("▣", R.string.freeform_restore, () -> operate(task, "restore", null));
        restore.setTextSize(18f);
        restore.setBackground(background(true));
        int size = dp(38);
        Rect target = new Rect(area.right - size - dp(4), area.top + dp(4),
                area.right - dp(4), area.top + dp(4) + size);
        WindowManager.LayoutParams lp = params(size, size, target.left, target.top);
        lp.setTitle("EdgeSwitch freeform restore " + task.id);
        boolean added = add(restore, lp);
        if (added) alignAfterLayout(restore, lp, target);
        return added;
    }

    private boolean addTitle(NativeTaskClient.Task task, Rect title, Rect area, Decoration decor) {
        LinearLayout bar = new LinearLayout(windowContext);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(background(false));
        ImageView icon = new ImageView(windowContext);
        icon.setImageDrawable(nativeIcon(task));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setPadding(dp(4), dp(4), dp(4), dp(4));
        int buttonWidth = Math.min(dp(40), Math.max(1, title.width() / 6));
        // Reserve the caption buttons and label space on narrow floating windows.
        int captionIcon=Math.min(AppIconSize.pixels(windowContext,30),buttonWidth);
        bar.addView(icon, new LinearLayout.LayoutParams(captionIcon,title.height()));
        TextView label = new TextView(windowContext);
        label.setText(nativeLabel(task));
        label.setTextColor(Color.WHITE);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setTextSize(12f);
        label.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(label, new LinearLayout.LayoutParams(0, title.height(), 1f));
        WindowManager.LayoutParams lp = params(title.width(), title.height(), title.left, title.top);
        lp.setTitle("EdgeSwitch freeform title " + task.id);
        bar.addView(control("‹", R.string.freeform_back, () -> operate(task, "back", null)),
                new LinearLayout.LayoutParams(buttonWidth, title.height()));
        int minimizeLabel = FreeformMinimizeStyle.live(this) ? R.string.freeform_miniaturize : R.string.freeform_minimize;
        bar.addView(control("−", minimizeLabel, () -> operate(task, "minimize", null)), new LinearLayout.LayoutParams(buttonWidth, title.height()));
        if (task.mode == 5) {
            label.setOnClickListener(v -> operate(task, "focus", null));
            drag(label, bar, lp, task, area, 0);
            icon.setOnClickListener(v -> operate(task, "focus", null));
            drag(icon, bar, lp, task, area, 0);
        }
        bar.addView(control("□", R.string.freeform_maximize,
                () -> operate(task, "maximize", null)),
                new LinearLayout.LayoutParams(buttonWidth, title.height()));
        bar.addView(control("×", R.string.freeform_close, () -> operate(task, "close", null)),
                new LinearLayout.LayoutParams(buttonWidth, title.height()));
        FrameLayout host = controlHost(bar, title);
        decor.title = host; decor.titleParams = lp;
        positionControl(host, lp, title, decor);
        boolean added = add(host, lp);
        if (added && host.getVisibility() == View.VISIBLE) alignAfterLayout(host, lp, exposedControl(title, decor));
        return added;
    }

    private boolean addResize(NativeTaskClient.Task task, Rect handle, Rect area, Decoration decor) {
        TextView view = control("◢", R.string.freeform_resize, () -> {});
        view.setTextSize(16f);
        view.setBackground(background(false));
        WindowManager.LayoutParams lp = params(handle.width(), handle.height(), handle.left, handle.top);
        lp.setTitle("EdgeSwitch freeform corner " + task.id);
        drag(view, view, lp, task, area, 1);
        FrameLayout host = controlHost(view, handle);
        decor.corner = host; decor.cornerParams = lp;
        positionControl(host, lp, handle, decor);
        boolean added = add(host, lp);
        if (added && host.getVisibility() == View.VISIBLE) alignAfterLayout(host, lp, exposedControl(handle, decor));
        return added;
    }

    private boolean addBubble(NativeTaskClient.Task task, FreeformSession.Entry entry,
                              Rect area, int index, boolean numbered) {
        int size = Math.min(AppIconSize.pixels(windowContext,54),Math.min(area.width(),area.height()));
        if (size <= 0) return false;
        int x = entry.bubbleX < 0 ? area.right - size - dp(6) : entry.bubbleX;
        int y = entry.bubbleY < 0 ? area.top + dp(64) + index * (size + dp(8)) : entry.bubbleY;
        x = FreeformTaskPolicy.clamp(x, area.left, area.right - size);
        y = FreeformTaskPolicy.clamp(y, area.top, area.bottom - size);
        FrameLayout bubble = new FrameLayout(windowContext);
        bubble.setBackground(background(true));
        ImageView image = new ImageView(windowContext);
        image.setImageDrawable(nativeIcon(task)); // Exact activity icon, then package icon; no icon pack.
        int inset = Math.min(AppIconSize.pixels(windowContext,7),size/4);
        image.setPadding(inset,inset,inset,inset);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        bubble.addView(image, new FrameLayout.LayoutParams(size, size));
        if (numbered) {
            TextView badge = new TextView(windowContext);
            badge.setText(String.valueOf(task.id));
            badge.setTextSize(9f); badge.setTextColor(Color.WHITE);
            badge.setGravity(Gravity.CENTER); badge.setBackground(background(false));
            bubble.addView(badge, new FrameLayout.LayoutParams(dp(25), dp(16), Gravity.BOTTOM | Gravity.END));
        }
        bubble.setContentDescription(getString(R.string.freeform_restore_app, nativeLabel(task), task.id));
        bubble.setOnClickListener(v -> operate(task, "restore", null));
        WindowManager.LayoutParams lp = params(size, size, x, y);
        lp.setTitle("EdgeSwitch freeform bubble " + task.id);
        drag(bubble, bubble, lp, task, area, 2);
        boolean added = add(bubble, lp);
        if (added) {TemporaryFloatingVisibility.mark(bubble,true,TemporaryFloatingVisibility.taskKey(task));alignAfterLayout(bubble, lp, new Rect(x, y, x + size, y + size));}
        return added;
    }

    /**
     * A gesture owns one task and one bounded root process. Motion events coalesce into the
     * latest desired rectangle; the UI moves BOTH controls only on observed surface geometry.
     * No speculative title/corner movement or unbounded command queue.
     */
    private final class GestureRun implements Runnable {
        final NativeTaskClient.Task task;
        final Rect area;
        private Rect wanted;
        private boolean finished, cancelled;
        GestureRun(NativeTaskClient.Task task, Rect area) {
            this.task = task; this.area = new Rect(area);
        }
        synchronized void offer(Rect bounds, boolean end) {
            if (cancelled) return;
            wanted = new Rect(bounds); finished = end; notifyAll();
        }
        synchronized void cancel() { cancelled = true; notifyAll(); }
        @Override public void run() {
            boolean success = false;
            try (NativeTaskClient.Gesture pipe = new NativeTaskClient(FreeformOverlayService.this).new Gesture(task)) {
                while (true) {
                    Rect next; boolean end;
                    synchronized (this) {
                        // Prevent an orphan process/worker if Android never sends ACTION_UP.
                        long deadline = SystemClock.elapsedRealtime() + 15000;
                        while (wanted == null && !cancelled) {
                            long left = deadline - SystemClock.elapsedRealtime();
                            if (left <= 0) { cancelled = true; break; }
                            wait(left);
                        }
                        if (cancelled) break;
                        next = wanted; wanted = null; end = finished;
                    }
                    NativeTaskClient.Task observed = pipe.send(next, end);
                    if (observed == null || observed.id != task.id || !task.component.equals(observed.component)) break;
                    main.post(() -> {
                        if (!destroyed && screenReady && activeGesture == this)
                            alignDecoration(observed, area);
                    });
                    if (end) {
                        success = FreeformSession.finishGesture(FreeformOverlayService.this, observed, next);
                        break;
                    }
                }
            } catch (Exception failure) { /* Report only after reconciling actual task state. */ }
            final boolean ok = success;
            main.post(() -> {
                if (destroyed || activeGesture != this) return;
                activeGesture = null;
                dragging = 0;
                reuseCompletedGestureTask = ok ? task.id : -1;
                complete(ok);
            });
        }
    }

    private void drag(View target, View window, WindowManager.LayoutParams lp,
                      NativeTaskClient.Task task, Rect area, int kind) {
        View.OnTouchListener touch = new View.OnTouchListener() {
            float downX, downY;
            int initialX, initialY, dx, dy;
            boolean moved, down;
            GestureRun gesture;
            Rect startBounds;
            final int slop = ViewConfiguration.get(windowContext).getScaledTouchSlop();
            Rect desired() {
                Rect next = new Rect(startBounds);
                Rect safe = FreeformGeometry.contentArea(area, dp(40));
                if (kind == 0) next.offset(dx, dy);
                else {
                    next.right = Math.max(next.left + dp(150), next.right + dx);
                    next.bottom = Math.max(next.top + dp(180), next.bottom + dy);
                    next.right = Math.min(next.right, safe.right);
                    next.bottom = Math.min(next.bottom, safe.bottom);
                }
                return FreeformGeometry.fit(next, safe, dp(150));
            }
            @Override public boolean onTouch(View view, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        if (busy || stopping || destroyed || dragging > 0) return false;
                        if (kind != 2) {
                            Decoration current = decorations.get(task.id);
                            if (current == null || !current.component.equals(task.component)
                                    || current.user != task.user || current.nativeBounds.isEmpty()) return false;
                            // The previous move/resize may have updated these attached controls
                            // without replacing their listeners. Start from verified Android bounds.
                            startBounds = new Rect(current.nativeBounds);
                        }
                        down = true; moved = false; dx = 0; dy = 0; gesture = null;
                        downX = event.getRawX(); downY = event.getRawY();
                        int[] actual = new int[2]; window.getLocationOnScreen(actual);
                        initialX = actual[0]; initialY = actual[1];
                        dragging++;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                    case MotionEvent.ACTION_UP:
                        if (!down) return false;
                        dx = Math.round(event.getRawX() - downX);
                        dy = Math.round(event.getRawY() - downY);
                        if (Math.abs(dx) > slop || Math.abs(dy) > slop) moved = true;
                        boolean end = event.getActionMasked() == MotionEvent.ACTION_UP;
                        if (!moved) {
                            if (end) { down = false; dragging = 0; view.performClick(); }
                            return true;
                        }
                        if (kind == 2) {
                            int x = FreeformTaskPolicy.clamp(initialX + dx, area.left, area.right - lp.width);
                            int y = FreeformTaskPolicy.clamp(initialY + dy, area.top, area.bottom - lp.height);
                            align(window, lp, new Rect(x, y, x + lp.width, y + lp.height));
                            if (end) { down = false; dragging = 0; moveBubble(task, x, y); }
                            return true;
                        }
                        if (gesture == null) {
                            gesture = new GestureRun(task, area);
                            activeGesture = gesture; busy = true;
                            worker.execute(gesture);
                        }
                        gesture.offer(desired(), end);
                        if (end) down = false;
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        if (!down) return false;
                        down = false;
                        if (gesture != null) gesture.cancel();
                        else { dragging = 0; if(kind!=2)signature = ""; requestRefresh(); }
                        return true;
                    default: return true;
                }
            }
        };
        if(kind==2)BubbleMenu.install(target,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                menuActions(task),touch,true);
        else target.setOnTouchListener(kind==0?TemporaryFloatingVisibility.hideHold(touch):touch);
    }

    private BubbleMenu.Actions menuActions(NativeTaskClient.Task task){
        return new BubbleMenu.Actions(()->operate(task,"restore",null),()->operate(task,"maximize",null),
                ()->TemporaryFloatingVisibility.hideOne(TemporaryFloatingVisibility.taskKey(task)),
                ()->operate(task,"close",null));
    }
    private void moveBubble(NativeTaskClient.Task task, int x, int y) {
        if (busy || stopping || destroyed) return;
        busy = true;
        worker.execute(() -> {
            boolean ok = FreeformSession.moveBubble(this, task.id, task.component, x, y);
            main.post(() -> complete(ok));
        });
    }

    private Runnable pendingOperation;
    private boolean pendingClose;

    private void operate(NativeTaskClient.Task task, String action, Rect bounds) {
        if(stopping||destroyed)return;
        if(protectedPreview(task)&&("restore".equals(action)||"showMiniature".equals(action)
                ||"maximize".equals(action)||"nativeInput".equals(action)||"focus".equals(action))){
            // Do not re-show a protected task on a virtual display. The actual top
            // class is used only when already available; the foreground detector
            // still verifies any shared-activity screen when it appears fullscreen.
            ComponentName top=ComponentName.unflattenFromString(task.top);
            String klass=top!=null&&task.pkg.equals(top.getPackageName())?top.getClassName():null;
            if(za.co.edgeswitch.sidebar.AppLockController.intercept(this,task.pkg,klass,()->operate(task,"maximize",null)))return;
            if(!"maximize".equals(action)){operate(task,"maximize",null);return;}
        }
        if (busy) {
            boolean close = "close".equals(action);
            if (pendingClose && !close) return;
            Rect requested = bounds == null ? null : new Rect(bounds);
            pendingOperation = () -> operate(task, action, requested);
            pendingClose = close;
            return;
        }
        Rect area;
        try { area = displayAreaFor(wm); }
        catch (RuntimeException unavailable) { return; }
        if (area.isEmpty()) return;
        busy = true;
        reuseCompletedGestureTask = -1;
        previousWindowState = null;
        if ("maximize".equals(action)) maximizing = task;
        LiveMiniWindow live=miniatures.get(task.id);
        if(live!=null)live.input.cancel();
        main.removeCallbacks(poll); main.removeCallbacks(periodicPoll);
        // Do not leave standalone border strips on the old surface while Android reparents it.
        if ("minimize".equals(action) || "maximize".equals(action) || "close".equals(action) || "nativeInput".equals(action)) {
            Decoration decor = decorations.remove(task.id);
            if (decor != null) {
                java.util.ArrayList<View> old = new java.util.ArrayList<>(decor.borders);
                if (decor.title != null) old.add(decor.title);
                if (decor.corner != null) old.add(decor.corner);
                for (View view : old) {
                    overlays.remove(view);
                    overlayOrigins.remove(view);
                    try { wm.removeViewImmediate(view); } catch (RuntimeException ignored) { }
                }
                signature = "";
            }
        }
        worker.execute(() -> {
            boolean ok;
            try { ok = FreeformSession.operate(this, task.id, task.component, action, bounds, area); }
            catch (RuntimeException failure) { ok = false; }
            final boolean result = ok;
            main.post(() -> {
                if (result && "nativeInput".equals(action)) keyboardPlacement = new KeyboardPlacement(task);
                if ("maximize".equals(action)) {
                    if (result) lastMaximized = task;
                    maximizing = null;
                }
                complete(result, false);
            });
        });
    }

    private void complete(boolean ok) { complete(ok, true); }

    private void complete(boolean ok, boolean rebuild) {
        if (destroyed) return;
        busy = false;
        if (!ok) Toast.makeText(this, R.string.freeform_operation_unverified, Toast.LENGTH_LONG).show();
        if (rebuild) signature = "";
        if (pendingOperation != null) {
            Runnable next = pendingOperation;
            pendingOperation = null;
            pendingClose = false;
            next.run();
            return;
        }
        requestRefresh();
    }
}
