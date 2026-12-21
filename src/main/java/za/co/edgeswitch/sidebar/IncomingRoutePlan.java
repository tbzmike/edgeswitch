package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/** One side-effect-free choice policy used by both real incoming links and the settings tester. */
final class IncomingRoutePlan {
    enum Reason { REMEMBERED_SITE, APPROVED_SITE, REMEMBERED_BROWSER, SITE_BROWSER, ASK, NO_HANDLER }
    final List<WebLinkRouting.Choice> apps=new ArrayList<>(),browsers=new ArrayList<>();
    final ComponentName savedApp,savedBrowser;
    final WebLinkRouting.Choice preferred,fallback,automatic;
    final boolean autoSite,requireApproval;
    final Reason reason;
    final SiteRoutePolicy.Mode siteMode;

    private IncomingRoutePlan(Context c,URI uri,List<WebLinkRouting.Choice> items,boolean mail,boolean auto,boolean oneOff,boolean scannerAuto){
        siteMode=oneOff?SiteRoutePolicy.Mode.DEFAULT:SiteRoutePolicy.effective(RoutePrefs.autoSite(c),mail,mail?null:SiteRouteSettings.get(c,uri));
        for(WebLinkRouting.Choice item:items){
            if(item.website){if(siteMode!=SiteRoutePolicy.Mode.BROWSER)apps.add(item);}
            else if(!mail)browsers.add(item);
        }
        autoSite=auto&&!mail&&RoutePrefs.autoSite(c);
        boolean canAuto=scannerAuto||auto&&(RoutePrefs.direct(c)||autoSite);
        String site=mail?RoutePrefs.COMPOSE:RouteInput.webKey(uri);
        savedApp=oneOff?null:RoutePrefs.get(c,site);
        savedBrowser=oneOff||mail?null:RoutePrefs.get(c,RoutePrefs.FALLBACK);
        preferred=RoutePrefs.match(savedApp,apps);
        fallback=RoutePrefs.match(savedBrowser,browsers);
        if(preferred!=null&&apps.remove(preferred))apps.add(0,preferred);
        if(fallback!=null&&browsers.remove(fallback))browsers.add(0,fallback);

        WebLinkRouting.Choice selected=null;
        Reason selectedReason=apps.isEmpty()&&browsers.isEmpty()?Reason.NO_HANDLER:Reason.ASK;
        if(siteMode==SiteRoutePolicy.Mode.ASK){
            // Explicitly show the picker, even when an app is remembered.
        }else if(siteMode==SiteRoutePolicy.Mode.BROWSER){
            if((auto||scannerAuto)&&fallback!=null){selected=fallback;selectedReason=Reason.SITE_BROWSER;}
        }else if(canAuto&&preferred!=null){selected=preferred;selectedReason=Reason.REMEMBERED_SITE;}
        else if(autoSite){
            selected=WebLinkRouting.automaticSite(c,uri,apps);
            if(selected!=null)selectedReason=Reason.APPROVED_SITE;
        }
        if(siteMode==SiteRoutePolicy.Mode.DEFAULT&&canAuto&&selected==null&&!mail&&apps.isEmpty()&&fallback!=null){
            selected=fallback;selectedReason=Reason.REMEMBERED_BROWSER;
        }
        if(scannerAuto&&selected==null&&siteMode!=SiteRoutePolicy.Mode.ASK){
            selected=fallback;
            if(selected==null)selected=browserFor(WebSearch.browserDefault(c));
            if(selected==null)selected=browserFor(RoutePrefs.lastBrowser(c));
            if(selected==null)selected=browserFor(RoutePrefs.previousBrowser(c));
            if(selected!=null)selectedReason=Reason.REMEMBERED_BROWSER;
        }
        automatic=selected;
        reason=selectedReason;
        requireApproval=reason==Reason.APPROVED_SITE;
    }

    static IncomingRoutePlan read(Context c,URI uri,List<WebLinkRouting.Choice> choices,boolean mail,boolean auto){
        return read(c,uri,choices,mail,auto,false);
    }

    static IncomingRoutePlan read(Context c,URI uri,List<WebLinkRouting.Choice> choices,boolean mail,boolean auto,boolean oneOff){
        return new IncomingRoutePlan(c,uri,choices,mail,auto,oneOff,false);
    }

    static IncomingRoutePlan automaticScan(Context c,URI uri,List<WebLinkRouting.Choice> choices){
        return new IncomingRoutePlan(c,uri,choices,false,true,false,true);
    }

    private WebLinkRouting.Choice browserFor(String pkg){
        if(pkg!=null)for(WebLinkRouting.Choice candidate:browsers)
            if(pkg.equals(candidate.component.getPackageName()))return candidate;
        return null;
    }
}
