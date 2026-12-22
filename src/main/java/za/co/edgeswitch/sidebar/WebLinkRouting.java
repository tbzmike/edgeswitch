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
    static final String REQUIRE_SITE_APPROVAL="edgeswitch_require_site_approval",
            REQUIRE_SITE_MATCH="edgeswitch_require_site_match";
    private static final int INACTIVE=PackageManager.MATCH_DISABLED_COMPONENTS|PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS;
    private static final int FLAGS=PackageManager.MATCH_DEFAULT_ONLY
            |PackageManager.GET_RESOLVED_FILTER|PackageManager.MATCH_ALL
            |PackageManager.MATCH_DISABLED_COMPONENTS|PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS;
    private WebLinkRouting() {}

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
        if(!LinkSupportIndex.mayDeclareSite(LinkSupportIndex.read(c),info,link.getScheme(),link.getHost()))return;
        for(ApkLinkManifest.Declaration declaration:FrozenWebDeclarations.declarations(info)){
            if(Thread.currentThread().isInterrupted())return;
            ComponentName component=FrozenWebDeclarations.component(app.packageName,declaration.activity);
            Choice old=found.get(component);
            if(old!=null&&old.website)continue;
            if(!FrozenWebDeclarations.matches(declaration,link))continue;
            try{
                ActivityInfo activity=pm.getActivityInfo(component,INACTIVE);
                if(!activity.exported||activity.applicationInfo==null
                        ||!app.packageName.equals(activity.packageName)
                        ||(activity.permission!=null&&c.checkSelfPermission(activity.permission)!=PackageManager.PERMISSION_GRANTED)
                        ||!FileOpenPolicy.enabled(declaration.enabled,pm.getComponentEnabledSetting(component)))continue;
                CharSequence name=activity.loadLabel(pm);
                String label=name==null?app.packageName:name.toString().replaceAll(
                        "[\\p{Cntrl}\u202a-\u202e\u2066-\u2069]"," ").trim();
                if(label.isEmpty())label=app.packageName;
                if(label.length()>100)label=label.substring(0,100);
                found.put(component,new Choice(component,label,true,true));
            }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){/* Removed or no longer accessible. */}
        }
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
            if(rank>bestRank||(rank>0&&rank==bestRank&&best.frozen&&!item.frozen)){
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
    static boolean open(Context c,URI link,ComponentName selected) {
        return open(c,link,selected,false);
    }
    static boolean open(Context c,URI link,ComponentName selected,boolean requireSite) {
        Choice live=find(c,link,selected);
        if(live==null||live.frozen||requireSite&&!live.website)return false;
        try{
            c.startActivity(view(link).setComponent(live.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        }catch(RuntimeException unavailable){return false;}
    }
}
