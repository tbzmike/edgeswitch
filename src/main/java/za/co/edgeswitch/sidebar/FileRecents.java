package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.CancellationSignal;
import android.provider.DocumentsContract;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Local history of successfully opened browser documents, not a scan of phone activity. */
final class FileRecents {
    private static final int LIMIT=100, MAX_JSON=1_000_000;
    private static final String KEY="items";
    static final class Recent {
        final FileFavorites.Favorite document;
        final long opened;
        Recent(FileFavorites.Favorite document,long opened){this.document=document;this.opened=opened;}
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
    /** Run only when displaying Recents; no background scans or watchers. */
    static List<Recent> visible(Context c,CancellationSignal signal){
        List<Recent> result=new ArrayList<>();
        for(Recent row:stored(c)){
            signal.throwIfCanceled();
            FilesCatalog.Entry live=resolve(c,row,signal);
            if(live!=null) result.add(new Recent(FileFavorites.from(row.document.tree,live),row.opened));
        }
        return result;
    }
    static FilesCatalog.Entry resolve(Context c,Recent item,CancellationSignal signal){
        return FileFavorites.resolve(c,item.document.tree,item.document,signal);
    }
    static synchronized void remove(Context c,Recent item){
        List<Recent> rows=stored(c);rows.removeIf(r->r.document.same(item.document));store(c,rows);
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
