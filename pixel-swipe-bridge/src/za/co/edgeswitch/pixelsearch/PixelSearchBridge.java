package za.co.edgeswitch.pixelsearch;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.EditText;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.lang.reflect.Proxy;
import java.util.WeakHashMap;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class PixelSearchBridge implements IXposedHookLoadPackage {
    private static final String LAUNCHER = "com.google.android.apps.nexuslauncher";
    private static final String DRAWER = "com.android.launcher3.allapps.ActivityAllAppsContainerView";
    private static final String STATE_LISTENER = "com.android.launcher3.statemanager.StateManager$StateListener";
    private static final String STATE = "com.android.launcher3.LauncherState";
    private static final String EDGE = "za.co.edgeswitch.sidebar";
    private static final String ACTION = EDGE + ".action.OPEN_SEARCH";
    private static final Uri SWIPE_SETTINGS = Uri.parse("content://" + EDGE + ".pixel_swipe");
    private static final String AUTOMATIC = EDGE + ".extra.PIXEL_AUTO_SEARCH";
    private static final int PIXEL_16_907 = 907;
    private final WeakHashMap<EditText, Tap> drawers = new WeakHashMap<>();
    private final PixelAppShortcuts appShortcuts=new PixelAppShortcuts();
    private final PixelNativeSplit nativeSplit=new PixelNativeSplit();
    private PendingHandoff pendingHandoff;
    private int verifiedVersion;
    private final WeakHashMap<View, Boolean> observedDrawers = new WeakHashMap<>();
    private boolean reportedListenerFailure;

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam p) {
        if (!LAUNCHER.equals(p.packageName) || !LAUNCHER.equals(p.processName)) return;
        try {
            XposedHelpers.findAndHookMethod(DRAWER, p.classLoader, "onFinishInflate",
                    new XC_MethodHook() {
                        @Override protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                View drawer = (View) param.thisObject;
                                Context context = drawer.getContext();
                                if (!compatible(context)) return;
                                observeDrawer(drawer, p.classLoader);
                                Object candidate = XposedHelpers.getObjectField(drawer,"mSearchContainer");
                                if (!(candidate instanceof View)) return;
                                View search = (View) candidate;
                                int expected = context.getResources().getIdentifier(
                                        "search_container_all_apps","id",LAUNCHER);
                                if (expected == 0 || search.getId() != expected) return;
                                Object editor = search instanceof EditText ? search :
                                        XposedHelpers.callMethod(search,"getEditText");
                                if (editor instanceof EditText) drawers.put((EditText)editor,new Tap(drawer));
                            } catch (Throwable ignored) {
                                // Unexpected layout/version: leave the standard search intact.
                            }
                        }
                    });
            XposedHelpers.findAndHookMethod(TextView.class, "onTouchEvent", MotionEvent.class,
                    new XC_MethodHook() {
                        @Override protected void beforeHookedMethod(MethodHookParam param) {
                            if (drawers.isEmpty() || !(param.thisObject instanceof EditText)) return;
                            EditText editor = (EditText)param.thisObject;
                            Tap tap = drawers.get(editor);
                            if (tap == null || !(param.args[0] instanceof MotionEvent)) return;
                            try {
                                MotionEvent ev = (MotionEvent)param.args[0];
                                View view = tap.drawer.get();
                                if (view != null && ev.getActionMasked() == MotionEvent.ACTION_DOWN
                                        && isDrawerOpen(view)) cancelHandoff(view);
                                if (!tap.update(editor, ev) || !isDrawerOpen(tap) || !launch(editor.getContext(), false)) return;
                                cancelHandoff(tap.drawer.get());
                                // Prevent the default ACTION_UP opening Pixel's IME. Feed cancel
                                // to the original widget handler, not through a second touch hook.
                                MotionEvent cancel = MotionEvent.obtain(ev);
                                try {
                                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                                    de.robv.android.xposed.XposedBridge.invokeOriginalMethod(
                                            param.method, editor, new Object[]{cancel});
                                } finally {
                                    cancel.recycle();
                                    param.setResult(true);
                                }
                            } catch (Throwable ignored) {
                                // No state or query leaves Pixel Launcher if handoff is unavailable.
                            }
                        }
                    });
        } catch (Throwable ignored) {
            // Unsupported launcher or framework; do not affect Home.
        }
    }

    private static Activity drawerActivity(View drawer) {
        Object embedded = XposedHelpers.getObjectField(drawer, "mActivityContext");
        if (embedded instanceof Activity) return (Activity) embedded;
        Context context = drawer.getContext();
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            Context next = ((ContextWrapper) context).getBaseContext();
            if (next == context) break;
            context = next;
        }
        return null;
    }

    private void reportListenerFailure(Throwable failure) {
        if (!reportedListenerFailure) {
            reportedListenerFailure = true;
            XposedBridge.log("EdgeSwitch swipe bridge: " + failure.getClass().getSimpleName());
        }
    }

    private void observeDrawer(View drawer, ClassLoader loader) {
        if (observedDrawers.put(drawer, true) != null) return;
        final View.OnAttachStateChangeListener lifecycle = new View.OnAttachStateChangeListener() {
            Object manager, listener;
            @Override public void onViewAttachedToWindow(View view) {
                if (listener != null) return;
                try {
                    Activity activity = drawerActivity(view);
                    if (activity == null) return;
                    // Ignore secondary displays and non-home activities.
                    if (activity.getDisplay() == null
                            || activity.getDisplay().getDisplayId() != android.view.Display.DEFAULT_DISPLAY) return;
                    nativeSplit.attach(activity);
                    try {appShortcuts.attach(activity);}
                    catch(RuntimeException unavailable) { /* Keep swipe and split working. */ }
                    manager = XposedHelpers.getObjectField(activity, "mStateManager");
                    if (manager == null) return;
                    Object stateManager = manager;
                    Class<?> state = XposedHelpers.findClass(STATE, loader);
                    Object home = XposedHelpers.getStaticObjectField(state, "NORMAL");
                    Object allApps = XposedHelpers.getStaticObjectField(state, "ALL_APPS");
                    Class<?> api = XposedHelpers.findClass(STATE_LISTENER, loader);
                    DrawerTransition callback = new DrawerTransition(home, allApps,
                            XposedHelpers.getObjectField(stateManager, "mCurrentStableState"),
                            () -> postHandoff(view, activity, stateManager, allApps),
                            () -> cancelHandoff(view));
                    listener = Proxy.newProxyInstance(loader, new Class<?>[]{api}, (proxy, method, args) -> {
                        try {
                            return callback.invoke(proxy, method, args);
                        } catch (Throwable failure) {
                            reportListenerFailure(failure);
                            return null;
                        }
                    });
                    XposedHelpers.callMethod(stateManager, "addStateListener", listener);
                    XposedBridge.log("EdgeSwitch swipe bridge: Pixel Launcher 907 drawer listener active");
                } catch (Throwable failure) {
                    listener = null;
                    manager = null;
                    reportListenerFailure(failure);
                }
            }
            @Override public void onViewDetachedFromWindow(View view) {
                cancelHandoff(view);
                try {
                    if (manager != null && listener != null)
                        XposedHelpers.callMethod(manager, "removeStateListener", listener);
                } catch (Throwable failure) {
                    reportListenerFailure(failure);
                } finally {
                    listener = null;
                    manager = null;
                }
            }
        };
        drawer.addOnAttachStateChangeListener(lifecycle);
        if (drawer.isAttachedToWindow()) lifecycle.onViewAttachedToWindow(drawer);
    }

    private void postHandoff(View drawer, Activity activity, Object manager, Object allApps) {
        cancelHandoff(null);
        PendingHandoff request = new PendingHandoff(drawer, activity, manager, allApps);
        pendingHandoff = request;
        drawer.post(request);
    }

    private void cancelHandoff(View drawer) {
        PendingHandoff p = pendingHandoff;
        if (p == null || (drawer != null && p.drawer != drawer)) return;
        pendingHandoff = null;
        p.drawer.removeCallbacks(p);
    }

    private final class PendingHandoff implements Runnable {
        final View drawer;
        final Activity activity;
        final Object manager, allApps;
        final long started = SystemClock.uptimeMillis();
        private boolean policyRequested;
        private HandoffWait.Policy policy = HandoffWait.Policy.PENDING;

        PendingHandoff(View drawer, Activity activity, Object manager, Object allApps) {
            this.drawer = drawer;
            this.activity = activity;
            this.manager = manager;
            this.allApps = allApps;
        }

        @Override public void run() {
            if (pendingHandoff != this) return;
            try {
                KeyguardManager keyguard = activity.getSystemService(KeyguardManager.class);
                boolean eligible = drawer.isAttachedToWindow() && !activity.isFinishing()
                        && !activity.isDestroyed() && keyguard != null && !keyguard.isKeyguardLocked()
                        && XposedHelpers.getObjectField(manager, "mState") == allApps;
                boolean ready = eligible && drawer.isShown() && activity.hasWindowFocus()
                        && Boolean.TRUE.equals(XposedHelpers.callMethod(manager, "isInStableState", allApps));
                long elapsed = SystemClock.uptimeMillis() - started;
                switch (HandoffWait.next(elapsed, eligible, ready, policy)) {
                    case START:
                        cancelHandoff(drawer);
                        if (!launch(activity, true))
                            XposedBridge.log("EdgeSwitch swipe bridge: search entry unavailable");
                        break;
                    case WAIT:
                        // Let the provider warm up while Launcher is still regaining focus.
                        // Each callback is scoped to this one committed drawer entry.
                        if (!policyRequested) requestPolicy();
                        drawer.postDelayed(this, HandoffWait.delay(elapsed, ready));
                        break;
                    case ABANDON:
                        cancelHandoff(drawer);
                        if (eligible && policy != HandoffWait.Policy.DENY)
                            XposedBridge.log(policy == HandoffWait.Policy.PENDING
                                    ? "EdgeSwitch swipe bridge: setting check timed out"
                                    : "EdgeSwitch swipe bridge: drawer did not regain focus");
                        break;
                }
            } catch (Throwable failure) {
                cancelHandoff(drawer);
                reportListenerFailure(failure);
            }
        }
        private void requestPolicy() {
            policyRequested = true;
            Context app = activity.getApplicationContext();
            // A cold app process may take time. Never wait on its provider on Launcher's UI thread.
            new Thread(() -> {
                boolean enabled = false;
                try {
                    Bundle result = app.getContentResolver().call(
                            SWIPE_SETTINGS, "get_swipe_enabled", null, null);
                    enabled = result != null && result.getBoolean("enabled", false);
                } catch (RuntimeException unavailable) {
                    // Missing or denied provider: leave stock drawer, keeping manual search tap available.
                }
                final boolean permitted = enabled;
                drawer.post(() -> {
                    if (pendingHandoff != this) return;
                    drawer.removeCallbacks(this);
                    policy = permitted ? HandoffWait.Policy.ALLOW : HandoffWait.Policy.DENY;
                    run();
                });
            }, "EdgeSwitch swipe setting").start();
        }
    }

    private boolean compatible(Context context) throws PackageManager.NameNotFoundException {
        if (verifiedVersion == 0) verifiedVersion = context.getPackageManager().getPackageInfo(LAUNCHER, 0)
                .getLongVersionCode() == PIXEL_16_907 ? 1 : -1;
        return verifiedVersion == 1;
    }

    private static boolean isDrawerOpen(Tap tap) {
        return isDrawerOpen(tap.drawer.get());
    }

    private static boolean isDrawerOpen(View view) {
        return view != null && view.isShown()
                && Boolean.TRUE.equals(XposedHelpers.callMethod(view,"isInAllApps"));
    }

    private boolean launch(Context context, boolean automatic) {
        Intent openSearch = new Intent(ACTION).setComponent(
                new ComponentName(EDGE,EDGE + ".OpenSearchActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(AUTOMATIC, automatic);
        if (context.getPackageManager().resolveActivity(openSearch, PackageManager.MATCH_DEFAULT_ONLY) == null)
            return false;
        context.startActivity(openSearch);
        return true;
    }

    private static final class Tap {
        final WeakReference<View> drawer;
        private final TapGate gate = new TapGate();
        Tap(View v) { drawer = new WeakReference<>(v); }
        boolean update(View view, MotionEvent ev) {
            return gate.event(ev.getActionMasked(), ev.getPointerCount(), ev.getX(), ev.getY(),
                    ev.getEventTime()-ev.getDownTime(), view.getWidth(), view.getHeight(),
                    ViewConfiguration.get(view.getContext()).getScaledTouchSlop(),
                    ViewConfiguration.getLongPressTimeout());
        }
    }
}
