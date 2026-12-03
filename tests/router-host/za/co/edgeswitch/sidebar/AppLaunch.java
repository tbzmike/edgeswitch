package za.co.edgeswitch.sidebar;
/** Settings resolution only needs the same PackageManager flags as the app catalog. */
final class AppLaunch {
    static final int MATCH_INACTIVE = android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS
            | android.content.pm.PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS;
}
