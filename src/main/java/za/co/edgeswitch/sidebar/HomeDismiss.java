package za.co.edgeswitch.sidebar;

/** Match Android's own Home-close notifications, not unrelated dialog dismissals. */
final class HomeDismiss {
    private HomeDismiss() {}
    static boolean shouldClose(String action, String reason) {
        return "android.intent.action.CLOSE_SYSTEM_DIALOGS".equals(action)
                && ("homekey".equals(reason) || "gestureNav".equals(reason));
    }
}
