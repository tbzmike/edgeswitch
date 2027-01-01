package za.co.edgeswitch.sidebar;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.provider.Settings;
import android.view.accessibility.AccessibilityManager;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONObject;

/** System-owned public entry points and installed accessibility service metadata. */
final class PublishedSystemSettings {
    private static final String PUBLIC="published/",ACCESS="accessibility/";
    private static final String SHORTCUT="com.android.settings.SHORTCUT";
    private static final String TILE="com.android.settings.action.IA_SETTINGS";
    private static final String EXTRA_TILE="com.android.settings.action.EXTRA_SETTINGS";
    private static final int LIMIT=450;
    private PublishedSystemSettings(){}
    static boolean owns(String route){return route!=null&&(route.startsWith(PUBLIC)||route.startsWith(ACCESS));}
    static boolean accessibilityRoute(String route){return route!=null&&route.startsWith(ACCESS);}

    static List<SystemPages.Page> discover(Context c,CancellationSignal cancel){
        List<SystemPages.Page> result=new ArrayList<>(accessibility(c));
        Set<String> seen=new HashSet<>();
        List<String> actions=new ArrayList<>();
        actions.add("android.settings.EMERGENCY_SETTINGS");
        // The SDK's advertised settings intents evolve by OS. No hidden or privileged
        // APIs invoked, no fabricated vendor action string for a guessed destination.
        for(Field field:Settings.class.getFields()){
            check(cancel);
            if(!Modifier.isStatic(field.getModifiers())||field.getType()!=String.class
                    ||!field.getName().matches("ACTION_[A-Z0-9_]*SETTINGS")
                    ||field.getName().contains("REQUEST")||field.getName().contains("DEVELOPMENT"))continue;
            try{
                String action=(String)field.get(null);
                if(action!=null&&action.startsWith("android.settings.")&&!actions.contains(action))actions.add(action);
            }catch(IllegalAccessException|RuntimeException ignored){}
        }
        actions.add(SHORTCUT);actions.add(TILE);actions.add(EXTRA_TILE);
        PackageManager pm=c.getPackageManager();
        for(String action:actions){
            check(cancel);
            if(result.size()>=LIMIT)break;
            Intent requested=request(action);
            try{
                for(ResolveInfo candidate:pm.queryIntentActivities(requested,PackageManager.MATCH_SYSTEM_ONLY|PackageManager.GET_META_DATA)){
                    check(cancel);
                    if(result.size()>=LIMIT)break;
                    ActivityInfo a=candidate.activityInfo;
                    if(!publicSettingsActivity(c,a))continue;
                    String title=tileLabel(pm,candidate);
                    String application=label(a.applicationInfo.loadLabel(pm));
                    if(title==null||title.equalsIgnoreCase(application))continue;
                    String exact=new ComponentName(a.packageName,a.name).flattenToString();
                    if(!seen.add(exact))continue;
                    boolean developer=developer(a);
                    if(developer&&!DeveloperState.enabled(c))continue;
                    result.add(page(pm,candidate,action,exact,title,developer));
                }
            }catch(RuntimeException unavailable){check(cancel);}
        }
        return result;
    }
    private static String tileText(PackageManager pm,ActivityInfo a,String key){
        if(a.metaData==null)return null;
        try{
            Object item=a.metaData.get(key);
            if(item instanceof CharSequence)return label((CharSequence)item);
            if(item instanceof Integer&&((Integer)item)!=0)
                return label(pm.getResourcesForApplication(a.applicationInfo).getText((Integer)item));
        }catch(PackageManager.NameNotFoundException|RuntimeException ignored){}
        return null;
    }
    private static String tileLabel(PackageManager pm,ResolveInfo candidate){
        String title=tileText(pm,candidate.activityInfo,"com.android.settings.title");
        return title!=null?title:label(candidate.loadLabel(pm));
    }
    private static SystemPages.Page page(PackageManager pm,ResolveInfo candidate,String action,String exact,
                                         String title,boolean developer){
        ActivityInfo a=candidate.activityInfo;
        String alias=action.startsWith("android.settings.")
                ?action.substring("android.settings.".length()).replace('_',' '):"";
        String summary=tileText(pm,a,"com.android.settings.summary");
        String category=tileText(pm,a,"com.android.settings.category");
        String parent=null;
        if(category!=null&&category.endsWith(".emergency"))parent="Safety and emergency";
        String[] terms=summary==null?new String[]{alias}:new String[]{alias,summary};
        int icon=a.metaData==null?0:a.metaData.getInt("com.android.settings.icon",0);
        if(icon==0)icon=candidate.getIconResource();
        return new SystemPages.Page(PUBLIC+exact,title,null,parent,developer,new String[]{action},terms,
                PUBLIC+exact,null,"Opens "+title,a.packageName,icon);
    }
    private static Intent request(String action){
        if(SHORTCUT.equals(action))return new Intent(Intent.ACTION_MAIN).addCategory(SHORTCUT);
        return new Intent(action);
    }
    private static boolean developer(ActivityInfo a){
        String name=a.name==null?"":a.name.toLowerCase(java.util.Locale.ROOT);
        return name.contains("developmentsettings")||name.contains("developeroptions");
    }
    private static boolean publicSettingsActivity(Context c,ActivityInfo a){
        if(a==null||a.applicationInfo==null||a.name==null||a.packageName==null)return false;
        // Only system-owned settings providers, not arbitrary user app activities.
        return (a.applicationInfo.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0
                &&SearchAction.accessible(c,a)&&!a.name.toLowerCase(java.util.Locale.ROOT)
                        .matches(".*(confirm|password|choose|setup|enroll|appdetail|appinfo|appnotification|provision|credential|slice).*");
    }
    private static Intent published(Context c,SystemPages.Page p){
        if(p.actions.length!=1)return null;
        String action=p.actions[0];
        if(!(action.startsWith("android.settings.")||SHORTCUT.equals(action)||TILE.equals(action)||EXTRA_TILE.equals(action)))return null;
        ComponentName exact=ComponentName.unflattenFromString(p.indexRoute.substring(PUBLIC.length()));
        if(exact==null)return null;
        Intent request=request(action);
        try {
            PackageManager pm=c.getPackageManager();
            for(ResolveInfo candidate:pm.queryIntentActivities(request,PackageManager.MATCH_SYSTEM_ONLY|PackageManager.GET_META_DATA)){
                ActivityInfo a=candidate.activityInfo;
                if(publicSettingsActivity(c,a)&&exact.equals(new ComponentName(a.packageName,a.name))
                        &&(!developer(a)||DeveloperState.enabled(c)))
                    return request.setComponent(exact).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
        }catch(RuntimeException inaccessible){}
        return null;
    }

    static List<SystemPages.Page> accessibility(Context c){
        List<SystemPages.Page> result=new ArrayList<>();
        for(AccessibilityServiceInfo service:services(c)){
            ResolveInfo info=service.getResolveInfo();
            if(info==null||info.serviceInfo==null)continue;
            String title=label(info.loadLabel(c.getPackageManager()));
            if(title==null)continue;
            ComponentName component=new ComponentName(info.serviceInfo.packageName,info.serviceInfo.name);
            String route=ACCESS+component.flattenToString();
            if(result.size()>=LIMIT)break;
            SystemPages.Page row=new SystemPages.Page(route,title,null,"Accessibility",false,
                    new String[0],new String[]{"accessibility service",component.getPackageName()},
                    route,null,"Find in Accessibility",component.getPackageName(),info.getIconResource());
            if(resolve(c,row)!=null)result.add(row);
        }
        return result;
    }
    private static List<AccessibilityServiceInfo> services(Context c){
        try{
            AccessibilityManager manager=c.getSystemService(AccessibilityManager.class);
            return manager==null?java.util.Collections.emptyList():manager.getInstalledAccessibilityServiceList();
        }catch(RuntimeException unavailable){return java.util.Collections.emptyList();}
    }
    private static AccessibilityServiceInfo service(Context c,String route){
        ComponentName target=ComponentName.unflattenFromString(route.substring(ACCESS.length()));
        if(target==null)return null;
        for(AccessibilityServiceInfo item:services(c)){
            ResolveInfo info=item.getResolveInfo();
            if(info!=null&&info.serviceInfo!=null
                    &&target.equals(new ComponentName(info.serviceInfo.packageName,info.serviceInfo.name)))return item;
        }
        return null;
    }
    private static Intent accessibilityIntent(Context c,SystemPages.Page p){
        AccessibilityServiceInfo s=service(c,p.indexRoute);
        if(s==null)return null;
        Intent target=SystemPages.systemActivity(c,new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        if(target==null)return null;
        ResolveInfo info=s.getResolveInfo();
        ComponentName component=new ComponentName(info.serviceInfo.packageName,info.serviceInfo.name);
        // Genuine installed service's row, not a guessed private fragment nor a toggle.
        String key=component.flattenToString();
        Bundle args=new Bundle();
        args.putString(SystemSettingsRoutes.HIGHLIGHT_KEY,key);
        target.putExtra(SystemSettingsRoutes.FRAGMENT_ARGUMENTS,args);
        target.putExtra(SystemSettingsRoutes.HIGHLIGHT_KEY,key);
        return target;
    }
    static Intent resolve(Context c,SystemPages.Page p){
        if(accessibilityRoute(p.indexRoute))return accessibilityIntent(c,p);
        return published(c,p);
    }
    static Drawable serviceIcon(Context c,SystemPages.Page p){
        AccessibilityServiceInfo s=service(c,p.indexRoute);
        try{return s==null?null:s.getResolveInfo().loadIcon(c.getPackageManager());}
        catch(RuntimeException unavailable){return null;}
    }
    static SystemPages.Page cached(Context c,JSONObject value){
        String route=value.optString("route","");
        // Re-read installed services independently; their actual metadata may have changed.
        if(accessibilityRoute(route))return null;
        String title=label(value.optString("title",null));
        org.json.JSONArray actions=value.optJSONArray("actions");
        if(title==null||actions==null||actions.length()!=1)return null;
        String action=actions.optString(0,"");
        String id=route;
        String alias=action.startsWith("android.settings.")
                ?action.substring("android.settings.".length()).replace('_',' '):"";
        SystemPages.Page p=new SystemPages.Page(id,title,null,null,false,new String[]{action},
                new String[]{alias},route,null,"Opens "+title,
                value.optString("iconPackage",null),value.optInt("iconResource",0));
        Intent target=published(c,p);
        if(target==null)return null;
        try{
            PackageManager pm=c.getPackageManager();
            ComponentName exact=target.getComponent();
            for(ResolveInfo candidate:pm.queryIntentActivities(request(action).setPackage(exact.getPackageName()),
                    PackageManager.MATCH_SYSTEM_ONLY|PackageManager.GET_META_DATA)){
                ActivityInfo a=candidate.activityInfo;
                if(publicSettingsActivity(c,a)&&exact.equals(new ComponentName(a.packageName,a.name))){
                    String latest=tileLabel(pm,candidate);
                    return latest==null?null:page(pm,candidate,action,exact.flattenToString(),latest,developer(a));
                }
            }
        }catch(RuntimeException unavailable){}
        return null;
    }
    private static String label(CharSequence label){
        if(label==null)return null;
        String s=label.toString().trim().replaceAll("\\s+"," ");
        return s.isEmpty()||s.length()>110?null:s;
    }
    private static void check(CancellationSignal cancel){if(cancel!=null)cancel.throwIfCanceled();}
}
