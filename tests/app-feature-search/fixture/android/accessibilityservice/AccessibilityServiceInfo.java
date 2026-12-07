package android.accessibilityservice;
public final class AccessibilityServiceInfo {
    private final android.content.pm.ResolveInfo route;
    private final String settings;
    public AccessibilityServiceInfo(android.content.pm.ResolveInfo r,String s){route=r;settings=s;}
    public android.content.pm.ResolveInfo getResolveInfo(){return route;}
    public String getSettingsActivityName(){return settings;}
}
