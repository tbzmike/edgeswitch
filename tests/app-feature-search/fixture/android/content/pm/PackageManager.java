package android.content.pm;
public final class PackageManager {
    public static final int MATCH_DEFAULT_ONLY=1,PERMISSION_GRANTED=0;
    public final java.util.Map<String,java.util.List<ResolveInfo>> byAction=new java.util.HashMap<>();
    public final java.util.Map<String,ActivityInfo> exact=new java.util.HashMap<>();
    public static final class NameNotFoundException extends Exception {}
    public ActivityInfo getActivityInfo(android.content.ComponentName key,int flags)throws NameNotFoundException {
        ActivityInfo a=exact.get(key.flattenToString());
        if(a==null||((flags&2)==0&&!a.applicationInfo.enabled))throw new NameNotFoundException();
        return a;
    }
    public int queries;
    public java.util.List<ResolveInfo> queryIntentActivities(android.content.Intent i,int flags){
        queries++;
        java.util.List<ResolveInfo> found=new java.util.ArrayList<>();
        for(ResolveInfo row:byAction.getOrDefault(i.getAction(), java.util.Collections.emptyList())){
            if(i.getPackage()!=null&&!i.getPackage().equals(row.activityInfo.packageName))continue;
            if((flags & 2)==0&&!row.activityInfo.applicationInfo.enabled)continue;
            found.add(row);
        }
        return found;
    }
    public CharSequence getApplicationLabel(ApplicationInfo a){return a.label;}
}
