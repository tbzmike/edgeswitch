package android.content.pm;
public final class ActivityInfo {
    public String packageName,name,permission;
    public boolean exported=true,enabled=true;
    public final ApplicationInfo applicationInfo=new ApplicationInfo();
}
