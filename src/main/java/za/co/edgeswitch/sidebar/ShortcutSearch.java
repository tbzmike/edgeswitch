package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ShortcutInfo;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.os.Process;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ShortcutSearch {
    private static final String ANDROID="http://schemas.android.com/apk/res/android";
    private static final String METADATA="android.app.shortcuts";
    private ShortcutSearch() {}

    static List<SearchAction> collect(Context c,Map<ActivityInfo,String> launchers) {
        Map<String,SearchAction> result=new LinkedHashMap<>();
        Map<String,String> owners=new LinkedHashMap<>();
        for(Map.Entry<ActivityInfo,String> entry:launchers.entrySet()) {
            if(Thread.currentThread().isInterrupted()) break;
            ActivityInfo a=entry.getKey();
            owners.put(a.packageName,entry.getValue());
            try {
                boolean frozen=AppLaunch.isDisabled(c.getPackageManager(),a.applicationInfo);
                readStatic(c,a,entry.getValue(),result,frozen);
            }
            catch(Exception ignored) { /* Malformed or stale shortcut metadata is app-specific. */ }
        }
        LauncherApps api=c.getSystemService(LauncherApps.class);
        if (api!=null && !Thread.currentThread().isInterrupted()) {
            try {
                if(api.hasShortcutHostPermission()) {
                    LauncherApps.ShortcutQuery query=new LauncherApps.ShortcutQuery().setQueryFlags(
                            LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST|LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
                                    |LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
                    List<ShortcutInfo> entries=api.getShortcuts(query,Process.myUserHandle());
                    if(entries!=null) for(ShortcutInfo s:entries) {
                        String owner=owners.get(s.getPackage());
                        if(!s.isEnabled()||s.getShortLabel()==null||c.getPackageName().equals(s.getPackage())) continue;
                        if(owner==null) owner=SavedShortcuts.owner(c,s.getPackage(),owners);
                        String key=key(s.getPackage(),s.getId());
                        result.putIfAbsent(key,SearchAction.hosted(key,s.getShortLabel().toString(),owner,s.getPackage(),
                                s.getId(),Process.myUserHandle()));
                    }
                }
            }catch(RuntimeException ignored) { /* Launcher role can change mid-query. */ }
        }
        if(!Thread.currentThread().isInterrupted()) {
            SavedShortcuts.remember(c,result);
            for(SearchAction saved:SavedShortcuts.actions(c,owners)) result.putIfAbsent(saved.key,saved);
        }
        return new ArrayList<>(result.values());
    }

    private static void readStatic(Context c,ActivityInfo a,String owner,Map<String,SearchAction> result,boolean frozen) throws Exception {
        if(a.metaData==null||!a.metaData.containsKey(METADATA)) return;
        PackageManager pm=c.getPackageManager();
        try(XmlResourceParser p=a.loadXmlMetaData(pm,METADATA)) {
            if(p==null) return;
            Resources resources=pm.getResourcesForApplication(a.applicationInfo);
            for(int event=p.next();event!=XmlPullParser.END_DOCUMENT;event=p.next()) {
                if(event!=XmlPullParser.START_TAG||p.getDepth()!=2||!"shortcut".equals(p.getName())) continue;
                String id=p.getAttributeValue(ANDROID,"shortcutId");
                int labelId=p.getAttributeResourceValue(ANDROID,"shortcutShortLabel",0);
                boolean enabled=p.getAttributeBooleanValue(ANDROID,"enabled",true);
                Intent candidate=null;
                int intents=0;
                while((event=p.next())!=XmlPullParser.END_DOCUMENT) {
                    if(event==XmlPullParser.END_TAG && p.getDepth()==2) break;
                    if(event==XmlPullParser.START_TAG && p.getDepth()==3 && "intent".equals(p.getName())) {
                        candidate=Intent.parseIntent(resources,p,Xml.asAttributeSet(p));
                        intents++;
                    }
                }
                if (!enabled||id==null||id.isEmpty()||labelId==0||intents!=1||candidate==null) continue;
                // Without host permission only surface single-intent shortcuts that the publisher
                // explicitly routes back to an externally accessible activity in its own package.
                if(candidate.getComponent()!=null && !a.packageName.equals(candidate.getComponent().getPackageName())) continue;
                if(candidate.getPackage()!=null && !a.packageName.equals(candidate.getPackage())) continue;
                candidate.setPackage(a.packageName).setFlags(0).setClipData(null);
                String key=key(a.packageName,id);
                if(candidate.getSelector()!=null||(frozen?!potentialRoute(c,candidate):SearchAction.resolve(c,candidate,null)==null)) continue;
                String label=resources.getText(labelId).toString().trim();
                if(!label.isEmpty()) result.putIfAbsent(key,!frozen?
                        SearchAction.shortcut(key,label,owner,a.packageName,id,candidate):
                        SearchAction.saved(key,label,owner,a.packageName,id,Process.myUserHandle()));
            }
        }
    }

    // For frozen publishers, confirm the published target without waking the app.
    // The normal launch path re-resolves again after thawing.
    private static boolean potentialRoute(Context c,Intent intent) {
        PackageManager pm=c.getPackageManager();
        ComponentName component=intent.getComponent();
        if(component!=null) {
            try { return externallyAvailable(c,pm.getActivityInfo(component,AppLaunch.MATCH_INACTIVE)); }
            catch(PackageManager.NameNotFoundException absent) { return false; }
        }
        for(ResolveInfo match:pm.queryIntentActivities(intent,AppLaunch.MATCH_INACTIVE|PackageManager.MATCH_DEFAULT_ONLY))
            if(externallyAvailable(c,match.activityInfo)) return true;
        return false;
    }

    private static boolean externallyAvailable(Context c,ActivityInfo info) {
        return info!=null&&info.exported&&info.applicationInfo!=null
                && (info.permission==null||c.checkSelfPermission(info.permission)==PackageManager.PERMISSION_GRANTED)
                && AppLaunch.isLauncherComponentEnabled(c.getPackageManager(),info);
    }

    /** Explicit, package-only menu lookup; never indexes the rest of the phone. */
    static List<SearchAction> forApp(Context context,String pkg,String owner) {
        Map<String,SearchAction> result=new LinkedHashMap<>();
        PackageManager pm=context.getPackageManager();
        Intent main=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg);
        boolean frozen=SearchAction.frozen(context,pkg);
        for(ResolveInfo match:pm.queryIntentActivities(main,AppLaunch.MATCH_INACTIVE|PackageManager.GET_META_DATA)) {
            if(Thread.currentThread().isInterrupted()) return new ArrayList<>();
            if(match.activityInfo==null||!match.activityInfo.exported) continue;
            try { readStatic(context,match.activityInfo,owner,result,frozen); }
            catch(Exception ignored) { /* Unavailable publisher metadata. */ }
        }
        try {
            LauncherApps api=context.getSystemService(LauncherApps.class);
            if(!frozen && api!=null && api.hasShortcutHostPermission()) {
                LauncherApps.ShortcutQuery query=new LauncherApps.ShortcutQuery().setPackage(pkg)
                        .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST|LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC);
                List<ShortcutInfo> found=api.getShortcuts(query,Process.myUserHandle());
                if(found!=null) for(ShortcutInfo shortcut:found) if(shortcut.isEnabled()
                        && pkg.equals(shortcut.getPackage()) && shortcut.getShortLabel()!=null) {
                    String id=shortcut.getId();
                    String key=key(pkg,id);
                    result.putIfAbsent(key,SearchAction.hosted(key,shortcut.getShortLabel().toString(),
                            owner,pkg,id,Process.myUserHandle()));
                }
            }
        } catch(RuntimeException unavailable) { /* EdgeSwitch may not be the current launcher. */ }
        return new ArrayList<>(result.values());
    }

    static void refreshProtected(Context c) {
        SidebarService.buildCatalog(c);
    }

    static Intent staticIntent(Context c,String pkg,String id) {
        List<ResolveInfo> launcher=c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg),PackageManager.GET_META_DATA);
        Map<String,SearchAction> actions=new LinkedHashMap<>();
        for(ResolveInfo match:launcher) {
            if(match.activityInfo==null||!match.activityInfo.exported) continue;
            try {readStatic(c,match.activityInfo,pkg,actions,false);} catch(Exception ignored) {}
        }
        SearchAction exact=actions.get(key(pkg,id));
        return exact==null?null:exact.publicIntent();
    }

    static String key(String pkg,String id) { return "shortcut:"+pkg+":"+id; }
}
