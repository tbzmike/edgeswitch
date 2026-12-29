package za.co.edgeswitch.sidebar;

import java.util.Set;

/** Installation identity stays constant on an ordinary app update. */
final class NewAppEnrollmentPolicy {
    private NewAppEnrollmentPolicy() {}
    static String identity(String pkg,long firstInstalled) {
        return pkg+"@"+firstInstalled;
    }
    static boolean newlyInstalled(String pkg,long firstInstalled,long since,Set<String> seen,boolean packageAdded) {
        // A real non-replacing PACKAGE_ADDED can also identify a new installation
        // if the wall clock was set backwards. A later reconciliation must be
        // conservative about existing packages previously hidden by Android.
        return pkg!=null && firstInstalled>0 && since>0 &&
                !seen.contains(identity(pkg,firstInstalled)) &&
                (packageAdded||firstInstalled>since);
    }
}
