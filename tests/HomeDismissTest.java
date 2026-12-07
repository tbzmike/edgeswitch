package za.co.edgeswitch.sidebar;

public final class HomeDismissTest {
    private static void check(boolean result) { if (!result) throw new AssertionError(); }
    public static void main(String[] args) {
        String event = "android.intent.action.CLOSE_SYSTEM_DIALOGS";
        check(HomeDismiss.shouldClose(event,"homekey"));
        check(HomeDismiss.shouldClose(event,"gestureNav"));
        check(!HomeDismiss.shouldClose(event,"recentapps"));
        check(!HomeDismiss.shouldClose(event,"assist"));
        check(!HomeDismiss.shouldClose(event,null));
        check(!HomeDismiss.shouldClose("other","homekey"));
        check(!HomeDismiss.shouldClose(null,"homekey"));
        System.out.println("PASS: 7 Home dismissal event routing cases");
    }
}
