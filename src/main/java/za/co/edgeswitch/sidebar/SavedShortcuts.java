package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ShortcutInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Set;
import java.util.Collections;
import android.os.Process;
import android.os.CancellationSignal;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Local display records; Android retains and launches the real intents for pins owned by EdgeSwitch. */
final class SavedShortcuts {
    static final String PREF="user_captured_shortcuts";
    static final String FAILED="failed_publisher_shortcuts_v1";
    // Package update timestamp changes only with actual package updates/reinstalls,
    // never merely as a result of thaw, refresh, or process restart.
    private static long stamp(Context c,String pkg) {
        try {return c.getPackageManager().getPackageInfo(pkg,AppLaunch.MATCH_INACTIVE).lastUpdateTime;}
        catch(PackageManager.NameNotFoundException|RuntimeException absent){return -1;}
    }
    static boolean host(Context c) {
        try {
            LauncherApps api=c.getSystemService(LauncherApps.class);
            return api!=null&&api.hasShortcutHostPermission();
        }catch(RuntimeException unavailable){return false;}
    }
    private static String failureKey(String pkg,String label,String id) {
        return encode(pkg)+":"+encode(id)+":"+encode(ShortcutMenuPolicy.normalized(label));
    }
    private static long parseStamp(SharedPreferences prefs,String key) {
        try{return Long.parseLong(prefs.getString(key,"-2"));}
        catch(RuntimeException malformed){return -2;}
    }
    // Dedicated preference file: a lookup does not parse the entire index for
    // every row, and failed shortcuts do not reappear on automatic refresh.
    private static SharedPreferences failures(Context c){return c.getSharedPreferences(FAILED,Context.MODE_PRIVATE);}
    static boolean suppressed(Context c,SearchAction action) {
        if(action==null||action.shortcutId()==null)return false;
        SharedPreferences f=failures(c);
        String k=failureKey(action.packageName,action.label,action.shortcutId());
        String aliases=failureKey(action.packageName,action.label,"");
        long failure=action.savedPin?parseStamp(f,k):Math.max(parseStamp(f,k),parseStamp(f,aliases));
        if(failure==-2)return false;
        // A package update is a genuine source change; on next validated
        // discovery it may offer a working replacement. Freeze is not a change.
        long now=stamp(c,action.packageName);
        return now<0||failure==now;
    }
    /** A read-only search render uses a coherent snapshot. Empty failures need
     * no shortcut key encoding, and previous failures need at most one package
     * timestamp lookup per matching package, not per shortcut. */
    static final class Suppression {
        private final Context context;
        private final Map<String,?> failures;
        private final Map<String,Long> stamps=new HashMap<>();
        Suppression(Context context) {
            this.context=context;
            failures=SavedShortcuts.failures(context).getAll();
        }
        private long parsed(String key){
            Object raw=failures.get(key);
            try{return raw instanceof String?Long.parseLong((String)raw):-2;}
            catch(NumberFormatException malformed){return -2;}
        }
        boolean suppressed(SearchAction action){
            if(failures.isEmpty()||action==null||action.shortcutId()==null)return false;
            long failed=parsed(failureKey(action.packageName,action.label,action.shortcutId()));
            if(!action.savedPin)failed=Math.max(failed,parsed(failureKey(action.packageName,action.label,"")));
            if(failed==-2)return false;
            long current=stamps.computeIfAbsent(action.packageName,pkg->stamp(context,pkg));
            return current<0||failed==current;
        }
    }
    static synchronized void failed(Context c,SearchAction action) {
        if(action==null||action.shortcutId()==null||SearchAction.frozen(c,action.packageName))return;
        long version=stamp(c,action.packageName);
        SharedPreferences f=failures(c);
        SharedPreferences.Editor failures=f.edit().putString(
                failureKey(action.packageName,action.label,action.shortcutId()),Long.toString(version));
        if(!action.savedPin)failures.putString(failureKey(action.packageName,action.label,""),Long.toString(version));
        failures.commit();
        // Notify an already open panel to invalidate its cached rows.
        Ui.prefs(c).edit().putLong(FAILED,System.currentTimeMillis()).apply();
    }

    static synchronized void opened(Context c,SearchAction action){
        if(action==null||action.shortcutId()==null)return;
        SharedPreferences f=failures(c);
        String key=failureKey(action.packageName,action.label,action.shortcutId());
        String alias=failureKey(action.packageName,action.label,"");
        if(!f.contains(key)&&!f.contains(alias))return;
        SharedPreferences.Editor e=f.edit().remove(key);
        if(!action.savedPin)e.remove(alias);
        e.commit();
        Ui.prefs(c).edit().putLong(FAILED,System.currentTimeMillis()).apply();
    }

    static final int CAPTURE_LIMIT=100, INDEX_LIMIT=4096, PULSE_INDEX_LIMIT=4096;
    static final class Item {
        final String pkg,id,label,key;
        final boolean captured;
        String source="",icon="";
        long version=-1;
        boolean pulse(){return !captured&&"pulse-provider".equals(source)&&PulseLinks.publishedId(pkg,id);}
        Item(String pkg,String id,String label,boolean captured) {
            this.pkg=pkg;this.id=id;this.label=label;this.captured=captured;
            key=captured?"captured:"+encode(pkg)+":"+encode(id):ShortcutSearch.key(pkg,id);
        }
    }

    private static String encode(String value) {
        return Base64.encodeToString(value.getBytes(StandardCharsets.UTF_8),
                Base64.URL_SAFE|Base64.NO_PADDING|Base64.NO_WRAP);
    }

    static Item of(ShortcutInfo info) {
        return fromPlatform(info,true);
    }

    static Item indexed(ShortcutInfo info) {return fromPlatform(info,false);}

    private static Item fromPlatform(ShortcutInfo info,boolean captured) {
        if(info==null||!info.isEnabled()||info.getShortLabel()==null||
                !Process.myUserHandle().equals(info.getUserHandle())) return null;
        return checked(info.getPackage(),info.getId(),info.getShortLabel().toString(),captured);
    }

    private static Item checked(String pkg,String id,String label,boolean captured) {
        if(pkg==null||pkg.length()>255||!pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")||
                id==null||id.isEmpty()||id.length()>1024||id.matches("(?s).*[\\p{Cntrl}\\p{Zl}\\p{Zp}].*")||label==null) return null;
        label=label.replaceAll("[\\p{Cntrl}\\p{Zl}\\p{Zp}]", " ").trim();
        if(label.isEmpty()) return null;
        if(label.length()>160) label=label.substring(0,Character.isHighSurrogate(label.charAt(159))?159:160);
        return new Item(pkg,id,label,captured);
    }

    private static final class ReadIndex {
        final String data;
        final List<Item> rows;
        final Map<String,Item> keys=new HashMap<>();
        ReadIndex(String data,List<Item> rows){
            this.data=data;this.rows=rows;
            for(Item row:rows)keys.put(row.key,row);
        }
    }
    private static volatile ReadIndex readIndex;
    static void clearReadCache(){readIndex=null;}
    private static ReadIndex index(Context c){
        String data=Ui.prefs(c).getString(PREF,"[]");
        ReadIndex prior=readIndex;
        if(prior!=null&&prior.data.equals(data))return prior;
        ReadIndex fresh=new ReadIndex(data,parse(data));
        readIndex=fresh;
        return fresh;
    }
    static List<Item> list(Context c) {
        List<Item> copies=new ArrayList<>();
        for(Item row:index(c).rows){
            Item copy=new Item(row.pkg,row.id,row.label,row.captured);
            copy.version=row.version;copy.source=row.source;copy.icon=row.icon;
            copies.add(copy);
        }
        return copies;
    }
    private static List<Item> parse(String data) {
        List<Item> result=new ArrayList<>();
        try {
            JSONArray rows=new JSONArray(data);
            int capturedCount=0, indexCount=0, pulseCount=0;
            Set<String> seen=new HashSet<>();
            for(int i=0;i<rows.length()&&i<CAPTURE_LIMIT+INDEX_LIMIT+PULSE_INDEX_LIMIT;i++) {
                JSONObject row=rows.optJSONObject(i);
                if(row==null) continue;
                boolean captured=!"shortcut".equals(row.optString("type"));
                Item item=checked(row.optString("pkg"),row.optString("id"),row.optString("label"),captured);
                if(item!=null&&!captured){
                    item.source=row.optString("source","");
                    item.version=row.optLong("version",-1);
                    String icon=row.optString("icon","");
                    if(item.pulse()&&PulseLinks.validIcon(icon))item.icon=icon;
                }
                if(item!=null&&seen.add(item.key)&&(captured?capturedCount<CAPTURE_LIMIT:
                        item.pulse()?pulseCount<PULSE_INDEX_LIMIT:indexCount<INDEX_LIMIT)) {
                    result.add(item);
                    if(captured) capturedCount++; else if(item.pulse())pulseCount++;else indexCount++;
                }
            }
        } catch(org.json.JSONException ignored) {}
        return result;
    }

    static boolean canSave(Context c,Item add) {
        List<Item> rows=list(c);
        for(Item old:rows) if(old.key.equals(add.key)) return true;
        return rows.stream().filter(item->item.captured).count()<CAPTURE_LIMIT;
    }

    static synchronized boolean put(Context c,Item add) {
        List<Item> rows=list(c);
        int existing=-1;
        for(int i=0;i<rows.size();i++) if(rows.get(i).key.equals(add.key)) { existing=i;break; }
        if(existing<0) {
            if(rows.stream().filter(item->item.captured).count()>=CAPTURE_LIMIT) return false;
            rows.add(0,add);
        } else rows.set(existing,add);
        SharedPreferences prefs=Ui.prefs(c);
        List<String> pins=AppOrder.decode(prefs.getString("pins",""));
        if(!pins.contains(add.key)) pins.add(0,add.key);
        return prefs.edit().putString("pins",AppOrder.encode(pins)).putString(PREF,json(rows)).commit();
    }

    static synchronized void remove(Context c,Item remove) {
        List<Item> rows=list(c);
        rows.removeIf(item->item.key.equals(remove.key));
        SharedPreferences prefs=Ui.prefs(c);
        List<String> pins=AppOrder.decode(prefs.getString("pins",""));
        List<String> recent=AppOrder.decode(prefs.getString("recent",""));
        pins.remove(remove.key);
        recent.remove(remove.key);
        prefs.edit().putString("pins",AppOrder.encode(pins)).putString("recent",AppOrder.encode(recent))
                .putString(PREF,json(rows)).apply();
    }

    private static String json(List<Item> items) {
        JSONArray rows=new JSONArray();
        for(Item item:items) {
            JSONObject row=new JSONObject();
            try {
                row.put("pkg",item.pkg).put("id",item.id).put("label",item.label);
                if(!item.captured) row.put("type","shortcut").put("source",item.source).put("version",item.version);
                if(item.pulse()&&!item.icon.isEmpty())row.put("icon",item.icon);
            }
            catch(org.json.JSONException impossible) { throw new IllegalStateException(impossible); }
            rows.put(row);
        }
        return rows.toString();
    }

    private static Set<String> userPinnedKeys(Context c){
        Set<String> keys=new HashSet<>(AppOrder.decode(Ui.prefs(c).getString("pins","")));
        PinnedFolders groups=PinnedFolders.decode(Ui.prefs(c).getString(PinnedFolders.PREF,""));
        if(groups!=null)for(PinnedFolders.Folder group:groups.folders.values())keys.addAll(group.keys);
        return keys;
    }

    static Set<String> protectedKeys(Context c) {
        Set<String> keys=userPinnedKeys(c);
        keys.addAll(new Tags(c).snapshot().keySet());
        keys.addAll(FreezerShortcutActivity.protectedKeys(c));
        return keys;
    }

    /** Record stable identities, not untrusted or private serialized Intents. */
    static void remember(Context c,Map<String,SearchAction> visible) {
        remember(c,visible,false);
    }

    // Called off the UI thread during catalog scans and before manual freeze.
    // Finish the disk write before switching Home or disabling the publisher.
    static void rememberDurable(Context c,Map<String,SearchAction> visible) {
        remember(c,visible,true);
    }

    private static synchronized void remember(Context c,Map<String,SearchAction> visible,boolean durable) {
        Set<String> keys=protectedKeys(c);
        List<Item> rows=list(c);
        Map<String,Item> saved=new LinkedHashMap<>();
        // Keep prior records when Android hides a frozen app or this process loses Home access.
        // Captures, pins and tags take priority if an unusually large catalog reaches its limit.
        for(Item item:rows) if(item.captured||keys.contains(item.key)) saved.put(item.key,item);
        int count=(int)saved.values().stream().filter(item->!item.captured&&!item.pulse()).count();
        int pulseCount=(int)saved.values().stream().filter(Item::pulse).count();
        Map<String,Long> versions=new LinkedHashMap<>();
        boolean authorizedHost=host(c),authorizedBridge=NativeSplitRequest.compatible(c);
        for(SearchAction action:visible.values()) {
            if(!action.key.startsWith("shortcut:")||action.shortcutId()==null) continue;
            Item item=checked(action.packageName,action.shortcutId(),action.label,false);
            if(item==null||suppressed(c,action)) continue;
            item.source=action.publisherSource;
            if(item.pulse())item.icon=action.publisherIcon();
            item.version=versions.computeIfAbsent(item.pkg,pkg->stamp(c,pkg));
            // No promotion of old, metadata-only records into trusted records.
            if(item.version<0||item.source.isEmpty()
                    ||"host".equals(item.source)&&!authorizedHost
                    ||"bridge".equals(item.source)&&!authorizedBridge)continue;
            if(saved.containsKey(item.key)) saved.put(item.key,item);
            else if(item.pulse()&&pulseCount<PULSE_INDEX_LIMIT){saved.put(item.key,item);pulseCount++;}
            else if(!item.pulse()&&count<INDEX_LIMIT){saved.put(item.key,item);count++;}
        }
        for(Item item:rows) if(!item.captured&&!item.source.isEmpty()&&!saved.containsKey(item.key)){
            if(item.pulse()&&pulseCount<PULSE_INDEX_LIMIT){saved.put(item.key,item);pulseCount++;}
            else if(!item.pulse()&&count<INDEX_LIMIT){saved.put(item.key,item);count++;}
        }
        List<Item> ordered=new ArrayList<>();
        for(Item item:rows) {
            Item kept=saved.remove(item.key);
            if(kept!=null) ordered.add(kept);
        }
        ordered.addAll(saved.values());
        String data=json(ordered);
        SharedPreferences prefs=Ui.prefs(c);
        if(!data.equals(prefs.getString(PREF,"[]"))) {
            SharedPreferences.Editor edit=prefs.edit().putString(PREF,data);
            if(durable) {
                if(!edit.commit())android.util.Log.w("EdgeSwitch","Could not persist the shortcut index");
            } else edit.apply();
        }
    }

    /** Only prune after a complete successful read of this exact publisher. */
    static synchronized void prunePublisherRoutes(Context c,String pkg,Set<String> live){
        List<Item> rows=index(c).rows;
        List<Item> retained=null;
        for(int i=0;i<rows.size();i++){
            Item item=rows.get(i);
            boolean obsolete=!item.captured&&pkg.equals(item.pkg)
                    &&PulseLinks.publishedId(item.pkg,item.id)&&!live.contains(item.key);
            if(obsolete){if(retained==null)retained=new ArrayList<>(rows.subList(0,i));}
            else if(retained!=null)retained.add(item);
        }
        if(retained!=null)Ui.prefs(c).edit().putString(PREF,json(retained)).commit();
    }

    static SearchAction find(Context c,String key) {
        Item item=index(c).keys.get(key);
        if(item!=null) {
            SearchAction a=action(c,item,Collections.emptyMap());
            // Reject an outdated cached activity even if a stale UI still
            // holds its key. Captured pins are kept as user-owned records.
            if(item.captured)return a;
            if(suppressed(c,a))return null;
            // A selected trusted ID may have become unavailable since the
            // scan. Attempt its exact *current* route, and suppress on failure
            // instead of silently retaining the stale UI button.
            if(!item.source.isEmpty())return a;
            // Migrate an explicitly selected pre-1.0.80 legacy ID only
            // after validating its exact real exported manifest route.
            SearchAction validated=ShortcutSearch.staticAction(c,item.pkg,item.id,
                    SearchAction.frozen(c,item.pkg));
            if(validated!=null&&!suppressed(c,validated)
                    &&!ShortcutMenuPolicy.sameName(validated.label,validated.owner)){
                remember(c,Collections.singletonMap(validated.key,validated));
                return validated;
            }
            failed(c,a);
            return null;
        }
        return null;
    }

    static String owner(Context c,String pkg,Map<String,String> owners) {
        String cached=owners.get(pkg);
        if(cached!=null) return cached;
        try {
            PackageManager pm=c.getPackageManager();
            return pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE).loadLabel(pm).toString();
        } catch(PackageManager.NameNotFoundException|RuntimeException ignored) { return pkg; }
    }

    static SearchAction action(Context c,Item item,Map<String,String> owners) {
        String label=owner(c,item.pkg,owners);
        SearchAction a=item.captured?SearchAction.saved(item.key,item.label,label,item.pkg,item.id,Process.myUserHandle())
                :SearchAction.hosted(item.key,item.label,label,item.pkg,item.id,Process.myUserHandle());
        if(!item.captured){
            a.publisherSource=item.source;
            if(item.pulse())a.withPublisherIcon(item.icon);
        }
        return a;
    }

    private static boolean available(Context c,Item item,SearchAction a) {
        if(item.captured)return true;
        if(suppressed(c,a)||(!PulseLinks.remote(item.pkg,item.id)&&ShortcutMenuPolicy.sameName(item.label,a.owner)))return false;
        long now=stamp(c,item.pkg);
        if(now<0||item.version<0||now!=item.version)return false;
        if("public".equals(item.source)||"pulse-provider".equals(item.source)) {
            // A frozen package cannot be launched or queried as enabled.
            // Revalidate fresh static metadata immediately after thaw.
            return true;
        }
        if("host".equals(item.source))return host(c);
        if("bridge".equals(item.source))return NativeSplitRequest.compatible(c);
        return false; // pre-1.0.80 metadata-only caches are not authoritative
    }

    // Independent publisher cache: only used if today's full query is unavailable.
    // Do not trust an uninstalled or changed package, and always revalidate on launch.
    static List<SearchAction> cachedPulseActions(Context c,String owner){
        List<SearchAction> result=new ArrayList<>();
        long version=stamp(c,PulseLinks.PKG);
        if(version<0)return result;
        Map<String,String> labels=Collections.singletonMap(PulseLinks.PKG,owner);
        for(Item item:index(c).rows){
            if(Thread.currentThread().isInterrupted())break;
            if(item.pulse()&&item.version==version){
                SearchAction a=action(c,item,labels);
                if(!suppressed(c,a))result.add(a);
            }
        }
        return result;
    }
    // A complete current provider response repairs old transient suppressions:
    // a live, validated exact ID is stronger evidence than a previous outage.
    static synchronized void recoveredPublisher(Context c,java.util.Collection<SearchAction> live){
        SharedPreferences f=failures(c);
        SharedPreferences.Editor e=null;
        for(SearchAction action:live){
            String key=failureKey(action.packageName,action.label,action.shortcutId());
            String alias=failureKey(action.packageName,action.label,"");
            if(!f.contains(key)&&!f.contains(alias))continue;
            if(e==null)e=f.edit();
            e.remove(key).remove(alias);
        }
        if(e!=null){e.commit();Ui.prefs(c).edit().putLong(FAILED,System.currentTimeMillis()).apply();}
    }

    static List<SearchAction> actions(Context c,Map<String,String> owners) {
        List<SearchAction> result=new ArrayList<>();
        Map<String,String> labels=new LinkedHashMap<>(owners);
        Map<String,Boolean> frozenByPackage=new LinkedHashMap<>();
        for(Item item:list(c)) {
            if(Thread.currentThread().isInterrupted()) break;
            labels.putIfAbsent(item.pkg,owner(c,item.pkg,labels));
            SearchAction a=action(c,item,labels);
            // Enabled publishers are supplied by the fresh manifest/host
            // scan, not stale cached lists. Frozen publishers may retain
            // previously verified identifiers, to be revalidated after thaw.
            if(!suppressed(c,a)&&(item.captured||!item.source.isEmpty()
                    &&frozenByPackage.computeIfAbsent(item.pkg,pkg->SearchAction.frozen(c,pkg))
                    &&available(c,item,a)))result.add(a);
        }
        return result;
    }

    /**
     * Persist the real Android bindings when EdgeSwitch has Home access.
     * These are private to EdgeSwitch: no home-screen icons are added.
     * pinShortcuts replaces a package's pins, so preserve every existing pin.
     */
    static void retainPublished(Context c,List<ShortcutInfo> found,CancellationSignal cancel) {
        if(found.isEmpty()||Thread.currentThread().isInterrupted())return;
        Map<String,Set<String>> keep=new LinkedHashMap<>();
        Set<String> requested=new HashSet<>();
        Set<String> saved=new HashSet<>();
        for(Item item:list(c))if(!item.captured)saved.add(item.key);
        for(ShortcutInfo info:found){
            if(info==null||c.getPackageName().equals(info.getPackage())
                    ||!Process.myUserHandle().equals(info.getUserHandle())) continue;
            String pkg=info.getPackage();
            Item row=indexed(info);
            boolean wanted=row!=null&&saved.contains(row.key);
            if(info.isPinned()||wanted)keep.computeIfAbsent(pkg,k->new java.util.LinkedHashSet<>()).add(info.getId());
            if(wanted&&!info.isPinned())requested.add(pkg);
        }
        LauncherApps api=c.getSystemService(LauncherApps.class);
        if(api==null)return;
        for(String pkg:requested) {
            cancel.throwIfCanceled();
            if(Thread.currentThread().isInterrupted())return;
            try {
                if(!api.hasShortcutHostPermission())return;
                // Re-read pins before replacing them, including pins captured
                // after the discovery query.
                LauncherApps.ShortcutQuery q=new LauncherApps.ShortcutQuery().setPackage(pkg)
                        .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
                List<ShortcutInfo> pins=api.getShortcuts(q,Process.myUserHandle());
                if(pins==null)continue;
                Set<String> ids=keep.get(pkg);
                for(ShortcutInfo pin:pins)if(pin.isPinned())ids.add(pin.getId());
                api.pinShortcuts(pkg,new ArrayList<>(ids),Process.myUserHandle());
            }catch(RuntimeException unavailable){/* Keep the local record when Android cannot bind it. */}
        }
    }

    /** Explicit user action while EdgeSwitch is temporarily the Home app. */
    static int bindCatalog(Context c) {
        Set<String> keys=new HashSet<>();
        for(Item item:list(c)) keys.add(item.key);
        return bind(c,keys);
    }

    /** Called only for user-selected pins while EdgeSwitch holds Android's Home role. */
    static int bindPinned(Context c) {
        return bind(c,userPinnedKeys(c));
    }

    static boolean bindOne(Context c,String key) {
        return bind(c,Collections.singleton(key))==1;
    }

    private static int bind(Context c,Set<String> keys) {
        LauncherApps api=c.getSystemService(LauncherApps.class);
        if(api==null) return 0;
        try { if(!api.hasShortcutHostPermission()) return 0; }
        catch(RuntimeException ignored) { return 0; }
        Map<String,Set<String>> requested=new LinkedHashMap<>();
        for(Item item:list(c)) if(keys.contains(item.key)) {
            requested.computeIfAbsent(item.pkg,k->new java.util.LinkedHashSet<>()).add(item.id);
        }
        int ready=0;
        for(Map.Entry<String,Set<String>> entry:requested.entrySet()) {
            if(Thread.currentThread().isInterrupted()) break;
            try {
                LauncherApps.ShortcutQuery q=new LauncherApps.ShortcutQuery().setPackage(entry.getKey())
                        .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED|
                                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC|LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST);
                List<ShortcutInfo> found=api.getShortcuts(q,Process.myUserHandle());
                if(found==null) continue;
                Set<String> keep=new java.util.LinkedHashSet<>();
                int matched=0;
                for(ShortcutInfo info:found) {
                    boolean wanted=entry.getValue().contains(info.getId())&&info.isEnabled();
                    if(wanted) matched++;
                    if(info.isPinned()||wanted) keep.add(info.getId());
                }
                if(matched>0 && !Thread.currentThread().isInterrupted()) {
                    api.pinShortcuts(entry.getKey(),new ArrayList<>(keep),Process.myUserHandle());
                    ready+=matched;
                }
            } catch(RuntimeException ignored) { /* Frozen apps or the Home role can change mid-operation. */ }
        }
        return ready;
    }
}
