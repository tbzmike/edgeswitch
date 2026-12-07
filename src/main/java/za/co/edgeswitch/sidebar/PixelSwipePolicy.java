package za.co.edgeswitch.sidebar;

final class PixelSwipePolicy {
    static final String PREF = "pixel_swipe_search";
    static final String CALL = "get_swipe_enabled";
    static final String RESULT = "enabled";
    static final String AUTOMATIC = "za.co.edgeswitch.sidebar.extra.PIXEL_AUTO_SEARCH";

    private PixelSwipePolicy() {}

    static boolean canRead(String caller, String method) {
        return "com.google.android.apps.nexuslauncher".equals(caller) && CALL.equals(method);
    }

    static boolean acceptsLaunch(boolean automatic, boolean enabled) {
        return !automatic || enabled;
    }
}
