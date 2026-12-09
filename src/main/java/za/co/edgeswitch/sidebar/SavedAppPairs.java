package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.util.List;

final class SavedAppPairs {
    private static final String KEY="saved_split_app_pairs_v1";

    private SavedAppPairs() {}

    static List<AppPairLedger.Pair> load(Context context) {
        return AppPairLedger.decode(Ui.prefs(context).getString(KEY,""));
    }

    static boolean save(Context context,ComponentName first,ComponentName second) {
        if(first==null||second==null) return false;
        AppPairLedger.Pair pair=AppPairLedger.create(first.flattenToString(),second.flattenToString());
        if(pair==null) return false;
        SharedPreferences prefs=Ui.prefs(context);
        prefs.edit().putString(KEY,AppPairLedger.save(prefs.getString(KEY,""),pair)).apply();
        return true;
    }

    static void remove(Context context,AppPairLedger.Pair pair) {
        SharedPreferences prefs=Ui.prefs(context);
        String value=AppPairLedger.remove(prefs.getString(KEY,""),pair);
        if(value.isEmpty()) prefs.edit().remove(KEY).apply();
        else prefs.edit().putString(KEY,value).apply();
    }

    /** Never launch a fallback alias, a disabled package, or a component that lost its launcher filter. */
    static boolean activeLauncher(Context context,ComponentName name) {
        return launcher(context,name,false);
    }

    /** Check an exact launcher without mistaking a disabled component for a frozen package. */
    static boolean selectableLauncher(Context context,ComponentName name) {
        return launcher(context,name,true);
    }

    private static boolean launcher(Context context,ComponentName name,boolean includeFrozen) {
        if(name==null || context.getPackageName().equals(name.getPackageName())) return false;
        try {
            PackageManager pm=context.getPackageManager();
            Intent request=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setPackage(name.getPackageName());
            for(ResolveInfo resolved:pm.queryIntentActivities(request,includeFrozen?AppLaunch.MATCH_INACTIVE:0)) {
                ActivityInfo info=resolved.activityInfo;
                if(info==null||!info.exported||info.applicationInfo==null
                        ||!name.getPackageName().equals(info.packageName)||!name.getClassName().equals(info.name)) continue;
                return (info.permission==null || context.checkSelfPermission(info.permission)==PackageManager.PERMISSION_GRANTED)
                        && (info.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_INSTALLED)!=0
                        && (includeFrozen || !AppLaunch.isDisabled(pm,info.applicationInfo))
                        && AppLaunch.isLauncherComponentEnabled(pm,info);
            }
        } catch (RuntimeException unavailable) {
            // Package could be uninstalled, frozen or replaced while the panel is open.
        }
        return false;
    }
}
