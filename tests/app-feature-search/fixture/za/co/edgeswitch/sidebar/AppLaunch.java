package za.co.edgeswitch.sidebar;
public final class AppLaunch {
    public static final int MATCH_INACTIVE=2;
    static boolean isLauncherComponentEnabled(android.content.pm.PackageManager pm,android.content.pm.ActivityInfo i){return i.enabled;}
    static boolean isDisabled(android.content.pm.PackageManager pm,android.content.pm.ApplicationInfo a){return !a.enabled;}
}
