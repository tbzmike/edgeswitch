package za.co.edgeswitch.sidebar;

public final class SiteRoutePolicyTest {
    public static void main(String[] args){
        String key=SiteRoutePolicy.origin(" https://Store.EdgeSwitch.example/product/1?token=secret#fragment ");
        check("website:https://store.edgeswitch.example".equals(key),"Keep origin only");
        check(!key.equals(SiteRoutePolicy.origin("http://store.edgeswitch.example/product")),"Scheme isolation");
        check(!key.equals(SiteRoutePolicy.origin("https://store.edgeswitch.example:8443/product")),"Port isolation");
        check(!key.equals(SiteRoutePolicy.origin("https://www.store.edgeswitch.example/product")),"Subdomain isolation");
        check(SiteRoutePolicy.origin("mailto:sample@example.com")==null,"No email");
        check(SiteRoutePolicy.origin("https://person:pass@store.edgeswitch.example/product")==null,"No embedded credentials");
        check(SiteRoutePolicy.effective(false,false,SiteRoutePolicy.Mode.ASK)==SiteRoutePolicy.Mode.DEFAULT,"Dormant when auto off");
        check(SiteRoutePolicy.effective(true,true,SiteRoutePolicy.Mode.BROWSER)==SiteRoutePolicy.Mode.DEFAULT,"No email changes");
        check(SiteRoutePolicy.effective(true,false,SiteRoutePolicy.Mode.BROWSER)==SiteRoutePolicy.Mode.BROWSER,"Apply browser override");
        check(SiteRoutePolicy.read("unsupported")==SiteRoutePolicy.Mode.DEFAULT,"Fail safely on unknown mode");
        System.out.println("PASS: exact site exception isolation, privacy, and scope");
    }
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
}
