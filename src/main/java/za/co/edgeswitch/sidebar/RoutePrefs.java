package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;

final class RoutePrefs {
    static final String WEB="WebLinkReceiver",MAIL="MailLinkReceiver";
    static final String FALLBACK="browser-fallback",COMPOSE="mail-compose";
    private static final String DIRECT="incoming_route_open_remembered_directly";
    static final String AUTO_SITE="incoming_route_open_supported_sites";
    private RoutePrefs() {}
    static boolean autoSite(Context c){return Ui.prefs(c).getBoolean(AUTO_SITE,false);}
    static void autoSite(Context c,boolean enabled){
        Ui.prefs(c).edit().putBoolean(AUTO_SITE,enabled).apply();
    }
    static boolean direct(Context c){return Ui.prefs(c).getBoolean(DIRECT,false);}
    static void direct(Context c,boolean direct){Ui.prefs(c).edit().putBoolean(DIRECT,direct).apply();}
    static WebLinkRouting.Choice match(ComponentName saved,java.util.List<WebLinkRouting.Choice> compatible){
        if(saved==null)return null;
        WebLinkRouting.Choice samePackage=null;
        for(WebLinkRouting.Choice choice:compatible){
            if(choice.component.equals(saved))return choice;
            if(samePackage==null&&choice.component.getPackageName().equals(saved.getPackageName()))
                samePackage=choice;
        }
        return samePackage;
    }
    static ComponentName component(Context c,String entry){
        return new ComponentName(c.getPackageName(),c.getPackageName()+"."+entry);
    }
    static boolean enabled(Context c,String entry){
        return c.getPackageManager().getComponentEnabledSetting(component(c,entry))
                ==PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
    }
    static void set(Context c,String entry,boolean enabled){
        c.getPackageManager().setComponentEnabledSetting(component(c,entry),enabled?
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED:
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,PackageManager.DONT_KILL_APP);
    }
    private static SharedPreferences store(Context c){return c.getSharedPreferences("incoming_route_choices",0);}
    static ComponentName get(Context c,String key){
        String item=store(c).getString(key,null);
        return item==null?null:ComponentName.unflattenFromString(item);
    }
    static void save(Context c,String key,ComponentName item){
        if(key==null||item==null||c.getPackageName().equals(item.getPackageName()))return;
        SharedPreferences db=store(c);
        SharedPreferences.Editor edit=db.edit();
        if(db.getAll().size()>=100&&!db.contains(key))return;
        edit.putString(key,item.flattenToString()).apply();
    }
    static void clear(Context c,String key){store(c).edit().remove(key).apply();}
    static void clear(Context c){store(c).edit().clear().apply();}
}
