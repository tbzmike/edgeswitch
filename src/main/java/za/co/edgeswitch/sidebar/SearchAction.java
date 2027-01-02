package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.UserHandle;

/** A shortcut with a public, revalidated launch path, not an arbitrary activity listing. */
final class SearchAction {
    final String key, label, owner, detail;
    final String packageName;
    private final Intent intent;
    private final String shortcutId;
    private final UserHandle user;
    private final String exactMime;
    final boolean contact;
    final boolean savedPin;
    final boolean appFeature;
    private final String featureLabelKey,featureOwnerKey,featurePackageKey;
    String publisherSource="";
    private android.net.Uri contactPhoto;
    private int declaredIcon;
    private String publisherIcon="";
    SearchAction withContactPhoto(android.net.Uri lookup){contactPhoto=lookup;return this;}
    SearchAction withDeclaredIcon(int icon){declaredIcon=icon;return this;}
    android.net.Uri contactPhoto(){return contactPhoto;}
    int declaredIcon(){return declaredIcon;}
    SearchAction withPublisherIcon(String icon){publisherIcon=PulseLinks.validIcon(icon)?icon:"";return this;}
    String publisherIcon(){return publisherIcon;}

    private SearchAction(String key,String label,String owner,String detail,String packageName,
                         Intent intent,String shortcutId,UserHandle user,String exactMime,boolean contact,boolean savedPin) {
        this.key=key; this.label=label; this.owner=owner; this.detail=detail; this.packageName=packageName;
        this.intent=intent; this.shortcutId=shortcutId; this.user=user; this.exactMime=exactMime; this.contact=contact; this.savedPin=savedPin;
        this.appFeature=key.startsWith(AppFeaturePolicy.PREFIX);
        if(appFeature){
            String suffix=" · "+owner;
            featureLabelKey=SearchRank.key(label.endsWith(suffix)?label.substring(0,label.length()-suffix.length()):label);
            featureOwnerKey=SearchRank.key(owner);
            featurePackageKey=SearchRank.key(packageName);
        }else featureLabelKey=featureOwnerKey=featurePackageKey="";
    }

    static SearchAction shellPreset(Context c,LocalShellPresets.Preset p){
        return new SearchAction(p.key(),p.title+" · ADB", "ADB Shell",p.explanation,c.getPackageName(),
                LocalShellActivity.presetIntent(c,p.key()),null,null,null,false,false);
    }
    boolean shellPreset(){return key.startsWith(LocalShellPresets.PREFIX);}
    int presetRank(SearchRank.Query query){
        LocalShellPresets.Preset p=LocalShellPresets.byKey(key);
        if(p==null||query.key.length()<2)return SearchRank.NO_MATCH;
        // Exact human name/command matches outrank generic explanation matches.
        int name=query.score(p.titleKey,"");
        int command=query.score(p.commandKey,"");
        int explicit=query.score(p.scopeKey,"");
        int description=query.score(p.descriptionKey,"");
        if(description>SearchRank.LAST_LITERAL)description=SearchRank.NO_MATCH;
        return Math.min(Math.min(name,command),Math.min(SearchRank.demote(explicit,1),SearchRank.demote(description,3)));
    }
    static SearchAction freezer(Context c,FreezerBulkAction action){
        String detail=action==FreezerBulkAction.UNDO?"Restore last manual batch · EdgeSwitch Freezer"
                :"Selected apps only · EdgeSwitch Freezer";
        return new SearchAction(action.key(),action.label,"EdgeSwitch Freezer",detail,
                c.getPackageName(),AutoFreezeActivity.bulkIntent(c,action),null,null,null,false,false);
    }
    FreezerBulkAction bulkAction(){
        FreezerBulkAction action=intent==null?null:FreezerBulkAction.fromAction(intent.getAction());
        return action!=null&&key.equals(action.key())?action:null;
    }

    static SearchAction shortcut(String key,String label,String owner,String pkg,String id,Intent intent) {
        SearchAction a=new SearchAction(key,label,owner,"App shortcut · "+owner,pkg,intent,id,null,null,false,false);
        a.publisherSource="public";return a;
    }

    static SearchAction hosted(String key,String label,String owner,String pkg,String id,UserHandle user) {
        SearchAction a=new SearchAction(key,label,owner,"App shortcut · "+owner,pkg,null,id,user,null,false,false);
        a.publisherSource="host";return a;
    }

    static SearchAction bridge(String key,String label,String owner,String pkg,String id,UserHandle user) {
        SearchAction a=hosted(key,label,owner,pkg,id,user);a.publisherSource="bridge";return a;
    }

    static SearchAction saved(String key,String label,String owner,String pkg,String id,UserHandle user) {
        return new SearchAction(key,label,owner,"Saved shortcut · "+owner,pkg,null,id,user,null,false,true);
    }

    static SearchAction feature(String key,String label,String owner,String pkg,Intent intent) {
        return new SearchAction(key,label+" · "+owner,owner,
                AppFeaturePolicy.title(intent.getAction())+" · "+owner,pkg,intent,null,null,null,false,false);
    }

    int featureRank(String query) {
        return featureRank(SearchRank.query(query));
    }

    int featureRank(SearchRank.Query query) {
        return AppFeaturePolicy.rank(query,featureLabelKey,intent.getAction(),featureOwnerKey,featurePackageKey);
    }

    static SearchAction contact(String key,String label,String action,String owner,String pkg,Intent intent,String mime) {
        String title=owner.isEmpty()?label:label+" · "+owner;
        return new SearchAction(key,title,owner,action,pkg,intent,null,null,mime,true,false);
    }

    static boolean accessible(Context c,ActivityInfo a) {
        if(a==null || !a.exported || a.applicationInfo==null) return false;
        PackageManager pm=c.getPackageManager();
        return (a.permission==null || c.checkSelfPermission(a.permission)==PackageManager.PERMISSION_GRANTED)
                && AppLaunch.isLauncherComponentEnabled(pm,a) && !AppLaunch.isDisabled(pm,a.applicationInfo);
    }

    private static boolean exactType(IntentFilter filter,String mime) {
        if (filter==null) return false;
        for (int i=0;i<filter.countDataTypes();i++) if (mime.equals(filter.getDataType(i))) return true;
        return false;
    }

    static ActivityInfo resolve(Context c,Intent intent,String exactMime) {
        PackageManager pm=c.getPackageManager();
        try {
            ComponentName explicit=intent.getComponent();
            if(explicit!=null && exactMime==null) {
                ActivityInfo a=pm.getActivityInfo(explicit,0);
                return accessible(c,a)?a:null;
            }
            for(ResolveInfo item:pm.queryIntentActivities(intent,
                    PackageManager.MATCH_DEFAULT_ONLY|PackageManager.GET_RESOLVED_FILTER)) {
                if((exactMime==null||exactType(item.filter,exactMime))&&accessible(c,item.activityInfo)) return item.activityInfo;
            }
        }catch(PackageManager.NameNotFoundException|IllegalArgumentException|SecurityException ignored) { }
        return null;
    }

    /** Resolve an exact default; never pick a random handler for an Android chooser. */
    static Intent explicitForWindow(Context c,Intent request,String fixedPackage,String mime) {
        try {
            ActivityInfo target=resolve(c,request,mime);
            if(target==null) return null;
            if(request.getComponent()==null&&fixedPackage==null) {
                PackageManager pm=c.getPackageManager();
                ResolveInfo pref=pm.resolveActivity(request,PackageManager.MATCH_DEFAULT_ONLY);
                if(pref==null||!accessible(c,pref.activityInfo)) return null;
                ComponentName preferred=new ComponentName(pref.activityInfo.packageName,pref.activityInfo.name);
                boolean real=false;
                for(ResolveInfo match:pm.queryIntentActivities(request,PackageManager.MATCH_DEFAULT_ONLY)) {
                    ActivityInfo a=match.activityInfo;
                    if(a!=null&&preferred.equals(new ComponentName(a.packageName,a.name))) { real=true; break; }
                }
                if(!real) return null;
                target=pref.activityInfo;
            }
            if(fixedPackage!=null&&!fixedPackage.equals(target.packageName)) return null;
            return new Intent(request).setComponent(new ComponentName(target.packageName,target.name))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        } catch(RuntimeException unavailable) { return null; }
    }

    static boolean frozen(Context c,String pkg) {
        if(pkg==null) return false;
        if(DhizukuFreezer.owns(c,pkg))return true;
        try {
            PackageManager pm=c.getPackageManager();
            return AppLaunch.isDisabled(pm,pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE));
        } catch(PackageManager.NameNotFoundException|RuntimeException unavailable) { return false; }
    }

    String shortcutId() { return shortcutId; }
    Intent publicIntent() { return intent==null?null:new Intent(intent); }
    boolean isHosted() { return intent==null; }

    private Intent route(Context c) {
        if(appFeature)return AppFeatureSearch.revalidate(c,intent);
        // Always resolve the exact ID again from current publisher metadata.
        if(shortcutId!=null)return ShortcutSearch.staticIntent(c,packageName,shortcutId);
        return intent;
    }

    Intent windowIntent(Context c) {
        if(bulkAction()!=null||shellPreset())return null;
        Intent route=route(c);
        return route==null?null:explicitForWindow(c,route,packageName,exactMime);
    }

    boolean open(Context c) {
        if(shellPreset()){
            LocalShellPresets.Preset p=LocalShellPresets.byKey(key);
            if(p==null)return false;
            c.startActivity(LocalShellActivity.presetIntent(c,p.key()));
            return true;
        }
        if(shortcutId!=null&&frozen(c,packageName))return false;
        if(intent==null&&!PulseLinks.publishedId(packageName,shortcutId)) {
            LauncherApps apps=c.getSystemService(LauncherApps.class);
            try {
                if(apps!=null&&shortcutId!=null&&user!=null&&(savedPin||apps.hasShortcutHostPermission())) {
                    // Android independently checks the current host permission or owned pin.
                    apps.startShortcut(packageName,shortcutId,null,null,user);
                    return true;
                }
            } catch (android.content.ActivityNotFoundException|SecurityException|IllegalStateException unavailable) { }
        }
        // Android can drop the pin when the publisher was disabled. Look up only
        // the same publisher and ID in fresh manifest metadata, even for a pin
        // originally saved through Add to Home. No fallback to an app icon.
        Intent route=route(c);
        if(route==null) return false;
        ActivityInfo target=resolve(c,route,exactMime);
        if(target==null) return false;
        Intent open=new Intent(route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        // Reusing an existing task can otherwise just foreground its last remote.
        // Only the validated publisher route receives a fresh exact intent.
        if(PulseLinks.publishedId(packageName,shortcutId))
            open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (packageName!=null) open.setComponent(new ComponentName(target.packageName,target.name));
        c.startActivity(open);
        return true;
    }
}
