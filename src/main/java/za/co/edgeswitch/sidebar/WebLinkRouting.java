package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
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
        try{
            for(ResolveInfo r:pm.queryIntentActivities(view(link),PackageManager.MATCH_DEFAULT_ONLY
                    |PackageManager.GET_RESOLVED_FILTER|PackageManager.MATCH_ALL
                    |PackageManager.MATCH_DISABLED_COMPONENTS|PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS)){
                ActivityInfo a=r.activityInfo;
                if(a==null||a.applicationInfo==null||a.packageName==null||a.name==null||!a.exported
                        ||c.getPackageName().equals(a.packageName)
                        ||(a.permission!=null&&c.checkSelfPermission(a.permission)!=PackageManager.PERMISSION_GRANTED))continue;
                // Only an Android-matched authority qualifies as an app for this site.
                // Generic HTTP(S) handlers are listed separately as web browsers.
                if(r.filter==null||!r.filter.hasDataScheme(link.getScheme()))continue;
                boolean site=r.filter.countDataAuthorities()>0;
                if(site&&r.filter.matchDataAuthority(Uri.parse(link.toASCIIString()))<0)continue;
                if(!site&&(r.filter.countDataPaths()>0||r.filter.countDataSchemeSpecificParts()>0))continue;
                ComponentName component=new ComponentName(a.packageName,a.name);
                try{
                    if(!FileOpenPolicy.enabled(a.enabled,pm.getComponentEnabledSetting(component)))continue;
                    boolean frozen=!FileOpenPolicy.enabled(a.applicationInfo.enabled,pm.getApplicationEnabledSetting(a.packageName));
                    CharSequence name=a.loadLabel(pm);
                    String label=name==null?a.packageName:name.toString().replaceAll(
                            "[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]"," ").trim();
                    if(label.isEmpty())label=a.packageName;
                    if(label.length()>100)label=label.substring(0,100);
                    Choice old=found.get(component);
                    if(old==null||site&&!old.website)found.put(component,new Choice(component,label,site,frozen));
                }catch(RuntimeException ignored){/* It may have been removed since query. */}
            }
        }catch(RuntimeException ignored){/* Candidate lookup unavailable. */}
        List<Choice> items=new ArrayList<>(found.values());
        items.sort(Comparator.comparing((Choice item)->!item.website)
                .thenComparing(item->item.label,String.CASE_INSENSITIVE_ORDER)
                .thenComparing(item->item.component.flattenToString()));
        return items;
    }

    static Choice find(Context c,URI link,ComponentName selected){
        for(Choice choice:choices(c,link))if(choice.component.equals(selected))return choice;
        return null;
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
