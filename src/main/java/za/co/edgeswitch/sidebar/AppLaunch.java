package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

final class AppLaunch {
    static final String ROOT_OPT_IN = "root_app_enable";
    static int recentLimit(android.content.SharedPreferences prefs) {
        return RecentLimit.normalized(prefs.getInt(RecentLimit.PREF,RecentLimit.DEFAULT));
    }
    private static final String RECENT_TARGET="recent_target:";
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
        // Only confirmed launcher dispatches use this overload; action rows and external observers do not.
        HelperSuggestions.launched(context,component.getPackageName());
    }

    static void remember(Context context,String key) { remember(context,key,null); }

    static synchronized void remember(Context context,String key,String target) {
        if (AppOrder.isContact(key) && !ContactSearch.allowed(context)) return;
        android.content.SharedPreferences p=Ui.prefs(context);
        java.util.List<String> old=AppOrder.decode(p.getString("recent",""));
        java.util.List<String> next=RecentLimit.remember(old,key);
        android.content.SharedPreferences.Editor editor=p.edit().putString("recent",AppOrder.encode(next));
        java.util.Set<String> retained=new java.util.HashSet<>(next);
        for(String removed:old)if(!retained.contains(removed))
            editor.remove(RECENT_TARGET+removed).remove(RecentLaunchTime.key(removed));
        if(retained.contains(key))editor.putString(RecentLaunchTime.key(key),Long.toString(System.currentTimeMillis()));
        if(target!=null&&target.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)*"))
            editor.putString(RECENT_TARGET+key,target);
        editor.apply();
    }

    static String recentTarget(android.content.SharedPreferences prefs,String key) {
        String remembered=prefs.getString(RECENT_TARGET+key,null);
        if(remembered!=null)return remembered;
        int slash=key.indexOf('/');
        if(slash<1||slash==key.length()-1||key.indexOf('/',slash+1)>=0)return null;
        String pkg=key.substring(0,slash);
        return pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)*")?pkg:null;
    }

    static java.util.Set<String> recentPackages(Context context) {
        android.content.SharedPreferences prefs=Ui.prefs(context);
        java.util.Set<String> result=new java.util.HashSet<>();
        int remaining=recentLimit(prefs);
        for(String key:AppOrder.decode(prefs.getString("recent",""))){
            if(remaining--<=0)break;
            if(AppOrder.isContact(key)&&!ContactSearch.allowed(context))continue;
            String target=recentTarget(prefs,key);
            if(target!=null)result.add(target);
        }
        return result;
    }

    static synchronized void forgetContactHistory(Context context) {
        android.content.SharedPreferences prefs=Ui.prefs(context);
        String old=prefs.getString("recent","");
        String sanitized=AppOrder.encode(AppOrder.withoutContactActions(AppOrder.decode(old)));
        if(!old.equals(sanitized)){
            android.content.SharedPreferences.Editor edit=prefs.edit().putString("recent",sanitized);
            for(String key:AppOrder.decode(old))if(AppOrder.isContact(key))
                edit.remove(RECENT_TARGET+key).remove(RecentLaunchTime.key(key));
            edit.apply();
        }
    }
}
