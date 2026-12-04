package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

final class AppLaunch {
    static final String ROOT_OPT_IN = "root_app_enable";
    static final int MATCH_INACTIVE = PackageManager.MATCH_DISABLED_COMPONENTS
            | PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS;
    private AppLaunch() {}

    static Intent fromSidebar(ComponentName name) {
        // makeMainActivity provides MAIN + LAUNCHER, but has no flags. A Service requires NEW_TASK.
        return Intent.makeMainActivity(name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    }

    static Intent enabledIntent(PackageManager pm,ComponentName preferred) {
        try {
            ActivityInfo info = pm.getActivityInfo(preferred,0);
            if (info.exported && isLauncherComponentEnabled(pm,info)) return fromSidebar(preferred);
        } catch (PackageManager.NameNotFoundException | IllegalArgumentException ignored) {
            // The app may replace its launcher alias while being enabled or updated.
        }
        Intent alternative = pm.getLaunchIntentForPackage(preferred.getPackageName());
        if (alternative == null || alternative.getComponent() == null) return null;
        return alternative.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    }

    static boolean isDisabled(PackageManager pm, ApplicationInfo app) {
        switch (pm.getApplicationEnabledSetting(app.packageName)) {
            case PackageManager.COMPONENT_ENABLED_STATE_ENABLED: return false;
            case PackageManager.COMPONENT_ENABLED_STATE_DISABLED:
            case PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER:
            case PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED: return true;
            default: return !app.enabled;
        }
    }

    static boolean isLauncherComponentEnabled(PackageManager pm,ActivityInfo info) {
        int override = pm.getComponentEnabledSetting(new ComponentName(info.packageName,info.name));
        if (override == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return true;
        return override == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && info.enabled;
    }

    static void remember(Context context,ComponentName component) {
        remember(context,component.flattenToString());
    }

    static synchronized void remember(Context context,String key) {
        if (AppOrder.isContact(key) && !ContactSearch.allowed(context)) return;
        android.content.SharedPreferences p = Ui.prefs(context);
        p.edit().putString("recent",AppOrder.encode(AppOrder.remember(
                AppOrder.decode(p.getString("recent","")),key,16))).apply();
    }

    static synchronized void forgetContactHistory(Context context) {
        android.content.SharedPreferences prefs=Ui.prefs(context);
        String old=prefs.getString("recent","");
        String sanitized=AppOrder.encode(AppOrder.withoutContactActions(AppOrder.decode(old)));
        if(!old.equals(sanitized)) prefs.edit().putString("recent",sanitized).apply();
    }
}
