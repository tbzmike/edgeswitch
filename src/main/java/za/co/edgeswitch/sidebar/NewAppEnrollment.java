package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.provider.Telephony;
import android.telecom.TelecomManager;
import android.view.inputmethod.InputMethod;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Opt-in, installation-event-driven enrollment. Never freezes or starts the engine. */
final class NewAppEnrollment {
    static final String ENABLED="auto_add_new_apps", SINCE="auto_add_since", SEEN="auto_add_seen";
    static final String AUTO_SELECTED="auto_add_selected";
    static final String LABEL="Automatically add new apps to Freezer";
    private NewAppEnrollment() {}
    static boolean enabled(Context c) {
        return AutoFreeze.prefs(c).getBoolean(ENABLED,false);
    }
    /** Called only when an explicit opt-in change completes, from a finite worker.
     * Snapshot current installation identities before enabling, so existing apps
     * are never enrolled just because the switch has been toggled on. */
    static boolean configure(Context c,boolean enable) {
        final Context app=c.getApplicationContext();
        Set<String> baseline=new HashSet<>();
        long since=System.currentTimeMillis();
        if(enable){
            try{
                for(PackageInfo p:app.getPackageManager().getInstalledPackages(AppLaunch.MATCH_INACTIVE))
                    if(p.packageName!=null&&p.firstInstallTime>0)
                        baseline.add(NewAppEnrollmentPolicy.identity(p.packageName,p.firstInstallTime));
            }catch(RuntimeException unavailable){return false;}
        }
        synchronized(AutoFreeze.class) {
            SharedPreferences p=AutoFreeze.prefs(app);
            if(!p.edit().putBoolean(ENABLED,enable)
                    .putLong(SINCE,enable?since:0)
                    .putStringSet(SEEN,baseline).commit())return false;
        }
        sync(app);
        return true;
    }
    static void sync(Context c) {
        NewInstallEvents.sync(c,"freezer",enabled(c),NewAppEnrollment::collect);
    }
    private static void collect(Context c,List<PackageInfo> candidates,Set<String> added){
        SharedPreferences p=AutoFreeze.prefs(c);
        long since=p.getLong(SINCE,0);
        if(since<=0||!enabled(c))return;
        Set<String> seen=new HashSet<>(p.getStringSet(SEEN,Collections.emptySet()));
        Set<String> observed=new HashSet<>();
        Set<String> enroll=new HashSet<>();
        for(PackageInfo info:candidates){
            String pkg=info.packageName;
            if(pkg==null||info.firstInstallTime<=0)continue;
            String key=NewAppEnrollmentPolicy.identity(pkg,info.firstInstallTime);
            if(!NewAppEnrollmentPolicy.newlyInstalled(pkg,info.firstInstallTime,since,seen,added.contains(pkg)))
                continue;
            if(info.applicationInfo==null)continue;
            observed.add(key);
            if(AutoFreeze.eligible(c,info.applicationInfo)
                    && !protectedTarget(c,info.applicationInfo))enroll.add(pkg);
        }
        if(observed.isEmpty())return;
        synchronized(AutoFreeze.class){
            if(!enabled(c)||p.getLong(SINCE,0)!=since)return; // switched off or re-enabled
            Set<String> currentSeen=new HashSet<>(p.getStringSet(SEEN,Collections.emptySet()));
            Set<String> selected=AutoFreeze.selected(c);
            Set<String> auto=new HashSet<>(p.getStringSet(AUTO_SELECTED,Collections.emptySet()));
            for(PackageInfo info:candidates){
                String key=NewAppEnrollmentPolicy.identity(info.packageName,info.firstInstallTime);
                if(!observed.contains(key)||!currentSeen.add(key))continue;
                if(enroll.contains(info.packageName)&&selected.add(info.packageName))auto.add(info.packageName);
            }
            p.edit().putStringSet(SEEN,currentSeen).putStringSet(AutoFreeze.APPS,selected)
                    .putStringSet(AUTO_SELECTED,auto).apply();
        }
    }
    private static boolean protectedTarget(Context c,ApplicationInfo app){
        String pkg=app.packageName;
        if(EnableCommand.providerProtected(pkg))return true;
        try{
            PackageManager pm=c.getPackageManager();
            Set<String> active=FreezerSystemTargets.active(c);
            // Keep candidate launchers/keyboards out even before the user makes
            // them the default; never disable active device/admin or phone roles.
            if(FreezerSystemTargets.protectedPackage(app,false,active))return true;
            if(!pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME).setPackage(pkg),AppLaunch.MATCH_INACTIVE).isEmpty())return true;
            if(!pm.queryIntentServices(new Intent(InputMethod.SERVICE_INTERFACE)
                    .setPackage(pkg),AppLaunch.MATCH_INACTIVE).isEmpty())return true;
            TelecomManager telecom=c.getSystemService(TelecomManager.class);
            return (telecom!=null&&pkg.equals(telecom.getDefaultDialerPackage()))
                    ||pkg.equals(Telephony.Sms.getDefaultSmsPackage(c));
        }catch(RuntimeException unavailable){return true;} // unknown critical role: do not enroll
    }
    /** Applies to previously auto-enrolled targets even after the toggle is off.
     * Recheck roles at freeze time in case an update/default changed their use.
     * Explicit manual selection remains under the existing Freezer policy. */
    static boolean protectedSelection(Context c,ApplicationInfo app){
        return AutoFreeze.prefs(c).getStringSet(AUTO_SELECTED,Collections.emptySet())
                .contains(app.packageName)&&protectedTarget(c,app);
    }
}
