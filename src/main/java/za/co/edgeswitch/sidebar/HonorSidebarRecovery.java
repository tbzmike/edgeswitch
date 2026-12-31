package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;

/** Local runtime intent, never imported by settings backup. No monitor, wakelock or alarm. */
final class HonorSidebarRecovery {
    private static final String WATCHDOG = "shizuku_watchdog", WATCHDOG_LAST = "watchdog_last";
    private static final String PREFS = "honor_sidebar_runtime";
    private static final String WANTED = "wanted", STARTED = "last_start", RECOVERED = "last_recovered", MANUAL_STOP = "manual_stop";
    static final String LABEL = "HONOR background protection";
    static final String SYSTEM_RECOVERY = "recover_sidebar_after_unexpected_close";
    private HonorSidebarRecovery() {}
    static boolean supported() {
        return SidebarRecoveryPolicy.isHonor(Build.MANUFACTURER, Build.BRAND);
    }
    private static SharedPreferences state(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
    static long lastStarted(Context c){return state(c).getLong(STARTED,0);}
    static boolean wanted(Context c) {
        return state(c).getBoolean(WANTED,false);
    }
    static boolean recoveryEnabled(Context c){return supported() || watchdogEnabled(c);}
    // Android 15+ can refuse a foreground-service PendingIntent recovery
    // once the process and overlay are gone. Request system-managed service
    // restart as the primary path; the authorized helper remains a backup.
    static boolean systemRecoveryEnabled(Context c){
        return Ui.prefs(c).getBoolean(SYSTEM_RECOVERY,true);
    }
    static void refreshRestartPolicy(Context c){
        if(!SidebarService.running)return;
        try{c.startService(new Intent(c,SidebarService.class));}
        catch(RuntimeException unavailable){
            android.util.Log.w("EdgeHonorWatchdog","Could not refresh system recovery policy",unavailable);
        }
    }
    static boolean watchdogEnabled(Context c){return HonorWatchdog.supported()&&state(c).getBoolean(WATCHDOG,false);}
    static boolean watchdogRecoveryAllowed(Context c){
        long last=state(c).getLong(WATCHDOG_LAST,0);
        return watchdogEnabled(c)&&canRecover(c)&&(last==0||System.currentTimeMillis()-last>=600000);
    }
    static void watchdogRecovered(Context c){state(c).edit().putLong(WATCHDOG_LAST,System.currentTimeMillis()).commit();}
    static void ready(Context c, boolean recovered) {
        SharedPreferences.Editor editor=state(c).edit();
        if(!recovered)editor.remove(WATCHDOG_LAST);
        editor.putBoolean(WANTED,true).putLong(STARTED,System.currentTimeMillis())
                .putBoolean(RECOVERED,recovered).putBoolean(MANUAL_STOP,false).commit();
    }
    static void stopped(Context c) {
        if(wanted(c))state(c).edit().putBoolean(WANTED,false).commit();
    }
    static void manualStop(Context c) {
        state(c).edit().putBoolean(WANTED,false).putBoolean(MANUAL_STOP,true).commit();HonorWatchdog.stop(c);
    }
    static boolean permitsBoot(Context c) {
        return !recoveryEnabled(c) || !state(c).getBoolean(MANUAL_STOP,false);
    }
    static boolean canRecover(Context c) {
        return SidebarRecoveryPolicy.recover(systemRecoveryEnabled(c)||watchdogEnabled(c),wanted(c),Settings.canDrawOverlays(c));
    }
    static boolean canRecoverSystem(Context c){
        return systemRecoveryEnabled(c)&&canRecover(c)&&PostUpdatePolicy.permits(c,lastStarted(c));
    }
    static boolean canResumeExplicitOpen(Context c){
        return systemRecoveryEnabled(c)&&wanted(c)&&Settings.canDrawOverlays(c);
    }
    static void show(Activity a) {
        if(!supported())return;
        SharedPreferences s=state(a);
        long started=s.getLong(STARTED,0);
        PowerManager power=a.getSystemService(PowerManager.class);
        String exempt=power!=null&&power.isIgnoringBatteryOptimizations(a.getPackageName())?"Exempt":"Not exempt";
        String info="Automatic sidebar recovery: "+(systemRecoveryEnabled(a)?"On":"Off")+" while the sidebar is running."
                +"\nShizuku watchdog: "+HonorWatchdog.status(a)
                +"\nAndroid battery optimization: "+exempt
                +"\nLast sidebar start: "+(started==0?"Not recorded":date(started)+(s.getBoolean(RECOVERED,false)?" (system recovery)":" (normal start)"))
                +"\nLast watchdog restore: "+(s.getLong(WATCHDOG_LAST,0)==0?"Not recorded":date(s.getLong(WATCHDOG_LAST,0)))
                +"\nLast process exit: "+lastExit(a)
                +"\n\nIn HONOR Settings, open App launch. For EdgeSwitch and Shizuku, turn off Manage automatically and allow auto-launch, secondary launch and background activity. Exempt both from battery optimization, and lock EdgeSwitch in Recents if available."
                +"\n\nAndroid may still prevent recovery. Manual Stop and Android Force stop remain effective. No system apps are changed.";
        new AlertDialog.Builder(a).setTitle(LABEL).setMessage(info)
                .setNeutralButton("Shizuku watchdog",(d,w)->watchdogOptions(a))
                .setPositiveButton("App info",(d,w)->open(a,new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",a.getPackageName(),null))))
                .setNegativeButton("Close",null).show();
    }
    static void watchdogOptions(Activity a){
        if(!HonorWatchdog.supported()){
            new AlertDialog.Builder(a).setTitle("Shizuku watchdog")
                .setMessage("Requires Android 11 or later (any manufacturer).").setPositiveButton("OK",null).show();return;
        }
        boolean on=watchdogEnabled(a);
        String detail="Status: "+HonorWatchdog.status(a)+"\n\nOptional backup recovery using an authorized non-root Shizuku service. "
                +"It waits for an unexpected process death, checks Android's exit reason and tries once if Android has not already recovered. When enabled, the system-managed sidebar restart is the primary path. "
                +"Manual stop, force-stop and ambiguous exit reasons are respected. No polling or wake locks. "
                +"Keep Shizuku running. If permission is denied, authorize EdgeSwitch in Shizuku and reopen this setting. If Android kills both processes, recovery may not work.";
        new AlertDialog.Builder(a).setTitle("Shizuku watchdog").setMessage(detail)
                .setNeutralButton("Battery settings",(d,w)->open(a,new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)))
                .setPositiveButton(on?"Turn off":"Turn on",(d,w)->{
                    state(a).edit().putBoolean(WATCHDOG,!on).commit();HonorWatchdog.sync(a);refreshRestartPolicy(a);
                    if(!on&&!ShizukuEnable.allowed()&&a instanceof MainActivity)((MainActivity)a).requestWatchdogPermission();
                    else watchdogOptions(a);
                }).setNegativeButton("Close",null).show();
    }
    private static void open(Activity a,Intent intent){
        try{a.startActivity(intent);}catch(RuntimeException unavailable){
            try{a.startActivity(new Intent(Settings.ACTION_SETTINGS));}catch(RuntimeException ignored){}
        }
    }
    private static String date(long time){return DateFormat.getDateTimeInstance().format(new Date(time));}
    private static String lastExit(Context c) {
        if(Build.VERSION.SDK_INT<30)return "Not available on this Android version";
        try {
            ActivityManager am=c.getSystemService(ActivityManager.class);
            if(am==null)return "Unavailable";
            List<ApplicationExitInfo> history=am.getHistoricalProcessExitReasons(c.getPackageName(),0,8);
            for(ApplicationExitInfo exit:history){
                if(!c.getPackageName().equals(exit.getProcessName()))continue;
                String reason;
                switch(exit.getReason()){
                    case ApplicationExitInfo.REASON_LOW_MEMORY: reason="Low memory";break;
                    case ApplicationExitInfo.REASON_CRASH: reason="App crash";break;
                    case ApplicationExitInfo.REASON_CRASH_NATIVE: reason="Native crash";break;
                    case ApplicationExitInfo.REASON_ANR: reason="Not responding";break;
                    case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: reason="Resource usage";break;
                    case ApplicationExitInfo.REASON_USER_REQUESTED: reason="Android reported user-requested stop";break;
                    case ApplicationExitInfo.REASON_SIGNALED: reason="Process terminated by signal "+exit.getStatus();break;
                    default:reason="Android reason "+exit.getReason()+" (cause not confirmed)";
                }
                return reason+" · "+date(exit.getTimestamp());
            }
        }catch(RuntimeException unavailable){return "Unavailable";}
        return "No record";
    }
}
