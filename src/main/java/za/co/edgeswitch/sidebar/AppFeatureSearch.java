package za.co.edgeswitch.sidebar;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.os.CancellationSignal;
import android.os.OperationCanceledException;
import android.view.accessibility.AccessibilityManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** App-published settings entry points only. Not a crawler of arbitrary exported components. */
final class AppFeatureSearch {
    private static final String FILE="app_features", ENTRIES="published_activity_keys_v1";
    private static final int MAX=512;
    private static final String[] ACTIONS={AppFeaturePolicy.PREFERENCES,AppFeaturePolicy.NETWORK};
    private AppFeatureSearch(){}

    static List<SearchAction> collect(Context c,CancellationSignal cancel){
        return collect(c,cancel,null);
    }

    static List<SearchAction> cached(Context c){
        String serialized=c.getSharedPreferences(FILE,Context.MODE_PRIVATE).getString(ENTRIES,"");
        if(serialized.isEmpty())return Collections.emptyList();
        Set<String> approved=new HashSet<>();
        for(String key:serialized.split("\n",MAX+1)){
            if(approved.size()>=MAX)break;
            if(key.startsWith(AppFeaturePolicy.PREFIX)&&key.length()<=550)approved.add(key);
        }
        if(approved.isEmpty())return Collections.emptyList();
        // Revalidate the permission/handler and fetch current labels, but don't add new entries
        // until the user asks to Refresh. No app code or preferences are opened.
        return collect(c,null,approved);
    }

    static void commit(Context c,List<SearchAction> features){
        Set<String> keys=new java.util.LinkedHashSet<>();
        for(SearchAction feature:features){
            if(keys.size()>=MAX)break;
            if(feature!=null&&feature.appFeature&&feature.key.length()<=550&&!feature.key.contains("\n"))
                keys.add(feature.key);
        }
        c.getSharedPreferences(FILE,Context.MODE_PRIVATE).edit()
                .putString(ENTRIES,android.text.TextUtils.join("\n",keys)).apply();
    }

    private static List<SearchAction> collect(Context c,CancellationSignal cancel,Set<String> approved){
        Map<String,SearchAction> result=new LinkedHashMap<>();
        PackageManager pm=c.getPackageManager();
        for(String action:ACTIONS){
            check(cancel);
            List<ResolveInfo> matches;
            try{
                matches=pm.queryIntentActivities(new Intent(action),
                        PackageManager.MATCH_DEFAULT_ONLY|AppLaunch.MATCH_INACTIVE);
            }catch(RuntimeException unavailable){continue;}
            if(matches==null)continue;
            for(ResolveInfo match:matches){
                check(cancel);
                if(result.size()>=MAX)break;
                ActivityInfo a=match==null?null:match.activityInfo;
                if(a==null||a.packageName==null||a.name==null||c.getPackageName().equals(a.packageName)
                        ||!eligible(c,a.packageName,a,false))continue;
                String label="";
                try{label=safeLabel(match.loadLabel(pm),"");}
                catch(RuntimeException ignored){}
                add(c,result,approved,action,a,label);
            }
        }
        if(result.size()<MAX)for(AccessibilityServiceInfo service:accessibility(c)){
            check(cancel);
            if(result.size()>=MAX)break;
            ComponentName target=accessibilityTarget(service);
            if(target==null||c.getPackageName().equals(target.getPackageName()))continue;
            try{
                ActivityInfo activity=pm.getActivityInfo(target,AppLaunch.MATCH_INACTIVE);
                if(eligible(c,target.getPackageName(),activity,false))
                    add(c,result,approved,AppFeaturePolicy.ACCESSIBILITY,activity,AppFeaturePolicy.title(AppFeaturePolicy.ACCESSIBILITY));
            }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){}
        }
        return new ArrayList<>(result.values());
    }

    private static void add(Context c,Map<String,SearchAction> result,Set<String> approved,
                            String action,ActivityInfo activity,String label){
        final String pkg=activity.packageName;
        ComponentName component=new ComponentName(pkg,activity.name);
        String key=AppFeaturePolicy.PREFIX+AppFeaturePolicy.code(action)+":"+component.flattenToString();
        if(key.length()>550||key.indexOf('\n')>=0||(approved!=null&&!approved.contains(key))
                ||result.containsKey(key))return;
        String owner=pkg;
        try{owner=safeLabel(c.getPackageManager().getApplicationLabel(activity.applicationInfo),pkg);}
        catch(RuntimeException ignored){}
        if(label.isEmpty()||label.equals(owner)||label.equals(pkg))label=AppFeaturePolicy.title(action);
        Intent intent=new Intent(action).setPackage(pkg).setComponent(component);
        result.put(key,SearchAction.feature(key,label,owner,pkg,intent));
    }

    private static List<AccessibilityServiceInfo> accessibility(Context c){
        try{
            AccessibilityManager service=c.getSystemService(AccessibilityManager.class);
            if(service!=null){
                List<AccessibilityServiceInfo> installed=service.getInstalledAccessibilityServiceList();
                if(installed!=null)return installed;
            }
        }catch(RuntimeException unavailable){}
        return Collections.emptyList();
    }

    private static ComponentName accessibilityTarget(AccessibilityServiceInfo candidate){
        if(candidate==null)return null;
        ResolveInfo declared=candidate.getResolveInfo();
        ServiceInfo service=declared==null?null:declared.serviceInfo;
        if(service==null||service.packageName==null
                ||!"android.permission.BIND_ACCESSIBILITY_SERVICE".equals(service.permission))return null;
        String settings=candidate.getSettingsActivityName();
        if(settings==null||settings.isEmpty()||settings.indexOf('/')>=0)return null;
        return ComponentName.createRelative(service.packageName,settings);
    }

    private static Intent revalidateAccessibility(Context c,ComponentName expected){
        try{
            for(AccessibilityServiceInfo candidate:accessibility(c)){
                if(!expected.equals(accessibilityTarget(candidate)))continue;
                ActivityInfo a=c.getPackageManager().getActivityInfo(expected,0);
                if(a!=null&&expected.getClassName().equals(a.name)&&eligible(c,expected.getPackageName(),a,true))
                    return new Intent(Intent.ACTION_MAIN).setPackage(expected.getPackageName()).setComponent(expected);
            }
        }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){}
        return null;
    }

    static Intent revalidate(Context c,Intent route){
        if(route==null||AppFeaturePolicy.code(route.getAction())==null)return null;
        ComponentName expected=route.getComponent();
        if(expected==null||!expected.getPackageName().equals(route.getPackage()))return null;
        if(AppFeaturePolicy.ACCESSIBILITY.equals(route.getAction()))return revalidateAccessibility(c,expected);
        // Re-match the published contract with an implicit package-only lookup, not an explicit
        // lookup which would still return a component if an update removed its intent filter.
        Intent implicit=new Intent(route.getAction()).setPackage(expected.getPackageName());
        try{
            List<ResolveInfo> matches=c.getPackageManager().queryIntentActivities(implicit,PackageManager.MATCH_DEFAULT_ONLY);
            if(matches!=null)for(ResolveInfo candidate:matches){
                ActivityInfo a=candidate==null?null:candidate.activityInfo;
                if(a!=null&&expected.getClassName().equals(a.name)
                        &&eligible(c,expected.getPackageName(),a,true))
                    return implicit.setComponent(expected);
            }
        }catch(RuntimeException unavailable){}
        return null;
    }

    private static boolean eligible(Context c,String expected,ActivityInfo a,boolean needAppEnabled){
        if(a==null||a.applicationInfo==null||a.packageName==null||a.name==null
                ||!a.packageName.equals(a.applicationInfo.packageName))return false;
        try {
            PackageManager pm=c.getPackageManager();
            return AppFeaturePolicy.eligible(expected,a.packageName,a.exported,
                    AppLaunch.isLauncherComponentEnabled(pm,a),
                    a.permission==null||c.checkSelfPermission(a.permission)==PackageManager.PERMISSION_GRANTED)
                    &&(!needAppEnabled||!AppLaunch.isDisabled(pm,a.applicationInfo));
        }catch(RuntimeException unavailable){return false;}
    }

    private static void check(CancellationSignal signal){
        if(signal!=null)signal.throwIfCanceled();
        if(Thread.currentThread().isInterrupted())throw new OperationCanceledException();
    }

    private static String safeLabel(CharSequence raw,String fallback){
        if(raw==null)return fallback;
        String s=raw.toString().replaceAll("[\\p{Cc}\\p{Cf}]+"," ").trim();
        if(s.isEmpty())return fallback;
        return s.substring(0,Math.min(120,s.length()));
    }
}
