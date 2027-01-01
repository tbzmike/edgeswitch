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
        final String id,title,feature,parent;
        final boolean developer;
        final String indexRoute, preferenceKey, routeDetail;
        final String[] actions, aliases;
        final String iconPackage;
        final int iconResource;
        Page(String id,String title,String feature,String parent,boolean developer,String[] actions,String[] aliases) {
            this(id,title,feature,parent,developer,actions,aliases,null,null,null);
        }
        Page(String id,String title,String feature,String parent,boolean developer,String[] actions,
             String[] aliases,String route,String key,String detail) {
            this(id,title,feature,parent,developer,actions,aliases,route,key,detail,null,0);
        }
        Page(String id,String title,String feature,String parent,boolean developer,String[] actions,
             String[] aliases,String route,String key,String detail,String iconPackage,int iconResource) {
            this.id=id;this.title=title;this.feature=feature;this.parent=parent;this.developer=developer;
            this.actions=actions;this.aliases=aliases;this.indexRoute=route;this.preferenceKey=key;
            this.routeDetail=detail;this.iconPackage=iconPackage;this.iconResource=iconResource;
        }
        Page withIcon(String pkg,int resource){
            return new Page(id,title,feature,parent,developer,actions,aliases,indexRoute,preferenceKey,
                    routeDetail,pkg,resource);
        }
        Page withAliases(String[] aliases){
            return new Page(id,title,feature,parent,developer,actions,aliases,indexRoute,preferenceKey,
                    routeDetail,iconPackage,iconResource);
        }
    }

    private static Page page(String id,String name,String feature,String action,String... aliases) {
        return new Page(id,name,feature,null,false,new String[]{action},aliases);
    }

    private static Page feature(String id,String name,String parent,String action,String... aliases) {
        return deviceFeature(id,name,null,parent,action,aliases);
    }
    private static Page deviceFeature(String id,String name,String hardware,String parent,String action,String... aliases) {
        return new Page(id,name,hardware,parent,false,new String[]{action},aliases);
    }
    private static Page dev(String id,String name,String... aliases) {
        return new Page(id,name,null,id.equals("developer")?null:"Developer options",true,
                new String[]{Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS},aliases);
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
        page("sound","Sound & vibration",null,Settings.ACTION_SOUND_SETTINGS,"sound","vibrate","audio"),
        page("display","Display",null,Settings.ACTION_DISPLAY_SETTINGS,"screen settings"),
        page("battery","Battery saver",null,Settings.ACTION_BATTERY_SAVER_SETTINGS,"battery","power saver"),
        page("storage","Storage",null,Settings.ACTION_INTERNAL_STORAGE_SETTINGS,"internal storage","space","disk"),
        page("location","Location",null,Settings.ACTION_LOCATION_SOURCE_SETTINGS,"gps","location settings"),
        page("security","Security",null,Settings.ACTION_SECURITY_SETTINGS,"security settings"),
        page("device-admin","Device admin apps",null,Settings.ACTION_SECURITY_SETTINGS,"device admin","device administrator","device administration","admin apps"),
        page("emergency","Safety and emergency",null,"android.settings.EMERGENCY_SETTINGS","emergency settings","sos","safety settings"),
        page("privacy","Privacy",null,Settings.ACTION_PRIVACY_SETTINGS,"privacy settings"),
        page("accessibility","Accessibility",null,Settings.ACTION_ACCESSIBILITY_SETTINGS,"accessibility settings"),
        page("keyboard","Keyboard & input",null,Settings.ACTION_INPUT_METHOD_SETTINGS,"keyboard","input method","ime","typing"),
        page("language","Language & region",null,Settings.ACTION_LOCALE_SETTINGS,"language","languages","locale","region"),
        page("date","Date & time",null,Settings.ACTION_DATE_SETTINGS,"date","time","timezone","clock settings"),
        page("about","About phone",null,Settings.ACTION_DEVICE_INFO_SETTINGS,"about device","android version","phone information"),
        page("apn","Access point names",PackageManager.FEATURE_TELEPHONY,Settings.ACTION_APN_SETTINGS,"apn","cellular access point"),
        page("carrier","Network operators",PackageManager.FEATURE_TELEPHONY,Settings.ACTION_NETWORK_OPERATOR_SETTINGS,"carrier","network selection"),
        page("cast","Cast screen",PackageManager.FEATURE_WIFI,Settings.ACTION_CAST_SETTINGS,"cast","screen mirroring","wireless display"),
        page("night","Night Light",null,Settings.ACTION_NIGHT_DISPLAY_SETTINGS,"night display","blue light filter","eye comfort"),
        page("rotate","Auto-rotate",null,Settings.ACTION_AUTO_ROTATE_SETTINGS,"rotation","portrait lock","rotate screen"),
        page("screensaver","Screen saver",null,Settings.ACTION_DREAM_SETTINGS,"screensaver","dock display"),
        page("captions","Caption preferences",null,Settings.ACTION_CAPTIONING_SETTINGS,"captions","subtitle size","subtitle style"),
        page("print","Printing",null,Settings.ACTION_PRINT_SETTINGS,"print service","printer"),
        page("dictionary","Personal dictionary",null,Settings.ACTION_USER_DICTIONARY_SETTINGS,"user dictionary","custom words"),
        page("physical-keyboard","Physical keyboard",null,Settings.ACTION_HARD_KEYBOARD_SETTINGS,"hardware keyboard","keyboard layout"),
        page("accounts","Accounts & sync",null,Settings.ACTION_SYNC_SETTINGS,"accounts","sync","account sync"),
        page("notification-listener","Notification access",null,Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,"notification listeners","read notifications"),
        page("dnd-access","Do Not Disturb access",null,Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS,"notification policy access"),
        page("usage-access","Usage access",null,Settings.ACTION_USAGE_ACCESS_SETTINGS,"usage stats permission","app usage access"),
        page("battery-optimization","Battery optimization",null,Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,"battery optimisation","unrestricted battery","ignore battery optimizations"),
        page("overlay","Display over other apps",null,Settings.ACTION_MANAGE_OVERLAY_PERMISSION,"overlay permission","draw over other apps","appear on top"),
        page("all-files","All files access",null,Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION,"manage all files","storage permission"),
        page("install-unknown","Install unknown apps",null,Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,"unknown sources","sideloading"),
        page("modify-settings","Modify system settings",null,Settings.ACTION_MANAGE_WRITE_SETTINGS,"write settings permission"),
        page("home","Default launcher",null,Settings.ACTION_HOME_SETTINGS,"home app","choose launcher"),
        page("system-search","Search Android Settings",null,Settings.ACTION_APP_SEARCH_SETTINGS,"settings search","search system settings","find settings"),
        page("webview","WebView implementation",null,Settings.ACTION_WEBVIEW_SETTINGS,"android system webview","webview provider"),
        page("voice-input","Voice input settings",null,Settings.ACTION_VOICE_INPUT_SETTINGS,"voice input","voice typing","speech input"),
        page("region","Region settings",null,Settings.ACTION_REGION_SETTINGS,"device region","country region"),
        page("regional","Regional preferences",null,Settings.ACTION_REGIONAL_PREFERENCES_SETTINGS,"temperature unit","measurement system","first day of week"),
        page("advanced-protection","Advanced memory protection",null,Settings.ACTION_ADVANCED_MEMORY_PROTECTION_SETTINGS,"memory tagging","mte"),
        feature("screen-timeout","Screen timeout","Display",Settings.ACTION_DISPLAY_SETTINGS,"screen sleep","screen turns off"),
        feature("brightness","Adaptive brightness","Display",Settings.ACTION_DISPLAY_SETTINGS,"auto brightness","screen brightness"),
        feature("dark-mode","Dark theme","Display",Settings.ACTION_DISPLAY_SETTINGS,"dark mode","dark theme settings"),
        feature("refresh-rate","Refresh rate","Display",Settings.ACTION_DISPLAY_SETTINGS,"smooth display","120hz","60hz","high refresh rate"),
        feature("display-size","Display size and text","Display",Settings.ACTION_DISPLAY_SETTINGS,"text size","font size","screen zoom"),
        feature("ringtone","Phone ringtone","Sound & vibration",Settings.ACTION_SOUND_SETTINGS,"ringtone","call tone"),
        feature("media-volume","Media volume","Sound & vibration",Settings.ACTION_SOUND_SETTINGS,"volume","alarm volume","ring volume"),
        feature("vibration","Vibration & haptics","Sound & vibration",Settings.ACTION_SOUND_SETTINGS,"touch feedback","vibration intensity"),
        new Page("notification-history","Notification history",null,"Notifications",false,
                new String[]{"android.settings.NOTIFICATION_HISTORY","android.settings.NOTIFICATION_SETTINGS"},
                new String[]{"past notifications","notification log"}),
        feature("notification-bubbles","Notification bubbles","Notifications","android.settings.NOTIFICATION_SETTINGS","chat bubbles","bubbles"),
        feature("lockscreen-notifications","Lock screen notifications","Notifications","android.settings.NOTIFICATION_SETTINGS","hide sensitive notifications"),
        feature("private-dns","Private DNS","Network & internet",Settings.ACTION_WIRELESS_SETTINGS,"dns","dns over tls"),
        feature("hotspot","Hotspot and tethering","Network & internet",Settings.ACTION_WIRELESS_SETTINGS,"mobile hotspot","usb tethering","wifi hotspot"),
        feature("data-saver","Data Saver","Network & internet",Settings.ACTION_WIRELESS_SETTINGS,"restrict background data"),
        feature("lock","Screen lock","Security",Settings.ACTION_SECURITY_SETTINGS,"lock screen password","screen lock pin"),
        deviceFeature("fingerprints","Fingerprint unlock",PackageManager.FEATURE_FINGERPRINT,"Security",Settings.ACTION_SECURITY_SETTINGS,"fingerprint settings","fingerprint scanner"),
        deviceFeature("face","Face unlock",PackageManager.FEATURE_FACE,"Security",Settings.ACTION_SECURITY_SETTINGS,"face recognition"),
        feature("permission-manager","Permission manager","Privacy",Settings.ACTION_PRIVACY_SETTINGS,"app permissions","permissions manager"),
        feature("privacy-dashboard","Privacy dashboard","Privacy",Settings.ACTION_PRIVACY_SETTINGS,"permission history"),
        feature("mic-camera","Camera and microphone access","Privacy",Settings.ACTION_PRIVACY_SETTINGS,"camera access","mic access","microphone access"),
        feature("talkback","TalkBack","Accessibility",Settings.ACTION_ACCESSIBILITY_SETTINGS,"screen reader","spoken feedback"),
        feature("magnification","Magnification","Accessibility",Settings.ACTION_ACCESSIBILITY_SETTINGS,"magnifier","screen magnifier"),
        feature("color-correction","Color correction","Accessibility",Settings.ACTION_ACCESSIBILITY_SETTINGS,"colour correction","color blindness","color inversion"),
        feature("build-number","Build number","About phone",Settings.ACTION_DEVICE_INFO_SETTINGS,"software build"),
        dev("developer","Developer options","developer settings","developers options","dev options"),
        dev("usb-debug","USB debugging","adb","android debug bridge"),
        dev("wireless-debug","Wireless debugging","wireless adb","wifi debugging","wireless pairing code"),
        dev("usb-config","Default USB configuration","usb mode","usb file transfer","mtp"),
        dev("window-animation","Window animation scale","window animation speed"),
        dev("transition-animation","Transition animation scale","transition animation speed"),
        dev("animator-duration","Animator duration scale","animation speed","disable animations"),
        dev("running-services","Running services","running apps","process memory"),
        dev("background-limit","Background process limit","background processes"),
        dev("dont-keep","Don’t keep activities","destroy activities"),
        dev("smallest-width","Smallest width","minimum width","dpi"),
        dev("show-taps","Show taps","touch dots"),
        dev("pointer-location","Pointer location","touch coordinates"),
        dev("bluetooth-codec","Bluetooth audio codec","ldac","aptx","bluetooth codec","sbc","aac audio codec"),
        dev("bluetooth-sample-rate","Bluetooth audio sample rate","bluetooth sampling rate"),
        dev("mock-location","Select mock location app","mock location","fake gps"),
        dev("freeform","Freeform windows","enable freeform windows","freeform window support"),
        dev("force-resize","Force activities to be resizable","force resize apps","resizable activities"),
        dev("stay-awake","Stay awake","keep screen on while charging")
    };

    static java.util.List<Page> discover(Context context,android.os.CancellationSignal cancel) {
        return SystemSettingsIndex.discover(context,cancel);
    }

    static java.util.List<Page> cached(Context context) {return SystemSettingsIndex.cached(context);}

    static void commit(Context context,java.util.List<Page> pages) {SystemSettingsIndex.commit(context,pages);}

    static String detail(Page page) {
        return page.routeDetail!=null?page.routeDetail:page.parent==null?null:"Opens "+page.parent;
    }

    static boolean available(Context context,Page page) {
        return (!page.developer || DeveloperState.enabled(context))
                && (page.feature==null || context.getPackageManager().hasSystemFeature(page.feature));
    }

    static Intent resolve(Context context,Page page) {
        if(!available(context,page)) return null;
        if(page.indexRoute!=null) return SystemSettingsIndex.resolve(context,page);
        if("device-admin".equals(page.id))return deviceAdmin(context);
        for(String action:page.actions) {
            Intent result=systemActivity(context,new Intent(action));
            if(result!=null) return result;
        }
        return null;
    }

    /** Open Android's genuine exported device-admin UI; no permission or policy changes. */
    static Intent deviceAdmin(Context context){
        for(String klass:new String[]{"com.android.settings.Settings$DeviceAdminSettingsActivity","com.android.settings.DeviceAdminSettings"}){
            try{
                ComponentName component=new ComponentName("com.android.settings",klass);
                ResolveInfo target=new ResolveInfo();
                target.activityInfo=context.getPackageManager().getActivityInfo(component,0);
                if(canOpen(context,target)&&"com.android.settings".equals(target.activityInfo.packageName)
                    &&klass.equals(target.activityInfo.name))
                    return explicit(new Intent("android.intent.action.MAIN"),target.activityInfo);
            }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){}
        }
        return systemActivity(context,new Intent(Settings.ACTION_SECURITY_SETTINGS));
    }

    static Intent appInfo(Context context,String application) {
        return appSettings(context,application,SettingsSearch.AppPage.INFO);
    }

    static Intent appSettings(Context context,String application,SettingsSearch.AppPage page) {
        try { context.getPackageManager().getApplicationInfo(application,AppLaunch.MATCH_INACTIVE); }
        catch (PackageManager.NameNotFoundException | SecurityException unavailable) { return null; }
        Intent request;
        switch(page) {
            case NOTIFICATIONS:
                request=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,application);
                break;
            case BUBBLES:
                request=new Intent(Settings.ACTION_APP_NOTIFICATION_BUBBLE_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,application);
                break;
            case USAGE:
                request=new Intent(Settings.ACTION_APP_USAGE_SETTINGS).putExtra(Intent.EXTRA_PACKAGE_NAME,application);
                break;
            case LANGUAGE:
                request=new Intent(Settings.ACTION_APP_LOCALE_SETTINGS).setData(Uri.fromParts("package",application,null));
                break;
            case DEFAULTS:
                request=new Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS).setData(Uri.fromParts("package",application,null));
                break;
            default:
                request=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(Uri.fromParts("package",application,null));
        }
        return systemActivity(context,request);
    }

    static Intent systemActivity(Context context,Intent original) {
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
