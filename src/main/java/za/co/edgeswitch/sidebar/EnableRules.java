package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Explicit one-way dependencies. No recursive rules, package changes, or background monitoring here. */
final class EnableRules {
    static final int MAX_HELPERS=8,MAX_RULES=64,MAX_ACCESS_ACTIONS=8;
    private static final String PREFS="launch_enable_rules", GAMES="@games";
    private EnableRules(){}

    static boolean valid(Context c,String pkg){
        if(pkg==null||pkg.length()>255||c.getPackageName().equals(pkg))return false;
        try{EnableCommand.forShell(pkg,android.os.Process.myUid());return true;}
        catch(IllegalArgumentException invalid){return false;}
    }
    // While a security-critical commit is pending, readers continue to see
    // the previous confirmed rule. No launch may use an uncommitted edit.
    private static final java.util.concurrent.ConcurrentHashMap<String,String> committing=new java.util.concurrent.ConcurrentHashMap<>();
    static String rawRule(Context c,String owner){
        if(owner==null)return "";
        String prior=committing.get(owner);
        return prior!=null?prior:prefs(c).getString(owner,"");
    }
    static boolean requiresDurable(String old,List<AccessibilityDemand.Rule> actions){
        if(!actions.isEmpty())return true;
        for(String line:old.split("\n"))if(line.startsWith("@access "))return true;
        return false;
    }
    static boolean configured(Context c,String pkg){
        return valid(c,pkg)&&(!helpers(c,pkg).isEmpty()||allGames(c,pkg)||!accessibility(c,pkg).isEmpty());
    }
    static List<String> targets(Context c){
        List<String> keys=new ArrayList<>();
        Set<String> owners=new LinkedHashSet<>(prefs(c).getAll().keySet());owners.addAll(committing.keySet());
        for(String p:owners)if(valid(c,p)&&!rawRule(c,p).isEmpty())keys.add(p);
        Collections.sort(keys);
        return keys;
    }
    static List<String> helpers(Context c,String owner){return helpers(c,owner,rawRule(c,owner));}
    static List<String> helpers(Context c,String owner,String raw){
        ArrayList<String> list=new ArrayList<>();
        if(!valid(c,owner))return list;
        if(raw.length()>MAX_HELPERS*256+GAMES.length()+1+MAX_ACCESS_ACTIONS*7600)return list;
        for(String p:raw.split("\n")){
            if(list.size()==MAX_HELPERS)break;
            if(valid(c,p)&&!owner.equals(p)&&!list.contains(p))list.add(p);
        }
        return list;
    }
    static List<AccessibilityDemand.Rule> accessibility(Context c,String owner){return accessibility(c,owner,rawRule(c,owner));}
    static List<AccessibilityDemand.Rule> accessibility(Context c,String owner,String raw){
        List<AccessibilityDemand.Rule> out=new ArrayList<>();
        if(!valid(c,owner))return out;
        if(raw.length()>MAX_HELPERS*256+GAMES.length()+1+MAX_ACCESS_ACTIONS*7600)return out;
        Set<String> seen=new LinkedHashSet<>();
        for(String line:raw.split("\n")){
            AccessibilityDemand.Rule action=AccessibilityDemand.Rule.parse(line);
            if(action!=null&&seen.add(action.id)&&out.size()<MAX_ACCESS_ACTIONS)out.add(action);
        }
        return out;
    }
    static boolean allGames(Context c,String owner){return allGames(c,owner,rawRule(c,owner));}
    static boolean allGames(Context c,String owner,String raw){
        return valid(c,owner)&&(GAMES.equals(raw)||raw.startsWith(GAMES+"\n"));
    }
    static boolean isGame(int category,int flags){
        return category==ApplicationInfo.CATEGORY_GAME||(flags&ApplicationInfo.FLAG_IS_GAME)!=0;
    }
    static List<String> disabledGames(Context c,String owner){
        ArrayList<String> out=new ArrayList<>();
        if(!valid(c,owner))return out;
        PackageManager pm=c.getPackageManager();
        for(ApplicationInfo info:pm.getInstalledApplications(AppLaunch.MATCH_INACTIVE)){
            if(Thread.currentThread().isInterrupted())break;
            String pkg=info.packageName;
            if(!valid(c,pkg)||owner.equals(pkg)||!isGame(info.category,info.flags)
                    ||(info.flags&ApplicationInfo.FLAG_INSTALLED)==0)continue;
            try {if(AppLaunch.isDisabled(pm,info))out.add(pkg);}
            catch(IllegalArgumentException removed) { /* App changed during lookup. */ }
        }
        Collections.sort(out);
        return out;
    }
    static synchronized boolean saveSuggested(Context c,String owner,String helper){
        if(!valid(c,owner)||!valid(c,helper)||owner.equals(helper)||prefs(c).contains(owner)
                ||!installed(c,owner)||!installed(c,helper))return false;
        return save(c,owner,Collections.singletonList(helper),false);
    }
    static synchronized boolean save(Context c,String owner,List<String> selected,boolean includeGames){
        return save(c,owner,selected,includeGames,accessibility(c,owner));
    }
    static synchronized boolean save(Context c,String owner,List<String> selected,boolean includeGames,List<AccessibilityDemand.Rule> actions){
        return saveIfUnchanged(c,owner,rawRule(c,owner),selected,includeGames,actions);
    }
    static synchronized boolean saveIfUnchanged(Context c,String owner,String expected,List<String> selected,boolean includeGames,List<AccessibilityDemand.Rule> actions){
        if(!valid(c,owner)||actions.size()>MAX_ACCESS_ACTIONS)return false;
        SharedPreferences prefs=prefs(c);String old=prefs.getString(owner,"");
        if(!old.equals(expected))return false;
        boolean durable=requiresDurable(old,actions);
        if(durable&&android.os.Looper.myLooper()==android.os.Looper.getMainLooper())return false;
        Set<String> exact=new LinkedHashSet<>();List<String> actionLines=new ArrayList<>();
        for(AccessibilityDemand.Rule action:actions){
            if(action==null||!exact.add(action.id)||!AccessibilityDemand.managed(c,action.id,action.signer)
                    ||action.enable&&AccessibilityDemand.scopeOnly(c,action.id)&&action.scope==null
                    ||action.scope!=null&&(AccessibilityRuleScope.checked(action.scope)==null||action.scopeSigner==null||!action.scopeSigner.equals(AccessibilityKeepAlive.signer(c,owner))))return false;
            actionLines.add(action.token());
        }
        LinkedHashSet<String> packages=new LinkedHashSet<>();
        for(String p:selected)if(valid(c,p)&&!owner.equals(p))packages.add(p);
        if(packages.size()>MAX_HELPERS)return false;
        boolean remove=packages.isEmpty()&&!includeGames&&actions.isEmpty();
        if(!remove&&!prefs.contains(owner)&&prefs.getAll().size()>=MAX_RULES)return false;
        String joined=String.join("\n",packages);
        if(includeGames)joined=joined.isEmpty()?GAMES:GAMES+"\n"+joined;
        if(!actionLines.isEmpty())joined+=(joined.isEmpty()?"":"\n")+String.join("\n",actionLines);
        if(joined.equals(old))return true;
        SharedPreferences.Editor writer=prefs.edit();if(remove)writer.remove(owner);else writer.putString(owner,joined);
        if(durable){
            boolean existed=prefs.contains(owner);committing.put(owner,old);
            try{
                if(!writer.commit()){
                    // A failed commit can have updated the in-memory store.
                    // Restore the previous choice before readers are released.
                    SharedPreferences.Editor rollback=prefs.edit();if(existed)rollback.putString(owner,old);else rollback.remove(owner);
                    rollback.commit();return false;
                }
            }catch(RuntimeException failed){
                SharedPreferences.Editor rollback=prefs.edit();if(existed)rollback.putString(owner,old);else rollback.remove(owner);
                try{rollback.commit();}catch(RuntimeException ignored){}
                return false;
            }finally{committing.remove(owner);ForegroundEnableService.confirmedRulesChanged();}
        }else writer.apply(); // retain ordinary helper rule's existing asynchronous save
        EnableRuleReport.clear(c,owner);return true;
    }
    enum HelperState { ENABLED, DISABLED, ABSENT, UNKNOWN }
    static HelperState state(Context c,String pkg){
        if(DhizukuFreezer.owns(c,pkg))return HelperState.DISABLED;
        try {
            PackageManager pm=c.getPackageManager();
            ApplicationInfo info=pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
            if((info.flags&ApplicationInfo.FLAG_INSTALLED)==0)return HelperState.ABSENT;
            return AppLaunch.isDisabled(pm,info)?HelperState.DISABLED:HelperState.ENABLED;
        } catch(PackageManager.NameNotFoundException missing){return HelperState.ABSENT;}
        catch(RuntimeException unavailable){return HelperState.UNKNOWN;}
    }
    static boolean enabled(Context c,String pkg){return state(c,pkg)==HelperState.ENABLED;}
    static boolean installed(Context c,String pkg){
        if(DhizukuFreezer.owns(c,pkg))return true;
        try {
            return (c.getPackageManager().getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE).flags
                    &ApplicationInfo.FLAG_INSTALLED)!=0;
        }
        catch(PackageManager.NameNotFoundException|RuntimeException unavailable){return false;}
    }
    static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
}
