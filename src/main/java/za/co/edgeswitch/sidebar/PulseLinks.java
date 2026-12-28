package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ProviderInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.Locale;

/** Publisher-owned Tebza IR/Pulse IR destinations, independent of Android's dynamic shortcut quota. */
final class PulseLinks {
    static final String PKG="za.co.tbzmike.pulseir";
    static boolean validIcon(String icon){
        return icon!=null&&icon.matches("device_art_(ac|amp|camera|computer|decoder|disc|fan|heater|lighting|projector|radio|remote|solar|soundbar|theatre|tv|tvbox|vacuum|vcr)");
    }
    static android.graphics.drawable.Drawable icon(Context c,String name) {
        if(!validIcon(name))return null;
        try {
            android.content.res.Resources r=c.getPackageManager().getResourcesForApplication(PKG);
            int id=r.getIdentifier(name,"drawable",PKG);
            return id==0?null:r.getDrawable(id,null);
        }catch(PackageManager.NameNotFoundException|RuntimeException e){return null;}
    }
    private static final Uri TABLE=Uri.parse("content://"+PKG+".links/items");
    static boolean remote(String pkg,String id) {
        return PKG.equals(pkg)&&id!=null&&id.startsWith("remote-");
    }
    static boolean publishedId(String pkg,String id) {
        return PKG.equals(pkg)&&id!=null&&(remote(pkg,id)||id.startsWith("feature-"));
    }
    private static Map<String,SearchAction> read(Context c,String owner,CancellationSignal cancel) {
        if(owner==null||SearchAction.frozen(c,PKG))return null;
        try {
            ProviderInfo p=c.getPackageManager().resolveContentProvider(TABLE.getAuthority(),0);
            if(p==null||!PKG.equals(p.packageName)||!p.exported)return null;
            Intent route=new Intent(Intent.ACTION_VIEW).setClassName(PKG,PKG+".Routes");
            if(SearchAction.resolve(c,route,null)==null)return null;
            try(Cursor rows=c.getContentResolver().query(TABLE,null,null,null,null,cancel)) {
                if(rows==null)return null;
                int idCol=rows.getColumnIndexOrThrow("id"),nameCol=rows.getColumnIndexOrThrow("name"),uriCol=rows.getColumnIndexOrThrow("uri");
                int iconCol=rows.getColumnIndex("icon");
                Map<String,SearchAction> out=new LinkedHashMap<>();
                Set<String> labels=new HashSet<>();
                Map<String,Integer> duplicates=new HashMap<>();
                while(rows.moveToNext()){
                    if(cancel!=null)cancel.throwIfCanceled();
                    String id=rows.getString(idCol),label=rows.getString(nameCol);
                    if(id==null||label==null||!id.matches("feature-[A-Za-z0-9]+|remote-([0-9]{1,20}|(tv|scene)-[0-9a-f-]{1,64})"))continue;
                    boolean feature=id.startsWith("feature-");
                    String uri="pulseir://"+(feature?"feature/":"open/")+id.substring(feature?8:7);
                    if(!uri.equals(rows.getString(uriCol)))continue;
                    String key=ShortcutSearch.key(PKG,id);
                    if(out.containsKey(key))continue;
                    label=label.replaceAll("[\\p{Cntrl}\\p{Zl}\\p{Zp}]"," ").trim();
                    if(label.isEmpty())continue;
                    if(label.length()>150)label=label.substring(0,Character.isHighSurrogate(label.charAt(149))?149:150);
                    String base=label;
                    String norm=base.toLowerCase(Locale.ROOT);
                    int n=duplicates.getOrDefault(norm,1);
                    while(!labels.add(label.toLowerCase(Locale.ROOT)))label=base+" ("+(++n)+")";
                    duplicates.put(norm,n);
                    SearchAction entry=SearchAction.shortcut(key,label,owner,PKG,id,new Intent(route).setData(Uri.parse(uri)));
                    entry.publisherSource="pulse-provider";
                    if(iconCol>=0&&remote(PKG,id))entry.withPublisherIcon(rows.getString(iconCol));
                    out.put(key,entry);
                }
                return out;
            }
        }catch(android.os.OperationCanceledException e){throw e;}
        catch(RuntimeException unavailable){return null;}
    }
    static boolean add(Context c,String owner,Map<String,SearchAction> out,CancellationSignal cancel){
        if(owner==null)owner=SavedShortcuts.owner(c,PKG,java.util.Collections.emptyMap());
        Map<String,SearchAction> rows=read(c,owner,cancel);
        if(rows==null){
            // A stopped/cold/temporarily unavailable provider is not deletion.
            // Last verified identities remain searchable without opening Tebza IR.
            for(SearchAction saved:SavedShortcuts.cachedPulseActions(c,owner))out.putIfAbsent(saved.key,saved);
            return false;
        }
        SavedShortcuts.prunePublisherRoutes(c,PKG,rows.keySet());
        SavedShortcuts.recoveredPublisher(c,rows.values());
        // Authoritative publisher rows outrank Android aliases and cached dynamic IDs.
        out.putAll(rows);
        return true;
    }
    static SearchAction exact(Context c,String owner,String id){
        if(!publishedId(PKG,id))return null;
        Map<String,SearchAction> rows=read(c,owner,null);
        if(rows==null)return null;
        SavedShortcuts.prunePublisherRoutes(c,PKG,rows.keySet());
        return rows.get(ShortcutSearch.key(PKG,id));
    }
    // Unavailable and present are both retryable; only a successful read
    // explicitly missing the exact ID proves that the publisher removed it.
    static boolean confirmedMissing(Context c,String id){
        Map<String,SearchAction> rows=read(c,SavedShortcuts.owner(c,PKG,java.util.Collections.emptyMap()),null);
        if(rows==null)return false;
        SavedShortcuts.prunePublisherRoutes(c,PKG,rows.keySet());
        return !rows.containsKey(ShortcutSearch.key(PKG,id));
    }
}
