package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import java.util.Arrays;

public final class SettingsResolverTest {
    public static void main(String[] ignored) {
        Context context=new Context();
        SystemPages.Page wifi=null,nfc=null;
        for(SystemPages.Page p:SystemPages.ALL){if(p.id.equals("wifi"))wifi=p;if(p.id.equals("nfc"))nfc=p;}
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
        Intent details=SystemPages.appInfo(context,"com.example.notes");
        check(details.getAction().equals("android.settings.APPLICATION_DETAILS_SETTINGS"));
        check(details.getData().toString().equals("package:com.example.notes"));
        context.pm.installed=false;
        check(SystemPages.appInfo(context,"com.example.notes")==null);
        context.pm.feature=false;
        check(SystemPages.resolve(context,nfc)==null);
        context.pm.feature=true;
        context.pm.choices=Arrays.asList(fake,protectedPage,hidden);
        check(SystemPages.resolve(context,wifi)==null);
        System.out.println("Settings resolver: 10 checks passed");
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
