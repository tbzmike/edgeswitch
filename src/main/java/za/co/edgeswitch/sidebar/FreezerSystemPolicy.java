package za.co.edgeswitch.sidebar;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Preinstalled alone is not a reason to block a manual freeze. */
final class FreezerSystemPolicy {
    private static final Set<String> CORE = new HashSet<>(Arrays.asList(
            "android", "com.android.systemui", "com.android.settings", "com.android.shell",
            "com.android.phone", "com.android.server.telecom", "com.android.keychain",
            "com.android.providers.settings", "com.android.providers.telephony",
            "com.android.providers.media", "com.android.providers.media.module",
            "com.google.android.providers.media.module",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller",
            "com.android.packageinstaller", "com.google.android.packageinstaller",
            "com.android.networkstack", "com.google.android.networkstack",
            "com.android.networkstack.tethering", "com.google.android.networkstack.tethering",
            "com.android.networkstack.inprocess", "com.android.connectivity.resources",
            "com.google.android.connectivity.resources", "com.android.se"));

    private FreezerSystemPolicy() {}

    static boolean protectedPackage(String pkg,int uid,boolean apex,Set<String> active) {
        return pkg==null || uid<0 || uid%100_000<10_000 || apex || CORE.contains(pkg) || active.contains(pkg);
    }
}
