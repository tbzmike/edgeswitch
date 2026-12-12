package za.co.edgeswitch.pixelsearch;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;

/** Identifies committed drawer entries, even if Launcher skipped a start callback. */
final class DrawerTransition implements InvocationHandler {
    private final Object home, drawer;
    private final Runnable open, cancel;
    private Object settled;
    private boolean returningHome, armed, opened;

    DrawerTransition(Object home, Object drawer, Object settled, Runnable open, Runnable cancel) {
        this.home = home;
        this.drawer = drawer;
        this.settled = settled;
        this.open = open;
        this.cancel = cancel;
        opened = settled == drawer;
    }

    @Override public Object invoke(Object proxy, Method method, Object[] args) {
        switch (method.getName()) {
            case "onStateTransitionStart":
                Object target = args[0];
                if (target != drawer) {
                    cancel.run();
                    returningHome = target == home;
                    armed = false;
                    if (returningHome) opened = false;
                } else {
                    // Pixel can restart the same transition while a quick swipe interrupts Home.
                    // Don’t discard the original Home origin on repeated drawer starts.
                    armed = armed || settled == home || returningHome;
                    returningHome = false;
                }
                break;
            case "onStateTransitionComplete":
                Object previous = settled;
                settled = args[0];
                boolean handoff = settled == drawer && !opened && (armed || previous == home);
                armed = false;
                returningHome = false;
                if (settled != drawer) {
                    opened = false;
                    cancel.run();
                } else if (handoff) {
                    opened = true;
                    open.run();
                }
                break;
            case "equals": return proxy == args[0];
            case "hashCode": return System.identityHashCode(proxy);
            case "toString": return "EdgeSwitchDrawerStateListener";
            default: break;
        }
        return null;
    }
}
