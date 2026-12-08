package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

/** Explicit one-way dependencies. No recursive rules, package changes, or background monitoring here. */
final class EnableRules {
    static final int MAX_HELPERS=8,MAX_RULES=64;
    private static final String PREFS="launch_enable_rules";
    private EnableRules(){}

    static boolean valid(Context c,String pkg){
        if(pkg==null||pkg.length()>255||c.getPackageName().equals(pkg))return false;
        try{EnableCommand.forShell(pkg,android.os.Process.myUid());return true;}
        catch(IllegalArgumentException invalid){return false;}
    }
    static List<String> targets(Context c){
        List<String> keys=new ArrayList<>();
        for(String p:prefs(c).getAll().keySet())if(valid(c,p))keys.add(p);
        Collections.sort(keys);
        return keys;
    }
    static List<String> helpers(Context c,String owner){
        ArrayList<String> list=new ArrayList<>();
        if(!valid(c,owner))return list;
        String raw=prefs(c).getString(owner,"");
        if(raw.length()>MAX_HELPERS*256)return list;
        for(String p:raw.split("\n")){
            if(list.size()==MAX_HELPERS)break;
            if(valid(c,p)&&!owner.equals(p)&&!list.contains(p))list.add(p);
        }
        return list;
    }
    static boolean save(Context c,String owner,List<String> selected){
        if(!valid(c,owner))return false;
        LinkedHashSet<String> packages=new LinkedHashSet<>();
        for(String p:selected)if(valid(c,p)&&!owner.equals(p))packages.add(p);
        if(packages.size()>MAX_HELPERS)return false;
        SharedPreferences prefs=prefs(c);
        if(packages.isEmpty()){prefs.edit().remove(owner).apply();return true;}
        if(!prefs.contains(owner)&&prefs.getAll().size()>=MAX_RULES)return false;
        prefs.edit().putString(owner,String.join("\n",packages)).apply();
        return true;
    }
    static boolean enabled(Context c,String pkg){
        try {
            PackageManager pm=c.getPackageManager();
            ApplicationInfo info=pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
            return !AppLaunch.isDisabled(pm,info);
        } catch(PackageManager.NameNotFoundException|RuntimeException unavailable){return false;}
    }
    static boolean installed(Context c,String pkg){
        try { c.getPackageManager().getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);return true; }
        catch(PackageManager.NameNotFoundException|RuntimeException unavailable){return false;}
    }
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
}
