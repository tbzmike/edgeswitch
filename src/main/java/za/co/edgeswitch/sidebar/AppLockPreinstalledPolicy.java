package za.co.edgeswitch.sidebar;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Narrow opt-in scope: ordinary built-in gallery, calculator and media apps.
 * Administrative, emergency, installer, Settings and permission routes never become lock rules. */
final class AppLockPreinstalledPolicy {
    private static final Set<String> ORDINARY=new HashSet<>(Arrays.asList(
        "com.android.calculator2","com.google.android.calculator","com.sec.android.app.popupcalculator",
        "com.miui.calculator","com.coloros.calculator","com.oplus.calculator","com.huawei.calculator",
        "com.hihonor.calculator","com.vivo.calculator",
        "com.android.gallery3d","com.google.android.apps.photos","com.sec.android.gallery3d",
        "com.miui.gallery","com.coloros.gallery3d","com.oplus.gallery","com.huawei.photos",
        "com.hihonor.photos","com.vivo.gallery",
        "com.android.music","com.sec.android.app.music","com.miui.player","com.huawei.music",
        "com.hihonor.music","com.oppo.music","com.vivo.music"
    ));
    private AppLockPreinstalledPolicy(){}
    static boolean eligible(String pkg,boolean advanced,boolean system,boolean protectedRole){
        return advanced&&system&&!protectedRole&&ORDINARY.contains(pkg);
    }
}
