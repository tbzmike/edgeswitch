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
import android.os.CancellationSignal;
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

    static List<SearchAction> collect(Context c,Map<ActivityInfo,String> launchers,CancellationSignal cancel,boolean full) {
        Map<String,SearchAction> result=new LinkedHashMap<>();
        Map<String,String> owners=new LinkedHashMap<>();
        for(Map.Entry<ActivityInfo,String> entry:launchers.entrySet()) {
            cancel.throwIfCanceled();
            if(Thread.currentThread().isInterrupted()) break;
            ActivityInfo a=entry.getKey();
            owners.put(a.packageName,entry.getValue());
            try {
                boolean frozen=AppLaunch.isDisabled(c.getPackageManager(),a.applicationInfo);
                readStatic(c,a,entry.getValue(),result,frozen);
            }
            catch(Exception ignored) { /* Malformed or stale shortcut metadata is app-specific. */ }
        }
        cancel.throwIfCanceled();
        List<ShortcutInfo> platform=published(c,null);
        addPublished(c,platform,owners,result);
        if(full&&platform.isEmpty())addAuthorized(c,null,owners,result);
        cancel.throwIfCanceled();
        if(!Thread.currentThread().isInterrupted()) {
            SavedShortcuts.rememberDurable(c,result);
            SavedShortcuts.retainPublished(c,platform,cancel);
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
                        SearchAction.hosted(key,label,owner,a.packageName,id,Process.myUserHandle()));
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
        return forApp(context,pkg,owner,true);
    }
    private static List<SearchAction> forApp(Context context,String pkg,String owner,boolean privileged) {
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
        List<ShortcutInfo> platform=frozen?java.util.Collections.emptyList():published(context,pkg);
        addPublished(context,platform,java.util.Collections.singletonMap(pkg,owner),result);
        if(privileged&&!frozen&&platform.isEmpty())
            addAuthorized(context,pkg,java.util.Collections.singletonMap(pkg,owner),result);
        if(!Thread.currentThread().isInterrupted()&&!result.isEmpty()) {
            SavedShortcuts.rememberDurable(context,result);
            SavedShortcuts.retainPublished(context,platform,new CancellationSignal());
        }
        return new ArrayList<>(result.values());
    }

    /** Manual freeze captures the publisher while it is still visible to Android. */
    static void beforeManualFreeze(Context c,String pkg) {
        if(Thread.currentThread().isInterrupted())return;
        forApp(c,pkg,SavedShortcuts.owner(c,pkg,java.util.Collections.emptyMap()),false);
    }

    private static List<ShortcutInfo> published(Context c,String pkg) {
        if(Thread.currentThread().isInterrupted())return java.util.Collections.emptyList();
        LauncherApps api=c.getSystemService(LauncherApps.class);
        try {
            if(api!=null&&api.hasShortcutHostPermission()) {
                LauncherApps.ShortcutQuery q=new LauncherApps.ShortcutQuery().setQueryFlags(
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST|LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
                        |LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
                if(pkg!=null)q.setPackage(pkg);
                List<ShortcutInfo> rows=api.getShortcuts(q,Process.myUserHandle());
                if(rows!=null)return rows;
            }
        }catch(RuntimeException unavailable){/* Another launcher may be active. */}
        return java.util.Collections.emptyList();
    }

    private static void addPublished(Context c,List<ShortcutInfo> rows,Map<String,String> owners,
                                     Map<String,SearchAction> actions) {
        Map<String,String> labels=new LinkedHashMap<>(owners);
        for(ShortcutInfo row:rows) {
            if(Thread.currentThread().isInterrupted())return;
            SavedShortcuts.Item item=SavedShortcuts.indexed(row);
            if(item==null||c.getPackageName().equals(item.pkg))continue;
            String owner=labels.computeIfAbsent(item.pkg,pkg->SavedShortcuts.owner(c,pkg,owners));
            // Prefer Android's exact ID, including multi-intent and private
            // targets that the publisher assigned to that shortcut.
            actions.put(item.key,SearchAction.hosted(item.key,item.label,owner,item.pkg,item.id,Process.myUserHandle()));
        }
    }

    // A single, bounded background lookup on explicit full refresh or app
    // shortcut menu. It uses only already-authorized Shizuku, not the Home role.
    private static void addAuthorized(Context c,String pkg,Map<String,String> owners,Map<String,SearchAction> actions){
        if(android.os.Looper.myLooper()==android.os.Looper.getMainLooper()
                ||Thread.currentThread().isInterrupted()||!ShizukuEnable.allowed())return;
        try(ShizukuRecents access=new ShizukuRecents(c,"publisher_index")){
            String[] rows=access.listPublisherShortcuts(pkg,2200);
            if(rows==null||rows.length%3!=0||rows.length>12288)return;
            Map<String,String> labels=new LinkedHashMap<>(owners);
            for(int i=0;i<rows.length;i+=3){
                if(Thread.currentThread().isInterrupted())return;
                String publisher=rows[i],id=rows[i+1],name=rows[i+2];
                if(!PlatformPublisherShortcuts.valid(publisher,id)||name==null||name.trim().isEmpty())continue;
                String owner=labels.computeIfAbsent(publisher,k->SavedShortcuts.owner(c,k,owners));
                String key=key(publisher,id);
                actions.putIfAbsent(key,SearchAction.hosted(key,name,owner,publisher,id,Process.myUserHandle()));
            }
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
        catch(RuntimeException unavailable){}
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
