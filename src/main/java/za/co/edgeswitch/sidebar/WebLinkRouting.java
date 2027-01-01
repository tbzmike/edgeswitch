package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageInfo;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Resolve exact URLs without fetching them. Unremembered automatic routes require Android approval. */
final class WebLinkRouting {
    static final String PRIVATE_REQUEST="edgeswitch_link_request";
    static final String BROWSABLE_REQUEST="edgeswitch_link_browsable";
    static final String REQUIRE_SITE_APPROVAL="edgeswitch_require_site_approval",
            REQUIRE_SITE_MATCH="edgeswitch_require_site_match";
    private static final int INACTIVE=PackageManager.MATCH_DISABLED_COMPONENTS|PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS;
    private static final int FLAGS=PackageManager.MATCH_DEFAULT_ONLY
            |PackageManager.GET_RESOLVED_FILTER|PackageManager.MATCH_ALL
            |PackageManager.MATCH_DISABLED_COMPONENTS|PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS;
    private static final String PACKAGE_SITE="za.co.edgeswitch.sidebar.VerifiedPackageSite";
    private WebLinkRouting() {}

    static ComponentName packageSite(String pkg){return new ComponentName(pkg,PACKAGE_SITE);}
    static boolean deferred(ComponentName component){return PACKAGE_SITE.equals(component.getClassName());}

    static Intent view(URI url){
        return new Intent(Intent.ACTION_VIEW,Uri.parse(url.toASCIIString()))
                .addCategory(Intent.CATEGORY_BROWSABLE);
    }

    static final class Choice {
        final ComponentName component;
        final String label;
        final boolean website,frozen;
        Choice(ComponentName component,String label,boolean website,boolean frozen){
            this.component=component;this.label=label;this.website=website;this.frozen=frozen;
        }
    }

    static List<Choice> choices(Context c,URI link) {
        Map<ComponentName,Choice> found=new LinkedHashMap<>();
        PackageManager pm=c.getPackageManager();
        collect(c,pm,link,null,found);
        try{
            // Android's global results can favor its own browser role holder
            // or an approved app for this host. Query each visible installed
            // package for the exact URL, including frozen browser packages.
            // This runs only in the picker's cancellable foreground lookup.
            for(PackageInfo info:pm.getInstalledPackages(PackageManager.MATCH_DISABLED_COMPONENTS
                    |PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS)){
                ApplicationInfo app=info.applicationInfo;
                if(app==null)continue;
                if(Thread.currentThread().isInterrupted())break;
                if(app.packageName==null||c.getPackageName().equals(app.packageName)
                        ||(app.flags&ApplicationInfo.FLAG_INSTALLED)==0)continue;
                collect(c,pm,link,app.packageName,found);
                if(!hasSite(found,app.packageName))collectFrozenDeclarations(c,pm,link,info,found);
                if(!hasSite(found,app.packageName)){
                    Choice association=associatedChoice(c,link,app);
                    if(association==null&&(approval(c,link,app.packageName)>0||SignedSiteAssociations.matches(pm,link,app.packageName))){
                        Choice exact=resolveAssociatedEnabled(c,link,app.packageName);
                        if(exact!=null)association=new Choice(packageSite(app.packageName),exact.label,true,false);
                    }
                    if(association!=null)found.put(association.component,association);
                }
            }
        }catch(RuntimeException unavailable){/* Keep ordinary resolver results. */}
        List<Choice> items=new ArrayList<>(found.values());
        items.sort(Comparator.comparing((Choice item)->!item.website)
                .thenComparing(item->item.label,String.CASE_INSENSITIVE_ORDER)
                .thenComparing(item->item.component.flattenToString()));
        return items;
    }

    private static void collect(Context c,PackageManager pm,URI link,String pkg,
                                Map<ComponentName,Choice> found) {
        Intent request=view(link);
        if(pkg!=null)request.setPackage(pkg);
        try{
            for(ResolveInfo r:pm.queryIntentActivities(request,FLAGS)){
                ActivityInfo a=r.activityInfo;
                if(a==null||a.applicationInfo==null||a.packageName==null||a.name==null||!a.exported
                        ||c.getPackageName().equals(a.packageName)
                        ||(a.permission!=null&&c.checkSelfPermission(a.permission)!=PackageManager.PERMISSION_GRANTED))continue;
                if(r.filter==null||!r.filter.hasDataScheme(link.getScheme()))continue;
                boolean site=specificAuthority(r.filter,link);
                if(!site&&(r.filter.countDataAuthorities()>0
                        ||r.filter.countDataPaths()>0||r.filter.countDataSchemeSpecificParts()>0))continue;
                ComponentName component=new ComponentName(a.packageName,a.name);
                Choice old=found.get(component);
                if(old!=null&&(old.website||!site))continue;
                try{
                    if(!FileOpenPolicy.enabled(a.enabled,pm.getComponentEnabledSetting(component)))continue;
                    boolean frozen=AppLaunch.isDisabled(pm,a.applicationInfo)||DhizukuFreezer.owns(c,a.packageName);
                    CharSequence name=a.loadLabel(pm);
                    String label=name==null?a.packageName:name.toString().replaceAll(
                            "[\\p{Cntrl}\u202a-\u202e\u2066-\u2069]"," ").trim();
                    if(label.isEmpty())label=a.packageName;
                    if(label.length()>100)label=label.substring(0,100);
                    found.put(component,new Choice(component,label,site,frozen));
                }catch(RuntimeException ignored){/* It may have been removed since query. */}
            }
        }catch(RuntimeException ignored){/* Candidate lookup unavailable. */}
    }

    private static boolean hasSite(Map<ComponentName,Choice> choices,String pkg){
        for(Choice choice:choices.values())if(choice.website&&pkg.equals(choice.component.getPackageName()))return true;
        return false;
    }

    // PackageManager may report only default/browser filters, or omit a disabled
    // package's filters on some builds. Read its installed APK declarations as a
    // second source. Never use this fallback to launch an enabled app directly.
    static void collectFrozenDeclarations(Context c,PackageManager pm,URI link,PackageInfo info,
                                          Map<ComponentName,Choice> found){
        ApplicationInfo app=info.applicationInfo;
        if(app==null||app.packageName==null||c.getPackageName().equals(app.packageName)
                ||(app.flags&ApplicationInfo.FLAG_INSTALLED)==0)return;
        try{
            if(!AppLaunch.isDisabled(pm,app)&&!DhizukuFreezer.owns(c,app.packageName))return;
        }catch(RuntimeException unavailable){return;}
        boolean indexed=LinkSupportIndex.mayDeclareSite(LinkSupportIndex.read(c),info,link.getScheme(),link.getHost());
        if(app.packageName.equals("za.co.edgeswitch.filehandler"))android.util.Log.i("EdgeBrowserDiag","frozen declaration index="+indexed+" scheme="+link.getScheme());
        if(!indexed)return;
        for(ApkLinkManifest.Declaration declaration:FrozenWebDeclarations.declarations(info)){
            if(Thread.currentThread().isInterrupted())return;
            ComponentName component=FrozenWebDeclarations.component(app.packageName,declaration.activity);
            Choice old=found.get(component);
            if(old!=null&&old.website)continue;
            boolean site=declaration.browsable&&FrozenWebDeclarations.matches(declaration,link);
            boolean browser=declaration.genericWeb(link.getScheme());
            if(app.packageName.equals("za.co.edgeswitch.filehandler"))android.util.Log.i("EdgeBrowserDiag","declaration="+declaration.activity+" enabled="+declaration.enabled+" browser="+browser+" site="+site+" old="+(old!=null));
            if(!site&&!browser||old!=null&&!site)continue;
            try{
                ActivityInfo activity=pm.getActivityInfo(component,INACTIVE);
                if(app.packageName.equals("za.co.edgeswitch.filehandler"))android.util.Log.i("EdgeBrowserDiag","component="+component.getClassName()+" exported="+activity.exported+" override="+pm.getComponentEnabledSetting(component));
                if(!activity.exported||activity.applicationInfo==null
                        ||!app.packageName.equals(activity.packageName)
                        ||(activity.permission!=null&&c.checkSelfPermission(activity.permission)!=PackageManager.PERMISSION_GRANTED)
                        ||!FileOpenPolicy.enabled(declaration.enabled,pm.getComponentEnabledSetting(component)))continue;
                CharSequence name=activity.loadLabel(pm);
                String label=name==null?app.packageName:name.toString().replaceAll(
                        "[\\p{Cntrl}\u202a-\u202e\u2066-\u2069]"," ").trim();
                if(label.isEmpty())label=app.packageName;
                if(label.length()>100)label=label.substring(0,100);
                found.put(component,new Choice(component,label,site,true));
                if(app.packageName.equals("za.co.edgeswitch.filehandler"))android.util.Log.i("EdgeBrowserDiag","added="+label+" site="+site);
            }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){/* Removed or no longer accessible. */}
        }
    }

    // Verified/selected Android App Links are package-level associations, not
    // evidence that an individual disabled Activity can be queried. Retain the
    // associated frozen package as a candidate; resolve the actual original URI
    // anew after thaw. This path is generic across installed packages.
    static Choice associatedChoice(Context c,URI link,ApplicationInfo app){
        if(app==null||app.packageName==null||c.getPackageName().equals(app.packageName)
                ||(app.flags&ApplicationInfo.FLAG_INSTALLED)==0)return null;
        PackageManager pm=c.getPackageManager();
        try{
            if(!AppLaunch.isDisabled(pm,app)&&!DhizukuFreezer.owns(c,app.packageName))return null;
            boolean seed=SignedSiteAssociations.matches(pm,link,app.packageName);
            if(!seed){
                if(approval(c,link,app.packageName)==0)return null;
                try{
                    PackageInfo info=pm.getPackageInfo(app.packageName,INACTIVE);
                    if(!FrozenWebDeclarations.mayResolveAssociated(info,link))return null;
                }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){/* rely on verified domain */}
            }
            CharSequence name=app.loadLabel(pm);
            String label=name==null?app.packageName:name.toString().replaceAll(
                    "[\\p{Cntrl}\u202a-\u202e\u2066-\u2069]"," ").trim();
            if(label.isEmpty())label=app.packageName;
            if(label.length()>100)label=label.substring(0,100);
            return new Choice(packageSite(app.packageName),label,true,true);
        }catch(RuntimeException unavailable){return null;}
    }

    private static final class SiteDelivery {
        final Choice choice;
        final Intent intent,nativeIntent;
        SiteDelivery(Choice choice,Intent intent){this(choice,intent,null);}
        SiteDelivery(Choice choice,Intent intent,Intent nativeIntent){
            this.choice=choice;this.intent=intent;this.nativeIntent=nativeIntent;
        }
    }

    // Query the same category combination that will actually be delivered.
    // Android's native resolver can rank multiple activities for one URL; do not
    // blindly pick the first manifest match or strip BROWSABLE after resolving it.
    private static SiteDelivery resolveSite(Context c,URI link,String pkg,
                                            ComponentName selected,boolean preferBrowsable){
        PackageManager pm=c.getPackageManager();
        try{
            ApplicationInfo app=pm.getApplicationInfo(pkg,INACTIVE);
            if(AppLaunch.isDisabled(pm,app)||DhizukuFreezer.owns(c,pkg))return null;
            for(boolean browsable:new boolean[]{preferBrowsable,!preferBrowsable}){
                Intent request=new Intent(Intent.ACTION_VIEW,Uri.parse(link.toASCIIString()));
                if(browsable)request.addCategory(Intent.CATEGORY_BROWSABLE);
                Intent scoped=new Intent(request).setPackage(pkg);
                int flags=PackageManager.MATCH_DEFAULT_ONLY|PackageManager.GET_RESOLVED_FILTER;
                Map<ComponentName,Choice> matches=new LinkedHashMap<>();
                for(ResolveInfo result:pm.queryIntentActivities(scoped,flags)){
                    ActivityInfo a=result.activityInfo;
                    if(a==null||a.applicationInfo==null||a.name==null||!pkg.equals(a.packageName)||!a.exported
                            ||(a.permission!=null&&c.checkSelfPermission(a.permission)!=PackageManager.PERMISSION_GRANTED))continue;
                    ComponentName component=new ComponentName(pkg,a.name);
                    if(!FileOpenPolicy.enabled(a.enabled,pm.getComponentEnabledSetting(component)))continue;
                    if(result.filter==null){
                        // Some OEM resolvers omit GET_RESOLVED_FILTER while
                        // returning an exact match. Retain the previously
                        // validated component, or a signed/approved package
                        // only when the resolver itself selected this target.
                        if(!component.equals(selected)
                                &&!(approval(c,link,pkg)>0||SignedSiteAssociations.matches(pm,link,pkg)))continue;
                    }else if(!specificAuthority(result.filter,link))continue;
                    CharSequence label=a.loadLabel(pm);
                    matches.put(component,new Choice(component,label==null?pkg:label.toString(),true,false));
                }
                if(matches.isEmpty())continue;
                // Prefer the exact component Android itself selects once
                // the app is enabled. Keep a package-restricted fallback.
                ComponentName nativeTarget=resolvedComponent(pm.resolveActivity(request,flags));
                ComponentName scopedTarget=resolvedComponent(pm.resolveActivity(scoped,flags));
                Choice nativeChoice=matches.get(nativeTarget);
                Choice scopedChoice=matches.get(scopedTarget);
                if(nativeChoice!=null){
                    return new SiteDelivery(nativeChoice,nativeTarget.equals(scopedTarget)
                            ?scoped:scoped.setComponent(nativeTarget),request);
                }
                if(scopedChoice!=null)return new SiteDelivery(scopedChoice,scoped);
                Choice exact=matches.get(selected);
                if(exact==null)exact=matches.values().iterator().next();
                return new SiteDelivery(exact,scoped.setComponent(exact.component));
            }
        }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){}
        return null;
    }

    // This check is only used by the active foreground handoff immediately
    // after enabling an app. It does not launch anything or persist the URI.
    static boolean nativeReady(Context c,URI link,ComponentName selected,boolean preferBrowsable){
        SiteDelivery found=resolveSite(c,link,selected.getPackageName(),selected,preferBrowsable);
        return found!=null&&found.nativeIntent!=null;
    }

    private static ComponentName resolvedComponent(ResolveInfo resolved){
        ActivityInfo info=resolved==null?null:resolved.activityInfo;
        return info==null||info.packageName==null||info.name==null?null:new ComponentName(info.packageName,info.name);
    }

    private static Choice resolveAssociatedEnabled(Context c,URI link,String pkg){
        if(approval(c,link,pkg)==0&&!SignedSiteAssociations.matches(c.getPackageManager(),link,pkg))return null;
        SiteDelivery delivery=resolveSite(c,link,pkg,null,true);
        return delivery==null?null:delivery.choice;
    }

    static boolean specificAuthority(IntentFilter filter,URI link){
        int count=filter.countDataAuthorities();
        if(count==0)return false;
        String host=link.getHost().toLowerCase(java.util.Locale.ROOT);
        for(int i=0;i<count;i++){
            IntentFilter.AuthorityEntry entry=filter.getDataAuthority(i);
            String declared=entry.getHost().toLowerCase(java.util.Locale.ROOT);
            if(host.equals(declared)||(declared.startsWith("*.")&&declared.length()>2
                    &&host.endsWith(declared.substring(1))&&host.length()>declared.length()-1)){
                if(entry.match(Uri.parse(link.toASCIIString()))>=0)return true;
            }
        }
        return false;
    }

    static Choice automaticSite(Context c,URI link,List<Choice> apps){
        if(android.os.Build.VERSION.SDK_INT<31)return null;
        Choice best=null;
        int bestRank=0;
        Map<String,Integer> ranks=new LinkedHashMap<>();
        for(Choice item:apps){
            if(!item.website)continue;
            int rank=ranks.computeIfAbsent(item.component.getPackageName(),pkg->approval(c,link,pkg));
            if(rank>bestRank||(rank>0&&rank==bestRank&&
                    (deferred(best.component)&&!deferred(item.component)
                     ||deferred(best.component)==deferred(item.component)&&best.frozen&&!item.frozen))){
                best=item;bestRank=rank;
            }
        }
        return best;
    }

    static int approval(Context c,URI link,String pkg){
        if(android.os.Build.VERSION.SDK_INT<31)return 0;
        try{
            android.content.pm.verify.domain.DomainVerificationManager manager=
                    c.getSystemService(android.content.pm.verify.domain.DomainVerificationManager.class);
            if(manager==null)return 0;
            android.content.pm.verify.domain.DomainVerificationUserState state=manager.getDomainVerificationUserState(pkg);
            if(state==null||!state.isLinkHandlingAllowed())return 0;
            String host=link.getHost().toLowerCase(java.util.Locale.ROOT);
            int rank=0;
            for(Map.Entry<String,Integer> item:state.getHostToStateMap().entrySet()){
                String domain=item.getKey().toLowerCase(java.util.Locale.ROOT);
                if(!host.equals(domain)&&!(domain.startsWith("*.")&&domain.length()>2
                        &&host.endsWith(domain.substring(1))&&host.length()>domain.length()-1))continue;
                int value=item.getValue();
                if(value==android.content.pm.verify.domain.DomainVerificationUserState.DOMAIN_STATE_SELECTED)return 2;
                if(value==android.content.pm.verify.domain.DomainVerificationUserState.DOMAIN_STATE_VERIFIED)rank=1;
            }
            return rank;
        }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){return 0;}
    }

    static Choice find(Context c,URI link,ComponentName selected){
        // Revalidate only the chosen package on tap, not the full app inventory.
        Map<ComponentName,Choice> found=new LinkedHashMap<>();
        PackageManager pm=c.getPackageManager();
        if(deferred(selected)){
            try{
                ApplicationInfo app=pm.getApplicationInfo(selected.getPackageName(),INACTIVE);
                Choice frozen=associatedChoice(c,link,app);
                if(frozen!=null)return frozen;
                return resolveAssociatedEnabled(c,link,selected.getPackageName());
            }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){return null;}
        }
        collect(c,pm,link,selected.getPackageName(),found);
        try{
            Choice current=found.get(selected);
            if(current==null||!current.website){
                PackageInfo info=pm.getPackageInfo(selected.getPackageName(),INACTIVE);
                collectFrozenDeclarations(c,pm,link,info,found);
            }
        }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){}
        return found.get(selected);
    }
    static Choice revalidated(Context c,URI link,Choice selected,boolean requireApproval){
        Choice live=find(c,link,selected.component);
        if(live==null||live.website!=selected.website)return null;
        if(requireApproval&&(!RoutePrefs.autoSite(c)||approval(c,link,live.component.getPackageName())==0))return null;
        return live;
    }
    /** Exact selected link into a distinct fresh task for explicit window actions.
     * Normal link routing remains unchanged. No URI reaches privileged shell. */
    static boolean openWindow(Context c,URI link,ComponentName selected,boolean requireSite,boolean preferBrowsable,android.os.Bundle options){
        Choice live=find(c,link,selected);
        if(live==null||live.frozen||requireSite&&!live.website)return false;
        try{
            Intent request;ComponentName component;
            if(live.website){
                SiteDelivery delivery=resolveSite(c,link,selected.getPackageName(),live.component,preferBrowsable);
                if(delivery==null)return false;
                request=new Intent(delivery.intent);component=delivery.choice.component;
            }else{request=view(link);component=live.component;}
            request.setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|
                    Intent.FLAG_ACTIVITY_NEW_DOCUMENT|Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
            c.startActivity(request,options);
            HandoffReport.webDelivery(c,component,"Selected exact link for a window");
            return true;
        }catch(RuntimeException unavailable){return false;}
    }

    static boolean open(Context c,URI link,ComponentName selected) {
        return open(c,link,selected,false);
    }
    static boolean open(Context c,URI link,ComponentName selected,boolean requireSite) {
        return open(c,link,selected,requireSite,true);
    }
    static boolean open(Context c,URI link,ComponentName selected,boolean requireSite,boolean preferBrowsable) {
        Choice live=find(c,link,selected);
        if(live==null||live.frozen||requireSite&&!live.website)return false;
        try{
            if(live.website){
                SiteDelivery delivery=resolveSite(c,link,selected.getPackageName(),live.component,preferBrowsable);
                if(delivery==null)return false;
                // Do not force a new task for an Activity-to-Activity deep
                // link: restoring an old launcher task can lose a cold-start
                // destination. No URL rewriting, launcher or other-app fallback.
                // Once the system's unscoped resolver identifies the exact
                // selected component, deliver as an ordinary external VIEW.
                // REQUIRE flags prevent a browser/chooser fallback; recheck the
                // target immediately before handing the request to Android.
                if(delivery.nativeIntent!=null&&android.os.Build.VERSION.SDK_INT>=30){
                    Intent nativeRequest=delivery.nativeIntent.addFlags(Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER
                            |Intent.FLAG_ACTIVITY_REQUIRE_DEFAULT);
                    if(!(c instanceof android.app.Activity))nativeRequest.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ComponentName target=resolvedComponent(c.getPackageManager().resolveActivity(nativeRequest,
                            PackageManager.MATCH_DEFAULT_ONLY));
                    if(delivery.choice.component.equals(target)){
                        try{
                            c.startActivity(nativeRequest);
                            HandoffReport.webDelivery(c,delivery.choice.component,"Android native link");
                            return true;
                        }catch(android.content.ActivityNotFoundException unavailable){/* exact package fallback */}
                    }
                }
                if(!(c instanceof android.app.Activity))delivery.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(delivery.intent);
                HandoffReport.webDelivery(c,delivery.choice.component,"Selected app link");
            }else{
                c.startActivity(view(link).setComponent(live.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                HandoffReport.webDelivery(c,live.component,"Browser");
            }
            return true;
        }catch(RuntimeException unavailable){return false;}
    }
}
