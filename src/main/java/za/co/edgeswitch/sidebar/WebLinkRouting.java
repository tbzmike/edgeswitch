package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Route the exact shared URL only after an explicit pick; never access it in EdgeSwitch. */
final class WebLinkRouting {
    static final String PRIVATE_REQUEST="edgeswitch_link_request";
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
        collect(c,pm,link,null,false,found);
        if(android.os.Build.VERSION.SDK_INT>=31)try{
            // The generic Android resolver may remove an unverified domain handler
            // before listing browsers. Check all installed packages, on demand in
            // the picker's worker. An exact exported filter is still required.
            LinkSupportIndex.Snapshot index=LinkSupportIndex.read(c);
            for(ApplicationInfo app:pm.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS
                    |PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS)){
                if(Thread.currentThread().isInterrupted())break;
                if(app.packageName==null||c.getPackageName().equals(app.packageName)
                        ||(app.flags&ApplicationInfo.FLAG_INSTALLED)==0)continue;
                if(LinkSupportIndex.needsExactLookup(index,app,link.getScheme(),link.getHost()))
                    collect(c,pm,link,app.packageName,true,found);
            }
        }catch(RuntimeException unavailable){/* Keep ordinary resolver results. */}
        List<Choice> items=new ArrayList<>(found.values());
        items.sort(Comparator.comparing((Choice item)->!item.website)
                .thenComparing(item->item.label,String.CASE_INSENSITIVE_ORDER)
                .thenComparing(item->item.component.flattenToString()));
        return items;
    }

    private static void collect(Context c,PackageManager pm,URI link,String pkg,
                                boolean websiteOnly,Map<ComponentName,Choice> found) {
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
                if(websiteOnly&&!site)continue;
                if(!site&&(r.filter.countDataAuthorities()>0
                        ||r.filter.countDataPaths()>0||r.filter.countDataSchemeSpecificParts()>0))continue;
                ComponentName component=new ComponentName(a.packageName,a.name);
                Choice old=found.get(component);
                if(old!=null&&(old.website||!site))continue;
                try{
                    if(!FileOpenPolicy.enabled(a.enabled,pm.getComponentEnabledSetting(component)))continue;
                    boolean frozen=!FileOpenPolicy.enabled(a.applicationInfo.enabled,pm.getApplicationEnabledSetting(a.packageName));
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

    private static boolean specificAuthority(IntentFilter filter,URI link){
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

    static Choice find(Context c,URI link,ComponentName selected){
        // Revalidate only the chosen package on tap, not the full app inventory.
        Map<ComponentName,Choice> found=new LinkedHashMap<>();
        collect(c,c.getPackageManager(),link,selected.getPackageName(),false,found);
        return found.get(selected);
    }
    static boolean open(Context c,URI link,ComponentName selected) {
        Choice live=find(c,link,selected);
        if(live==null||live.frozen)return false;
        try{
            c.startActivity(view(link).setComponent(live.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        }catch(RuntimeException unavailable){return false;}
    }
}
