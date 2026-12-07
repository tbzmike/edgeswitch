package android.content.pm;
public final class ResolveInfo {
    public final ActivityInfo activityInfo;
    public final String label;
    public ServiceInfo serviceInfo;
    public ResolveInfo(ActivityInfo a,String l){activityInfo=a;label=l;}
    public CharSequence loadLabel(PackageManager pm){return label;}
}
