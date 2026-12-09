package za.co.edgeswitch.sidebar;

import android.app.KeyguardManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.provider.Settings;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class FreezerSystemTargets {
    private FreezerSystemTargets() {}

    static boolean unlocked(Context c) {
        KeyguardManager lock=c.getSystemService(KeyguardManager.class);
        return lock!=null && lock.isDeviceSecure() && !lock.isDeviceLocked();
    }

    static Set<String> active(Context c) {
        Set<String> protectedApps=new HashSet<>();
        PackageManager pm=c.getPackageManager();
        ResolveInfo home=pm.resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.MATCH_DEFAULT_ONLY);
        if(home!=null&&home.activityInfo!=null) protectedApps.add(home.activityInfo.packageName);
        String imeSetting=Settings.Secure.getString(c.getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);
        ComponentName ime=imeSetting==null?null:ComponentName.unflattenFromString(imeSetting);
        if(ime!=null) protectedApps.add(ime.getPackageName());
        DevicePolicyManager manager=c.getSystemService(DevicePolicyManager.class);
        List<ComponentName> admins=manager==null?null:manager.getActiveAdmins();
        if(admins!=null) for(ComponentName admin:admins) protectedApps.add(admin.getPackageName());
        return protectedApps;
    }

    static boolean protectedPackage(ApplicationInfo app,boolean apex,Set<String> active) {
        String path=app.sourceDir;
        boolean platformResource=path!=null&&(path.startsWith("/apex/")||path.contains("/overlay/"));
        return FreezerSystemPolicy.protectedPackage(app.packageName,app.uid,apex||platformResource,active);
    }

    static boolean apex(PackageInfo info) { return Build.VERSION.SDK_INT>=29 && info.isApex; }

    static boolean canAutoFreeze(Context c,String pkg) {
        try {
            KeyguardManager lock=c.getSystemService(KeyguardManager.class);
            if(lock==null||!lock.isDeviceSecure())return false;
            PackageInfo p=c.getPackageManager().getPackageInfo(pkg,AppLaunch.MATCH_INACTIVE);
            return p.applicationInfo!=null&&AutoFreeze.system(p.applicationInfo)
                    &&AutoFreeze.manageable(c,p.applicationInfo)
                    &&!protectedPackage(p.applicationInfo,apex(p),active(c));
        } catch(PackageManager.NameNotFoundException|RuntimeException unavailable) { return false; }
    }

    static boolean canChange(Context c,String pkg,boolean freeze) {
        try {
            if(!unlocked(c)) return false;
            PackageInfo p=c.getPackageManager().getPackageInfo(pkg,AppLaunch.MATCH_INACTIVE);
            return p.applicationInfo!=null && (!freeze || !protectedPackage(p.applicationInfo,apex(p),active(c)));
        } catch(PackageManager.NameNotFoundException|RuntimeException unavailable) { return false; }
    }
}
