package za.co.edgeswitch.sidebar;

public final class PixelSwipePolicyTest {
    private static void check(boolean result) { if (!result) throw new AssertionError(); }
    public static void main(String[] args) {
        String launcher = "com.google.android.apps.nexuslauncher";
        check(PixelSwipePolicy.canRead(launcher, PixelSwipePolicy.CALL));
        check(!PixelSwipePolicy.canRead(launcher, "put_swipe_enabled"));
        check(!PixelSwipePolicy.canRead(null, PixelSwipePolicy.CALL));
        check(!PixelSwipePolicy.canRead("com.android.shell", PixelSwipePolicy.CALL));
        check(!PixelSwipePolicy.canRead("com.google.android.apps.nexuslauncher.clone", PixelSwipePolicy.CALL));
        check(!PixelSwipePolicy.canRead(launcher, null));
        check(!PixelSwipePolicy.acceptsLaunch(true, false));
        check(PixelSwipePolicy.acceptsLaunch(true, true));
        check(PixelSwipePolicy.acceptsLaunch(false, false));
        check(PixelSwipePolicy.acceptsLaunch(false, true));
        System.out.println("PASS: 10 swipe toggle authorization and fallback checks");
    }
}
