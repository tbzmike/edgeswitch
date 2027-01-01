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
        PulseLinks.add(c,owners.get(PulseLinks.PKG),result,cancel);
        List<ShortcutInfo> platform=published(c,null);
        addPublished(c,platform,owners,result);
        // Shell metadata alone does not confer permission to launch a private shortcut.
        cancel.throwIfCanceled();
        if(!Thread.currentThread().isInterrupted()) {
            result=clean(c,result);
            SavedShortcuts.rememberDurable(c,result);
            SavedShortcuts.retainPublished(c,platform,cancel);
            for(SearchAction saved:SavedShortcuts.actions(c,owners)) result.putIfAbsent(saved.key,saved);
            result=clean(c,result);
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
                int iconId=p.getAttributeResourceValue(ANDROID,"icon",0);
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
                if(!label.isEmpty())
                    result.putIfAbsent(key,SearchAction.shortcut(key,label,owner,a.packageName,id,candidate).withDeclaredIcon(iconId));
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
        if(PulseLinks.PKG.equals(pkg))PulseLinks.add(context,owner,result,new CancellationSignal());
        List<ShortcutInfo> platform=frozen?java.util.Collections.emptyList():published(context,pkg);
        addPublished(context,platform,java.util.Collections.singletonMap(pkg,owner),result);
        result=clean(context,result);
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
            if(item==null||c.getPackageName().equals(item.pkg)||!row.isDynamic()&&!row.isDeclaredInManifest())continue;
            if(PulseLinks.publishedId(item.pkg,item.id))continue;
            String owner=labels.computeIfAbsent(item.pkg,pkg->SavedShortcuts.owner(c,pkg,owners));
            // Prefer Android's exact ID, including multi-intent and private
            // targets that the publisher assigned to that shortcut.
            if(!ShortcutMenuPolicy.sameName(item.label,owner))
                actions.putIfAbsent(item.key,SearchAction.hosted(item.key,item.label,owner,item.pkg,item.id,Process.myUserHandle()));
        }
    }

    /** Merge exact identities first, then one unambiguous display label per publisher.
     * Explicit user-created pins remain separate and are never deleted as aliases. */
    static Map<String,SearchAction> clean(Context c,Map<String,SearchAction> source){
        Map<String,SearchAction> output=new LinkedHashMap<>();
        java.util.Set<String> labels=new java.util.HashSet<>(),routes=new java.util.HashSet<>();
        for(SearchAction a:source.values()){
            if(a.savedPin){output.putIfAbsent(a.key,a);continue;}
            if(a.shortcutId()==null||(!PulseLinks.remote(a.packageName,a.shortcutId())&&ShortcutMenuPolicy.sameName(a.label,a.owner))
                    ||SavedShortcuts.suppressed(c,a))continue;
            String label=ShortcutMenuPolicy.group(a.packageName,a.label);
            if(labels.contains(label)&&!PulseLinks.remote(a.packageName,a.shortcutId()))continue;
            Intent route=a.publicIntent();
            if(route!=null){
                String identity=a.packageName+":"+route.toUri(Intent.URI_INTENT_SCHEME);
                if(!routes.add(identity))continue;
            }
            labels.add(label);output.put(a.key,a);
        }
        return output;
    }

    static void refreshProtected(Context c) {
        SidebarService.buildCatalog(c);
    }

    static Intent staticIntent(Context c,String pkg,String id) {
        SearchAction exact=staticAction(c,pkg,id,false);
        return exact==null?null:exact.publicIntent();
    }

    /** Explicit exact lookup also supports disabled publisher metadata.
     * No Home, shell metadata or substitute activity is assumed. */
    static SearchAction staticAction(Context c,String pkg,String id,boolean inactive) {
        if(PulseLinks.publishedId(pkg,id)&&!inactive){
            SearchAction exact=PulseLinks.exact(c,SavedShortcuts.owner(c,pkg,java.util.Collections.emptyMap()),id);
            if(exact!=null||PulseLinks.remote(pkg,id))return exact;
        }
        List<ResolveInfo> launcher=c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg),PackageManager.GET_META_DATA
                        |(inactive?AppLaunch.MATCH_INACTIVE:0));
        Map<String,SearchAction> actions=new LinkedHashMap<>();
        String owner=SavedShortcuts.owner(c,pkg,java.util.Collections.emptyMap());
        for(ResolveInfo match:launcher) {
            if(match.activityInfo==null||!match.activityInfo.exported) continue;
            try {readStatic(c,match.activityInfo,owner,actions,inactive);} catch(Exception ignored) {}
        }
        return actions.get(key(pkg,id));
    }

    static String key(String pkg,String id) { return "shortcut:"+pkg+":"+id; }
}
