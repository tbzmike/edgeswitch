package za.co.edgeswitch.sidebar;

import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.*;
import android.provider.Telephony;
import android.telecom.TelecomManager;
import android.view.inputmethod.InputMethodManager;
import java.util.*;

/** Dedicated private rule store, deliberately excluded from general EdgeSwitch backups. */
final class AppLockConfig {
    static final String ENABLED="enabled", ADVANCED="advanced", APPS="whole_apps", FEATURES="activity_features", HIDE_NOTIFICATIONS="hide_notifications", AUTO_ADD="auto_add_new_apps";
    static final String USE_BIOMETRICS="use_biometrics", AUTH_PREFIX="auth:", TIMEOUT_PREFIX="relock:";
    private static final String AUTO_SINCE="auto_since",AUTO_SEEN="auto_seen";
    private AppLockConfig(){}
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("private_app_lock",Context.MODE_PRIVATE);}
    static boolean enabled(Context c){return prefs(c).getBoolean(ENABLED,false);}
    static boolean advanced(Context c){return prefs(c).getBoolean(ADVANCED,false);}
    static Set<String> apps(Context c){return new HashSet<>(prefs(c).getStringSet(APPS,Collections.emptySet()));}
    static Set<String> features(Context c){return new HashSet<>(prefs(c).getStringSet(FEATURES,Collections.emptySet()));}
    static boolean hideNotifications(Context c){return enabled(c)&&prefs(c).getBoolean(HIDE_NOTIFICATIONS,true);}
    static boolean protectedPackage(Context c,String pkg){
        if(!enabled(c)||pkg==null)return false;
        if(apps(c).contains(pkg))return advanced(c)||!isPreinstalled(c,pkg);
        if(advanced(c))for(String key:features(c))if(key.startsWith(pkg+"/"))return true;
        return AppLockScreenRules.protectedPackage(c,pkg);
    }
    static String match(Context c,String pkg,String klass){
        if(!enabled(c)||pkg==null||AppLockControls.suspended(c))return null;
        String match=apps(c).contains(pkg)?pkg:null;
        String key=AppLockPolicy.feature(pkg,klass);
        if(match==null&&advanced(c)&&key!=null&&features(c).contains(key))match=key;
        return match!=null&&eligible(c,pkg,excluded(c))?match:null;
    }
    static int authMode(Context c,String key){return key==null?0:prefs(c).getInt(AUTH_PREFIX+key,0);}
    static boolean useBiometrics(Context c,String key){
        int mode=authMode(c,key);
        return mode==1||(mode==0&&prefs(c).getBoolean(USE_BIOMETRICS,true));
    }
    static int relockSeconds(Context c,String key){
        if(key==null)return 0;
        int value=prefs(c).getInt(TIMEOUT_PREFIX+key,0);
        return value==30||value==60||value==300?value:0;
    }
    static void ruleOptions(Context c,String key,int auth,int timeout){
        if(key==null||auth<0||auth>2||(timeout!=0&&timeout!=30&&timeout!=60&&timeout!=300))return;
        prefs(c).edit().putInt(AUTH_PREFIX+key,auth).putInt(TIMEOUT_PREFIX+key,timeout).apply();
    }
    static boolean newAppsEnabled(Context c){return prefs(c).getBoolean(AUTO_ADD,false);}
    static synchronized void setNewAppsEnabled(Context c,boolean enabled){
        if(enabled&&!newAppsEnabled(c)){
            Set<String> seen=new HashSet<>();
            long since=System.currentTimeMillis();
            try{for(PackageInfo p:c.getPackageManager().getInstalledPackages(AppLaunch.MATCH_INACTIVE))
                if(p.packageName!=null)seen.add(NewAppEnrollmentPolicy.identity(p.packageName,p.firstInstallTime));}
            catch(RuntimeException unavailable){return;}
            prefs(c).edit().putBoolean(AUTO_ADD,true).putLong(AUTO_SINCE,since).putStringSet(AUTO_SEEN,seen).apply();
        }else if(!enabled)prefs(c).edit().putBoolean(AUTO_ADD,false).remove(AUTO_SINCE).remove(AUTO_SEEN).apply();
        syncNewApps(c);
    }
    static void syncNewApps(Context c){
        NewInstallEvents.sync(c,"app-lock",newAppsEnabled(c),AppLockConfig::reconcileNewApps);
    }
    private static synchronized void reconcileNewApps(Context c,List<PackageInfo> packages,Set<String> added){
        SharedPreferences p=prefs(c);
        if(!newAppsEnabled(c))return;
        long since=p.getLong(AUTO_SINCE,0);
        if(since<=0)return;
        Set<String> seen=new HashSet<>(p.getStringSet(AUTO_SEEN,Collections.emptySet()));
        Set<String> next=apps(c),excluded=excluded(c);
        for(PackageInfo candidate:packages){
            String pkg=candidate.packageName;
            if(!newAppsEnabled(c)||p.getLong(AUTO_SINCE,0)!=since)return;
            if(pkg==null)continue;
            boolean newInstall=NewAppEnrollmentPolicy.newlyInstalled(pkg,candidate.firstInstallTime,since,seen,added.contains(pkg));
            seen.add(NewAppEnrollmentPolicy.identity(pkg,candidate.firstInstallTime));
            if(newInstall&&candidate.applicationInfo!=null&&!preinstalled(candidate.applicationInfo)&&eligible(c,pkg,excluded))next.add(pkg);
        }
        if(newAppsEnabled(c)&&p.getLong(AUTO_SINCE,0)==since)
            p.edit().putStringSet(AUTO_SEEN,seen).putStringSet(APPS,next).apply();
    }
    static boolean secure(Context c){KeyguardManager m=c.getSystemService(KeyguardManager.class);return m!=null&&m.isDeviceSecure();}
    static boolean locked(Context c){KeyguardManager m=c.getSystemService(KeyguardManager.class);return m==null||m.isDeviceLocked();}
    static synchronized void toggle(Context c,String pref,String key,boolean on){
        Set<String> s=APPS.equals(pref)?apps(c):features(c);
        if(on)s.add(key);else s.remove(key);
        prefs(c).edit().putStringSet(pref,s).apply();
    }
    /** Exclude Android, current/alternate launchers, IMEs and default phone/SMS apps. */
    static Set<String> excluded(Context c){
        HashSet<String> set=new HashSet<>();
        set.add(c.getPackageName());
        set.add("android");
        PackageManager pm=c.getPackageManager();
        try{for(ResolveInfo r:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),AppLaunch.MATCH_INACTIVE))
            if(r.activityInfo!=null)set.add(r.activityInfo.packageName);}catch(RuntimeException ignored){}
        try{TelecomManager t=c.getSystemService(TelecomManager.class);if(t!=null&&t.getDefaultDialerPackage()!=null)set.add(t.getDefaultDialerPackage());}catch(RuntimeException ignored){}
        try{String p=Telephony.Sms.getDefaultSmsPackage(c);if(p!=null)set.add(p);}catch(RuntimeException ignored){}
        try{InputMethodManager m=c.getSystemService(InputMethodManager.class);if(m!=null)m.getInputMethodList().forEach(i->set.add(i.getPackageName()));}catch(RuntimeException ignored){}
        return set;
    }
    static boolean preinstalled(ApplicationInfo info){
        return info!=null&&(info.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0;
    }
    static boolean isPreinstalled(Context c,String pkg){
        try{return preinstalled(c.getPackageManager().getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE));}
        catch(PackageManager.NameNotFoundException|RuntimeException unavailable){return false;}
    }
    static boolean eligible(Context c,String pkg,Set<String> excluded){
        if(pkg==null||excluded.contains(pkg))return false;
        try{
            PackageManager pm=c.getPackageManager();
            ApplicationInfo info=pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
            if(preinstalled(info)){
                if(!AppLockPreinstalledPolicy.eligible(pkg,advanced(c),true,false))return false;
                // Fail closed if the platform cannot establish the current critical-role state.
                PackageInfo details=pm.getPackageInfo(pkg,AppLaunch.MATCH_INACTIVE);
                if(FreezerSystemTargets.protectedPackage(info,FreezerSystemTargets.apex(details),FreezerSystemTargets.active(c)))return false;
            }
            return !pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg),AppLaunch.MATCH_INACTIVE).isEmpty();
        }catch(PackageManager.NameNotFoundException|RuntimeException absent){return false;}
    }
    static boolean declared(Context c,String pkg,String cls){
        if(pkg==null||cls==null||cls.isEmpty())return false;
        try{
            c.getPackageManager().getActivityInfo(new ComponentName(pkg,cls.startsWith(".")?pkg+cls:cls),AppLaunch.MATCH_INACTIVE);
            return true;
        }catch(PackageManager.NameNotFoundException|RuntimeException missing){return false;}
    }
    static Set<String> validApps(Context c,Set<String> excluded){
        Set<String> result=apps(c);
        result.removeIf(p->!eligible(c,p,excluded));
        return result;
    }
    static Set<String> validFeatures(Context c,Set<String> excluded){
        Set<String> result=features(c);
        result.removeIf(k->{int i=k.indexOf('/');return i<=0||!eligible(c,k.substring(0,i),excluded)
                ||!declared(c,k.substring(0,i),k.substring(i+1));});
        return result;
    }
}
