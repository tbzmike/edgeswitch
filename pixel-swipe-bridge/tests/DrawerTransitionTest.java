package za.co.edgeswitch.pixelsearch;

import java.lang.reflect.Proxy;
import java.util.ArrayList;

public final class DrawerTransitionTest {
    private static final Object HOME = new Object(), DRAWER = new Object(), RECENTS = new Object();
    private static int launches, cancellations;
    private interface StateListener {
        void onStateTransitionStart(Object state);
        void onStateTransitionComplete(Object state);
    }
    private static void check(boolean v, String reason) { if (!v) throw new AssertionError(reason); }
    private static StateListener startingAt(Object settled) {
        DrawerTransition handler = new DrawerTransition(HOME, DRAWER, settled, () -> launches++, () -> cancellations++);
        return (StateListener) Proxy.newProxyInstance(StateListener.class.getClassLoader(),
                new Class<?>[]{StateListener.class}, handler);
    }
    public static void main(String[] args) {
        StateListener restored = startingAt(DRAWER);
        restored.onStateTransitionComplete(DRAWER);
        check(launches == 0, "startup restoration of the same open drawer must not launch");
        StateListener cb = startingAt(HOME);
        ArrayList<StateListener> listeners = new ArrayList<>();
        listeners.add(cb);
        check(listeners.remove(cb), "callback can be removed on detach");
        cb.onStateTransitionStart(DRAWER);
        check(launches == 0, "drag start must never launch");
        cb.onStateTransitionComplete(HOME);
        check(launches == 0, "canceled drag");
        cb.onStateTransitionStart(RECENTS);
        cb.onStateTransitionComplete(RECENTS);
        check(launches == 0, "overview gesture");
        cb.onStateTransitionStart(DRAWER);
        cb.onStateTransitionComplete(DRAWER);
        check(launches == 0, "arrival from recents");
        cb.onStateTransitionComplete(HOME);
        cb.onStateTransitionComplete(DRAWER);
        check(launches == 1, "late or missing transition-start callback");
        cb.onStateTransitionComplete(DRAWER);
        check(launches == 1, "duplicate callback");
        cb.onStateTransitionStart(HOME);
        cb.onStateTransitionStart(DRAWER);
        cb.onStateTransitionComplete(DRAWER);
        check(launches == 2, "quick swipe while Home animation was settling");
        cb.onStateTransitionStart(HOME);
        cb.onStateTransitionStart(DRAWER);
        cb.onStateTransitionStart(DRAWER);
        cb.onStateTransitionComplete(DRAWER);
        check(launches == 3, "repeated drawer start preserves Home origin");
        cb.onStateTransitionComplete(DRAWER);
        check(launches == 3, "duplicate completion does not launch again");
        cb.onStateTransitionComplete(HOME);
        cb.onStateTransitionStart(DRAWER);
        cb.onStateTransitionComplete(DRAWER);
        check(launches == 4, "each completed Home-to-drawer transition fires without a cooldown");
        int before = cancellations;
        cb.onStateTransitionStart(HOME);
        check(cancellations == before + 1, "Home cancels a pending launch");
        System.out.println("PASS: 13 drawer transition integration cases");
    }
}
