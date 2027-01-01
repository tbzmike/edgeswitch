package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.CancellationSignal;
import android.provider.DocumentsContract;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** On-demand latest storage entries and separate local history of successful browser opens. */
final class FileRecents {
    private static final int LIMIT=100, MAX_JSON=1_000_000;
    private static final String KEY="items";
    static final class Recent {
        final FileFavorites.Favorite document;
        final long opened;
        final boolean history;
        final String path;
        final FilesCatalog.Entry entry;
        Recent(FileFavorites.Favorite document,long opened){this(document,opened,true,"",null);}
        Recent(FileFavorites.Favorite document,long time,boolean history,String path,FilesCatalog.Entry entry){
            this.document=document;this.opened=time;this.history=history;this.path=path;this.entry=entry;
        }
    }
    static final class Latest {
        final List<Recent> rows;
        final boolean limited,hasAccess;
        Latest(List<Recent> rows,boolean limited,boolean hasAccess){this.rows=rows;this.limited=limited;this.hasAccess=hasAccess;}
    }
    private FileRecents(){}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("files_recents",Context.MODE_PRIVATE);}
    private static Uri tree(Uri document){
        try {
            if(document==null||!"content".equals(document.getScheme())||document.getAuthority()==null
                    ||document.toString().length()>6000||!DocumentsContract.isTreeUri(document))return null;
            Uri tree=DocumentsContract.buildTreeDocumentUri(document.getAuthority(),DocumentsContract.getTreeDocumentId(document));
            return tree.toString().length()<=3000&&DocumentsContract.buildDocumentUriUsingTree(tree,
                    DocumentsContract.getDocumentId(document)).equals(document)?tree:null;
        }catch(RuntimeException malformed){return null;}
    }
    private static String label(String name){
        return name==null||name.isEmpty()?"Unnamed document":name.length()<=512?name:name.substring(0,511)+"…";
    }
    private static List<Recent> stored(Context c){
        List<Recent> rows=new ArrayList<>();
        try {
            String value=prefs(c).getString(KEY,"[]");
            if(value.length()>MAX_JSON)return rows;
            JSONArray array=new JSONArray(value);
            for(int i=0;i<Math.min(LIMIT,array.length());i++){
                JSONObject row=array.optJSONObject(i);
                if(row==null)continue;
                Uri uri=Uri.parse(row.optString("uri")),t=tree(uri);
                long opened=row.optLong("opened",0);
                if(t==null||opened<=0)continue;
                FileFavorites.Favorite doc=new FileFavorites.Favorite(t,uri,label(row.optString("name")),false);
                if(rows.stream().noneMatch(r->r.document.same(doc)))rows.add(new Recent(doc,opened));
            }
        }catch(JSONException|RuntimeException malformed){/* Invalid records never grant access. */}
        return rows;
    }
    static synchronized void record(Context c,FilesOpener.File file){
        if(file==null||file.external)return; // Never persist temporary grants from another app.
        try {
            Uri t=tree(file.uri);
            if(t==null||!FilesFolders.allowed(c,t))return;
            List<Recent> rows=stored(c);
            FileFavorites.Favorite doc=new FileFavorites.Favorite(t,file.uri,label(file.title),false);
            rows.removeIf(r->r.document.same(doc));
            rows.add(0,new Recent(doc,System.currentTimeMillis()));
            while(rows.size()>LIMIT)rows.remove(rows.size()-1);
            store(c,rows);
        }catch(RuntimeException unavailable){/* History must never fail a successful launch. */}
    }
    /** Run only on the Files Recents worker. Metadata, not file bytes, from already allowed roots. */
    static Latest latest(Context c,CancellationSignal signal){
        Map<String,Recent> found=new LinkedHashMap<>();
        List<Uri> roots=new ArrayList<>();
        Map<String,SharedFiles.Volume> volumes=SharedFiles.volumes(c);
        // StorageManager provides mounted shared volumes; no implicit permission request.
        for(SharedFiles.Volume volume:volumes.values())roots.add(volume.tree());
        Uri selected=FilesFolders.current(c);
        if(selected!=null&&!roots.contains(selected))roots.add(selected);
        boolean limited=false,hasAccess=false;
        int scanned=0;
        for(Uri root:roots){
            signal.throwIfCanceled();
            if(scanned++>=8){limited=true;break;}
            if(!FilesFolders.allowed(c,root))continue;
            hasAccess=true;
            try {
                FilesCatalog.Result result=SharedFiles.own(root)?SharedFiles.recent(c,root,signal):FilesCatalog.recent(c,root,signal);
                limited|=result.limited;
                List<FilesCatalog.Entry> ordered=new ArrayList<>(result.entries);
                ordered.sort(FilesCatalog.comparator(FilesCatalog.Order.MODIFIED,false));
                int candidates=0;
                for(FilesCatalog.Entry entry:ordered){
                    signal.throwIfCanceled();
                    if(entry.modified<=0)continue; // No timestamp, no honest recent classification.
                    if(candidates++>=LIMIT*2)break; // Bound cross-root merge storage, preserve latest for dedup.
                    Recent item=new Recent(FileFavorites.from(root,entry),entry.modified,false,entry.path,entry);
                    String key=identity(item.document);
                    Recent before=found.get(key);
                    if(before==null||item.opened>before.opened)found.put(key,item);
                }
            }catch(android.os.OperationCanceledException canceled){throw canceled;}
            catch(RuntimeException unavailable){limited=true;}
        }
        List<Recent> latest=new ArrayList<>(found.values());
        latest.sort((a,b)->{
            int time=Long.compare(b.opened,a.opened);
            if(time!=0)return time;
            int label=a.document.name.compareToIgnoreCase(b.document.name);
            return label!=0?label:a.document.uri.toString().compareTo(b.document.uri.toString());
        });
        if(latest.size()>LIMIT)latest=new ArrayList<>(latest.subList(0,LIMIT));
        // Check each root once again after traversal, not once per filesystem item.
        Map<Uri,Boolean> stillAllowed=new LinkedHashMap<>();
        latest.removeIf(row->!stillAllowed.computeIfAbsent(row.document.tree,t->FilesFolders.allowed(c,t)));
        signal.throwIfCanceled();
        return new Latest(latest,limited,hasAccess);
    }
    private static String identity(FileFavorites.Favorite doc){
        try {
            // Only Android's standard external-storage provider has the same stable
            // volume:path namespace as our shared-storage documents, not arbitrary SAF providers.
            String id=DocumentsContract.getDocumentId(doc.uri);
            if(SharedFiles.own(doc.tree))return "shared:"+DocumentsContract.getTreeDocumentId(doc.tree).toLowerCase(Locale.ROOT)+":"+id;
            if("com.android.externalstorage.documents".equals(doc.uri.getAuthority())){
                int split=id.indexOf(':');
                if(split>0&&SharedPath.visible(id.substring(split+1)))return "shared:"+id.substring(0,split).toLowerCase(Locale.ROOT)+":"+id.substring(split+1);
            }
        }catch(RuntimeException malformed){/* Preserve distinct URI identity. */}
        return doc.uri.toString();
    }
    /** Run only when displaying Opened history; no background scans or watchers. */
    static List<Recent> visible(Context c,CancellationSignal signal){
        List<Recent> result=new ArrayList<>();
        for(Recent row:stored(c)){
            signal.throwIfCanceled();
            FilesCatalog.Entry live=resolve(c,row,signal);
            if(live!=null) result.add(new Recent(FileFavorites.from(row.document.tree,live),row.opened,true,live.path,live));
        }
        return result;
    }
    static FilesCatalog.Entry resolve(Context c,Recent item,CancellationSignal signal){
        return FileFavorites.resolve(c,item.document.tree,item.document,signal);
    }
    static synchronized void remove(Context c,Recent item){
        List<Recent> rows=stored(c);rows.removeIf(r->r.document.same(item.document));store(c,rows);
    }
    static synchronized void relocate(Context c,FileFavorites.Favorite before,FileFavorites.Favorite after){
        if(after.directory||!after.tree.equals(tree(after.uri)))return;
        List<Recent> rows=stored(c);
        for(int i=0;i<rows.size();i++)if(rows.get(i).document.same(before)){
            Recent entry=rows.get(i);boolean duplicate=rows.stream().anyMatch(r->!r.document.same(before)&&r.document.same(after));
            if(duplicate)rows.remove(i);else rows.set(i,new Recent(after,entry.opened));
            store(c,rows);return;
        }
    }
    static synchronized void clear(Context c){prefs(c).edit().remove(KEY).apply();}
    private static void store(Context c,List<Recent> rows){
        JSONArray array=new JSONArray();
        for(Recent row:rows)try {
            array.put(new JSONObject().put("uri",row.document.uri.toString()).put("name",row.document.name)
                    .put("opened",row.opened));
        }catch(JSONException ignored){/* Skip malformed records. */}
        prefs(c).edit().putString(KEY,array.toString()).apply();
    }
}
