package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import java.util.Arrays;

public final class SettingsResolverTest {
    public static void main(String[] ignored) {
        Context context=new Context();
        SystemPages.Page wifi=null,nfc=null,dev=null,timeout=null;
        for(SystemPages.Page p:SystemPages.ALL){if(p.id.equals("wifi"))wifi=p;if(p.id.equals("nfc"))nfc=p;if(p.id.equals("usb-debug"))dev=p;if(p.id.equals("screen-timeout"))timeout=p;}
        ResolveInfo fake=handler("com.fake",0,null);
        ResolveInfo protectedPage=handler("com.android.settings",1,"android.permission.FAKE_TEST");
        ResolveInfo hidden=handler("com.android.settings",1,null);
        hidden.activityInfo.exported=false;
        ResolveInfo valid=handler("com.android.settings",1,null);
        context.pm.preferred=fake;
        context.pm.choices=Arrays.asList(fake,protectedPage,hidden,valid);
        Intent wifiRoute=SystemPages.resolve(context,wifi);
        check(wifiRoute!=null);
        check(wifiRoute.getAction().equals("android.settings.WIFI_SETTINGS"));
        check(wifiRoute.getComponent().getPackageName().equals("com.android.settings"));
        check((wifiRoute.getFlags()&0x10000000)!=0);
        check((context.pm.lastFlags&0x00100000)!=0);
        SystemPages.Page admin=Arrays.stream(SystemPages.ALL).filter(p->"device-admin".equals(p.id)).findFirst().get();
        check(SystemPages.resolve(context,admin).getAction().equals("android.settings.SECURITY_SETTINGS"));
        check(Arrays.asList(admin.aliases).contains("device admin"));
        SystemPages.Page history=Arrays.stream(SystemPages.ALL)
                .filter(p -> "notification-history".equals(p.id)).findFirst().get();
        check(history.parent.equals("Notifications"));
        check(history.actions.length==2);
        check(SystemPages.resolve(context,history).getAction().equals("android.settings.NOTIFICATION_HISTORY"));
        context.pm.rejectedAction="android.settings.NOTIFICATION_HISTORY";
        check(SystemPages.resolve(context,history).getAction().equals("android.settings.NOTIFICATION_SETTINGS"));
        context.pm.rejectedAction=null;
        Intent details=SystemPages.appInfo(context,"com.example.notes");
        check(details.getAction().equals("android.settings.APPLICATION_DETAILS_SETTINGS"));
        check(details.getData().toString().equals("package:com.example.notes"));
        check(SystemPages.resolve(context,dev)==null);
        DeveloperState.on=true;
        check(SystemPages.resolve(context,dev).getAction().equals("android.settings.APPLICATION_DEVELOPMENT_SETTINGS"));
        check(dev.parent.equals("Developer options"));
        check(SystemPages.resolve(context,timeout).getAction().equals("android.settings.DISPLAY_SETTINGS"));
        check(timeout.parent.equals("Display"));
        Intent notifications=SystemPages.appSettings(context,"com.example.notes",SettingsSearch.AppPage.NOTIFICATIONS);
        check(notifications.getAction().equals("android.settings.APP_NOTIFICATION_SETTINGS"));
        check(notifications.getStringExtra(android.provider.Settings.EXTRA_APP_PACKAGE).equals("com.example.notes"));
        Intent language=SystemPages.appSettings(context,"com.example.notes",SettingsSearch.AppPage.LANGUAGE);
        check(language.getAction().equals("android.settings.APP_LOCALE_SETTINGS"));
        check(language.getData().toString().equals("package:com.example.notes"));
        Intent defaults=SystemPages.appSettings(context,"com.example.notes",SettingsSearch.AppPage.DEFAULTS);
        check(defaults.getAction().equals("android.settings.APP_OPEN_BY_DEFAULT_SETTINGS"));
        Intent bubbles=SystemPages.appSettings(context,"com.example.notes",SettingsSearch.AppPage.BUBBLES);
        check(bubbles.getAction().equals("android.settings.APP_NOTIFICATION_BUBBLE_SETTINGS"));
        check(bubbles.getStringExtra(android.provider.Settings.EXTRA_APP_PACKAGE).equals("com.example.notes"));
        Intent usage=SystemPages.appSettings(context,"com.example.notes",SettingsSearch.AppPage.USAGE);
        check(usage.getAction().equals("android.settings.action.APP_USAGE_SETTINGS"));
        check(usage.getStringExtra(Intent.EXTRA_PACKAGE_NAME).equals("com.example.notes"));
        context.pm.rejectedAction="android.settings.action.APP_USAGE_SETTINGS";
        check(SystemPages.appSettings(context,"com.example.notes",SettingsSearch.AppPage.USAGE)==null);
        context.pm.rejectedAction=null;
        context.pm.installed=false;
        check(SystemPages.appInfo(context,"com.example.notes")==null);
        context.pm.feature=false;
        check(SystemPages.resolve(context,nfc)==null);
        context.pm.feature=true;
        context.pm.choices=Arrays.asList(fake,protectedPage,hidden);
        check(SystemPages.resolve(context,wifi)==null);
        System.out.println("Settings resolver: 26 checks passed");
    }
    private static ResolveInfo handler(String name,int flags,String permission){
        ResolveInfo result=new ResolveInfo();
        result.activityInfo.packageName=name;
        result.activityInfo.name=name+".Target";
        result.activityInfo.applicationInfo.flags=flags;
        result.activityInfo.permission=permission;
        return result;
    }
    private static void check(boolean value){
        if(!value) throw new AssertionError();
    }
}
