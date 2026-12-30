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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Compose only. No inbox permissions, account access, attachments, or sending. */
final class MailLinkRouting {
    static final String PRIVATE_REQUEST="edgeswitch_compose_request";
    private static final int FLAGS=PackageManager.MATCH_DEFAULT_ONLY|PackageManager.GET_RESOLVED_FILTER
        |PackageManager.MATCH_DISABLED_COMPONENTS|PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS;
    private MailLinkRouting() {}

    static Intent request(URI uri,Intent source) {
        Intent out=new Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:?".equals(uri.toString())?"mailto:":uri.toASCIIString()));
        if(source==null)return out;
        for(String key:new String[]{Intent.EXTRA_EMAIL,Intent.EXTRA_CC,Intent.EXTRA_BCC})try{
            String[] list=source.getStringArrayExtra(key);
            if(list!=null&&list.length<=100){
                boolean valid=true;
                for(String s:list)if(s==null||s.length()>512||s.indexOf('\r')>=0||s.indexOf('\n')>=0){valid=false;break;}
                if(valid)out.putExtra(key,list.clone());
            }
        }catch(RuntimeException malformed){/* Keep URI and omit invalid extras. */}
        for(String key:new String[]{Intent.EXTRA_SUBJECT,Intent.EXTRA_TEXT})try{
            String s=source.getStringExtra(key);
            if(s!=null&&s.length()<=8192)out.putExtra(key,s);
        }catch(RuntimeException malformed){/* Keep URI and omit invalid extras. */}
        return out;
    }

    static List<WebLinkRouting.Choice> choices(Context c,URI uri,String pkg) {
        Map<ComponentName,WebLinkRouting.Choice> found=new LinkedHashMap<>();
        PackageManager pm=c.getPackageManager();
        Intent query=request(uri,null);
        if(pkg!=null)query.setPackage(pkg);
        try{
            for(ResolveInfo r:pm.queryIntentActivities(query,FLAGS)){
                ActivityInfo a=r.activityInfo;
                if(a==null||a.applicationInfo==null||a.name==null||a.packageName==null||
                        !a.exported||c.getPackageName().equals(a.packageName)||
                        (a.permission!=null&&c.checkSelfPermission(a.permission)!=PackageManager.PERMISSION_GRANTED)||
                        r.filter==null||!r.filter.hasDataScheme("mailto"))continue;
                ComponentName component=new ComponentName(a.packageName,a.name);
                try{
                    if(!FileOpenPolicy.enabled(a.enabled,pm.getComponentEnabledSetting(component)))continue;
                    boolean frozen=AppLaunch.isDisabled(pm,a.applicationInfo);
                    CharSequence name=a.loadLabel(pm);
                    String label=name==null?a.packageName:name.toString().trim().replaceAll(
                            "[\\p{Cntrl}\u202a-\u202e\u2066-\u2069]"," ");
                    if(label.isEmpty())label=a.packageName;
                    if(label.length()>100)label=label.substring(0,100);
                    found.putIfAbsent(component,new WebLinkRouting.Choice(component,label,true,frozen));
                }catch(RuntimeException vanished){/* Package changed during resolution. */}
            }
        }catch(RuntimeException unavailable){/* Empty list is safe. */}
        ArrayList<WebLinkRouting.Choice> items=new ArrayList<>(found.values());
        items.sort(java.util.Comparator.comparing(x->x.label,String.CASE_INSENSITIVE_ORDER));
        return items;
    }

    static WebLinkRouting.Choice find(Context c,URI uri,ComponentName component){
        for(WebLinkRouting.Choice x:choices(c,uri,component.getPackageName()))
            if(component.equals(x.component))return x;
        return null;
    }

    static boolean openWindow(Context c,URI uri,Intent source,ComponentName component,android.os.Bundle options){
        WebLinkRouting.Choice live=find(c,uri,component);
        if(live==null||live.frozen)return false;
        try{
            c.startActivity(request(uri,source).setComponent(live.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    |Intent.FLAG_ACTIVITY_NEW_DOCUMENT|Intent.FLAG_ACTIVITY_MULTIPLE_TASK),options);
            return true;
        }catch(RuntimeException unavailable){return false;}
    }
    static boolean open(Context c,URI uri,Intent source,ComponentName component){
        WebLinkRouting.Choice live=find(c,uri,component);
        if(live==null||live.frozen)return false;
        try{
            c.startActivity(request(uri,source).setComponent(live.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        }catch(RuntimeException unavailable){return false;}
    }
}
