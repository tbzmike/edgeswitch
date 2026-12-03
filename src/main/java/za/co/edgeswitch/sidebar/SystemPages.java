package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.provider.Settings;

final class SystemPages {
    private SystemPages() {}

    static final class Page {
        final String id,title,feature;
        final String[] actions, aliases;
        Page(String id,String title,String feature,String[] actions,String[] aliases) {
            this.id=id;this.title=title;this.feature=feature;this.actions=actions;this.aliases=aliases;
        }
    }

    private static Page page(String id,String name,String feature,String action,String... aliases) {
        return new Page(id,name,feature,new String[]{action},aliases);
    }

    static final Page[] ALL = {
        page("settings","Android Settings",null,Settings.ACTION_SETTINGS,"settings","system settings","device settings"),
        page("wifi","Wi-Fi networks",PackageManager.FEATURE_WIFI,Settings.ACTION_WIFI_SETTINGS,"wifi","wi fi","wifi networks","wireless network","connect to wifi","wireless internet","wlan"),
        page("wifi-ip","Wi-Fi advanced settings",PackageManager.FEATURE_WIFI,Settings.ACTION_WIFI_IP_SETTINGS,"wifi ip","ip address","wifi advanced","wifi proxy"),
        page("bluetooth","Bluetooth",PackageManager.FEATURE_BLUETOOTH,Settings.ACTION_BLUETOOTH_SETTINGS,"bluetooth settings","bt","pair headphones","bluetooth devices","pair bluetooth"),
        page("nfc","NFC",PackageManager.FEATURE_NFC,Settings.ACTION_NFC_SETTINGS,"nfc settings","near field communication","contactless"),
        page("payments","Tap & pay",PackageManager.FEATURE_NFC,Settings.ACTION_NFC_PAYMENT_SETTINGS,"nfc payments","default wallet","tap and pay","contactless payment"),
        page("network","Network & internet",null,Settings.ACTION_WIRELESS_SETTINGS,"network","internet","network settings","connections","wireless settings"),
        page("mobile","Mobile data & SIM",PackageManager.FEATURE_TELEPHONY,Settings.ACTION_DATA_ROAMING_SETTINGS,"mobile data","sim","sim card","roaming","cellular network","mobile network"),
        page("usage","Data usage",null,Settings.ACTION_DATA_USAGE_SETTINGS,"data usage","data consumption","mobile data usage"),
        page("airplane","Airplane mode",null,Settings.ACTION_AIRPLANE_MODE_SETTINGS,"flight mode","aeroplane mode","airplane settings"),
        page("vpn","VPN",null,Settings.ACTION_VPN_SETTINGS,"virtual private network","vpn settings"),
        page("apps","App settings",null,Settings.ACTION_APPLICATION_SETTINGS,"apps","applications","app settings","application settings","app info"),
        page("installed","Installed apps",null,Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS,"manage apps","installed applications","app list","all apps"),
        page("defaults","Default apps",null,Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,"default browser","default launcher","default home","default phone","default sms"),
        page("notifications","Notifications",null,"android.settings.NOTIFICATION_SETTINGS","notification settings","alerts","app notifications"),
        page("dnd","Do not disturb",null,"android.settings.ZEN_MODE_SETTINGS","dnd","do not disturb settings","quiet mode"),
        page("sound","Sound & vibration",null,Settings.ACTION_SOUND_SETTINGS,"sound","volume","vibrate","ringtone","audio"),
        page("display","Display",null,Settings.ACTION_DISPLAY_SETTINGS,"brightness","dark mode","screen timeout","screen settings"),
        page("battery","Battery saver",null,Settings.ACTION_BATTERY_SAVER_SETTINGS,"battery","battery settings","power saver"),
        page("storage","Storage",null,Settings.ACTION_INTERNAL_STORAGE_SETTINGS,"internal storage","space","disk"),
        page("location","Location",null,Settings.ACTION_LOCATION_SOURCE_SETTINGS,"gps","location settings"),
        page("security","Security",null,Settings.ACTION_SECURITY_SETTINGS,"screen lock","fingerprint settings","security settings"),
        page("privacy","Privacy",null,Settings.ACTION_PRIVACY_SETTINGS,"privacy settings"),
        page("accessibility","Accessibility",null,Settings.ACTION_ACCESSIBILITY_SETTINGS,"talkback","accessibility settings","magnification"),
        page("keyboard","Keyboard & input",null,Settings.ACTION_INPUT_METHOD_SETTINGS,"keyboard","input method","ime","typing"),
        page("language","Language & region",null,Settings.ACTION_LOCALE_SETTINGS,"language","languages","locale","region"),
        page("date","Date & time",null,Settings.ACTION_DATE_SETTINGS,"date","time","timezone","clock settings"),
        page("about","About phone",null,Settings.ACTION_DEVICE_INFO_SETTINGS,"about device","android version","build number","phone information")
    };

    static Intent resolve(Context context,Page page) {
        PackageManager pm=context.getPackageManager();
        if(page.feature!=null&&!pm.hasSystemFeature(page.feature)) return null;
        for(String action:page.actions) {
            Intent result=systemActivity(context,new Intent(action));
            if(result!=null) return result;
        }
        return null;
    }

    static Intent appInfo(Context context,String application) {
        try { context.getPackageManager().getApplicationInfo(application,AppLaunch.MATCH_INACTIVE); }
        catch (PackageManager.NameNotFoundException | SecurityException unavailable) { return null; }
        return systemActivity(context,new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.fromParts("package",application,null)));
    }

    private static Intent systemActivity(Context context,Intent original) {
        PackageManager pm=context.getPackageManager();
        int flags=PackageManager.MATCH_DEFAULT_ONLY|PackageManager.MATCH_SYSTEM_ONLY;
        ResolveInfo resolved=pm.resolveActivity(original,flags);
        if (canOpen(context,resolved)) return explicit(original,resolved.activityInfo);
        for(ResolveInfo candidate:pm.queryIntentActivities(original,flags))
            if(canOpen(context,candidate)) return explicit(original,candidate.activityInfo);
        return null;
    }

    private static boolean canOpen(Context context,ResolveInfo target) {
        if(target==null||target.activityInfo==null) return false;
        ActivityInfo a=target.activityInfo;
        if(a.applicationInfo==null||a.packageName==null||a.name==null||!a.exported||!a.enabled
                ||!a.applicationInfo.enabled||"android".equals(a.packageName)) return false;
        if((a.applicationInfo.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))==0)
            return false;
        return a.permission==null||context.checkSelfPermission(a.permission)==PackageManager.PERMISSION_GRANTED;
    }

    private static Intent explicit(Intent original,ActivityInfo activity) {
        return new Intent(original).setComponent(new ComponentName(activity.packageName,activity.name))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
}
