package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import java.util.HashSet;
import java.util.Set;

final class ScreenAiPrefs {
    private static final String ENABLE="enabled",CAPTURE="capture_consent",APPS="allowed_apps",ALL_SUPPORTED="all_supported_apps",SCREENSHOT="protect_screenshots";
    private ScreenAiPrefs(){}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("screen_ai_controls",Context.MODE_PRIVATE);}
    static boolean enabled(Context c){return prefs(c).getBoolean(ENABLE,true);}
    static boolean screenshotProtected(Context c){return prefs(c).getBoolean(SCREENSHOT,false);}
    static void screenshotProtected(Context c,boolean on){prefs(c).edit().putBoolean(SCREENSHOT,on).apply();}
    static void applyScreenshotProtection(Context c,android.view.Window w){
        if(w==null)return;
        if(screenshotProtected(c))w.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        else w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
    }
    static boolean captureAllowed(Context c){return Build.VERSION.SDK_INT>=34&&enabled(c)&&prefs(c).getBoolean(CAPTURE,false);}
    static boolean allSupported(Context c){return captureAllowed(c)&&prefs(c).getBoolean(ALL_SUPPORTED,false);}
    static void allSupported(Context c,boolean on){
        prefs(c).edit().putBoolean(ALL_SUPPORTED,on&&captureAllowed(c)).commit();
    }
    static Set<String> allowed(Context c){return new HashSet<>(prefs(c).getStringSet(APPS,java.util.Collections.emptySet()));}
    static void apps(Context c,Set<String> list){
        // Permission choices must survive an abrupt process exit. If storage fails,
        // do not retain an in-memory allowlist that wasn't durably approved.
        if(!prefs(c).edit().putStringSet(APPS,new HashSet<>(list)).commit())
            prefs(c).edit().remove(APPS).commit();
    }
    static void enable(Context c,boolean on){
        boolean persisted=prefs(c).edit().putBoolean(ENABLE,on).commit();
        if(on&&!persisted){on=false;prefs(c).edit().putBoolean(ENABLE,false).commit();}
        set(c,new ComponentName(c.getPackageName(),c.getPackageName()+".ScreenAiShare"),on);
        if(!on){capture(c,false);ScreenAiCloudSheet.clearAuthentication();}
    }
    static void capture(Context c,boolean on){
        boolean granted=on&&enabled(c)&&Build.VERSION.SDK_INT>=34;
        boolean persisted=prefs(c).edit().putBoolean(CAPTURE,granted).commit();
        if(granted&&!persisted){granted=false;prefs(c).edit().putBoolean(CAPTURE,false).commit();}
        if(!granted){prefs(c).edit().remove(ALL_SUPPORTED).commit();ScreenAiController.cancel();ScreenAiAccessService.disableCurrent();}
        // Registration does not authorize or start Accessibility. Leave the component visible
        // on Android 14+ so the system Settings list is ready before the first consent.
        ensureRegistered(c);
    }
    static void ensureRegistered(Context c){
        if(Build.VERSION.SDK_INT<34)return;
        ComponentName service=new ComponentName(c,ScreenAiAccessService.class);
        try{
            PackageManager pm=c.getPackageManager();
            int current=pm.getComponentEnabledSetting(service);
            if(current==PackageManager.COMPONENT_ENABLED_STATE_DISABLED||current==PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER)
                pm.setComponentEnabledSetting(service,PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,PackageManager.DONT_KILL_APP);
        }catch(RuntimeException unavailable){}
    }
    private static void set(Context c,ComponentName component,boolean on){
        try{c.getPackageManager().setComponentEnabledSetting(component,on?
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP);}
        catch(RuntimeException unavailable){}
    }
    static String eligibleLabel(Context c,String pkg){
        if(pkg==null)return null;
        PackageManager pm=c.getPackageManager();
        try{
            String label=pm.getApplicationInfo(pkg,0).loadLabel(pm).toString();
            if(ScreenAiPrivacy.sensitivePackage(pkg,label,c.getPackageName()))return null;
            InputMethodManager ime=c.getSystemService(InputMethodManager.class);
            if(ime==null)return null;
            for(InputMethodInfo item:ime.getInputMethodList())if(pkg.equals(item.getPackageName()))return null;
            return label.length()>100?label.substring(0,100):label;
        }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){return null;}
    }
    static String permittedLabel(Context c,String pkg){
        return captureAllowed(c)&&(allSupported(c)||allowed(c).contains(pkg))?eligibleLabel(c,pkg):null;
    }
}
