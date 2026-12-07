package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.ResolveInfo;
import android.os.CancellationSignal;
import android.os.OperationCanceledException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class AppFeatureDiscoveryTest {
    public static void main(String[] args){
        Context c=new Context();
        ResolveInfo valid=activity("org.reader","DisplayOptions","Read options");
        ResolveInfo frozen=activity("org.mail","DataUsage","Data use");
        frozen.activityInfo.applicationInfo.enabled=false;
        ResolveInfo unexported=activity("org.hidden","Prefs","Hidden");
        unexported.activityInfo.exported=false;
        ResolveInfo disabled=activity("org.disabled","Prefs","Disabled");
        disabled.activityInfo.enabled=false;
        ResolveInfo permission=activity("org.protected","Prefs","Protected");
        permission.activityInfo.permission="private.permission";
        ResolveInfo self=activity(c.getPackageName(),"Prefs","EdgeSwitch");
        List<ResolveInfo> preferences=new ArrayList<>(Arrays.asList(valid,valid,unexported,disabled,permission,self));
        c.getPackageManager().byAction.put(AppFeaturePolicy.PREFERENCES,preferences);
        c.getPackageManager().byAction.put(AppFeaturePolicy.NETWORK,Arrays.asList(frozen));
        c.getPackageManager().byAction.put("org.arbitrary",Arrays.asList(activity("org.arbitrary","Erase","Delete")));
        check(AppFeatureSearch.cached(c).isEmpty()&&c.getPackageManager().queries==0);
        List<SearchAction> first=AppFeatureSearch.collect(c,new CancellationSignal());
        check(first.size()==2);
        check(first.get(0).label.equals("Read options"));
        check(first.get(1).packageName.equals("org.mail"));
        check(AppFeatureSearch.revalidate(c,first.get(0).route)!=null);
        check(AppFeatureSearch.revalidate(c,first.get(1).route)==null); // Frozen app isn't started.
        frozen.activityInfo.applicationInfo.enabled=true;
        check(AppFeatureSearch.revalidate(c,first.get(1).route)!=null);
        AppFeatureSearch.commit(c,first);
        preferences.add(activity("org.new","Prefs","New"));
        check(AppFeatureSearch.cached(c).size()==2);
        preferences.removeIf(r->r==valid);
        check(AppFeatureSearch.revalidate(c,first.get(0).route)==null);
        check(AppFeatureSearch.cached(c).size()==1);
        check(AppFeatureSearch.collect(c,new CancellationSignal()).size()==2);
        ResolveInfo accessible=activity("org.reader","A11ySettings","Screen Reader Settings");
        ResolveInfo service=activity("org.reader","A11yService","Screen Reader");
        service.serviceInfo=new android.content.pm.ServiceInfo();
        service.serviceInfo.packageName="org.reader";
        service.serviceInfo.permission="android.permission.BIND_ACCESSIBILITY_SERVICE";
        c.getPackageManager().exact.put("org.reader/org.reader.A11ySettings",accessible.activityInfo);
        c.accessibility.installed.add(new android.accessibilityservice.AccessibilityServiceInfo(service,".A11ySettings"));
        check(AppFeatureSearch.cached(c).size()==1);
        List<SearchAction> withA11y=AppFeatureSearch.collect(c,new CancellationSignal());
        SearchAction a11y=withA11y.stream().filter(a->a.key.contains(":accessibility:")).findFirst().get();
        check(a11y.packageName.equals("org.reader"));
        check(AppFeatureSearch.revalidate(c,a11y.route).getAction().equals(android.content.Intent.ACTION_MAIN));
        accessible.activityInfo.exported=false;
        check(AppFeatureSearch.revalidate(c,a11y.route)==null);
        check(AppFeatureSearch.collect(c,new CancellationSignal()).size()==2);
        accessible.activityInfo.exported=true;
        service.serviceInfo.permission="unrelated.permission";
        check(AppFeatureSearch.collect(c,new CancellationSignal()).size()==2);
        c.accessibility.installed.clear();
        check(AppFeatureSearch.revalidate(c,a11y.route)==null);
        CancellationSignal cancelled=new CancellationSignal();
        cancelled.cancel();
        try{AppFeatureSearch.collect(c,cancelled);throw new AssertionError();}
        catch(OperationCanceledException expected){}
        System.out.println("App feature discovery: no scans before Refresh, scoped cache, no private/foreign routes, frozen gate, complete revalidation passed.");
    }

    private static ResolveInfo activity(String pkg,String component,String label){
        ActivityInfo a=new ActivityInfo();
        a.packageName=pkg;a.name=pkg+"."+component;
        a.applicationInfo.packageName=pkg;a.applicationInfo.label=pkg;
        return new ResolveInfo(a,label);
    }
    private static void check(boolean pass){if(!pass)throw new AssertionError();}
}
