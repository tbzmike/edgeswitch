package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Local bookmarks are exact SAF document identities, never name-to-path matches. */
final class FileFavorites {
    private static final int LIMIT=100;
    private static final String PREFS="file_favorites", KEY="items";
    private static final String[] COLUMNS={
            Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,Document.COLUMN_LAST_MODIFIED};
    enum Save { ADDED, FULL, UNAVAILABLE }

    static final class Favorite {
        final Uri tree,uri;
        final String name;
        final boolean directory;
        Favorite(Uri tree,Uri uri,String name,boolean directory) {
            this.tree=tree;this.uri=uri;this.name=name;this.directory=directory;
        }
        boolean same(Favorite other) { return tree.equals(other.tree)&&uri.equals(other.uri); }
    }

    static List<Favorite> list(Context context) {
        ArrayList<Favorite> out=new ArrayList<>();
        try {
            String raw=prefs(context).getString(KEY,"[]");
            if(raw.length()>1_000_000)return out;
            JSONArray data=new JSONArray(raw);
            for(int i=0;i<Math.min(data.length(),LIMIT);i++) {
                JSONObject row=data.optJSONObject(i);
                if(row==null)continue;
                Uri tree=Uri.parse(row.optString("tree")),uri=Uri.parse(row.optString("uri"));
                if(!inside(tree,uri))continue;
                Favorite entry=new Favorite(tree,uri,label(row.optString("name")),row.optBoolean("dir"));
                if(!contains(out,entry))out.add(entry);
            }
        } catch(JSONException|RuntimeException invalid) { /* A bad bookmark never grants access. */ }
        return out;
    }

    static Favorite from(Uri tree,FilesCatalog.Entry entry) {
        return new Favorite(tree,entry.uri,label(entry.name),entry.directory);
    }
    static boolean contains(Context context,Favorite favorite) {
        return contains(list(context),favorite);
    }
    private static boolean contains(List<Favorite> rows,Favorite favorite) {
        for(Favorite row:rows) if(row.same(favorite))return true;
        return false;
    }

    /** Call off the UI thread. Recheck before saving, and again before following any bookmark. */
    static Save add(Context context,Uri selected,Favorite favorite,CancellationSignal signal) {
        FilesCatalog.Entry live=resolve(context,selected,favorite,signal);
        if(live==null)return Save.UNAVAILABLE;
        if(signal!=null)signal.throwIfCanceled();
        synchronized(FileFavorites.class) {
            ArrayList<Favorite> rows=new ArrayList<>(list(context));
            if(contains(rows,favorite))return Save.ADDED;
            if(rows.size()>=LIMIT)return Save.FULL;
            rows.add(0,from(selected,live));
            store(context,rows);
            return Save.ADDED;
        }
    }

    static synchronized RemovalUndo<Favorite> remove(Context context,Favorite favorite) {
        List<Favorite> rows=list(context);
        RemovalUndo<Favorite> removed=RemovalUndo.remove(rows,favorite,Favorite::same);
        if(removed!=null)store(context,rows);
        return removed;
    }

    static synchronized boolean restore(Context context,RemovalUndo<Favorite> removed) {
        List<Favorite> rows=list(context);
        int count=rows.size();
        if(!removed.restore(rows,LIMIT,Favorite::same))return false;
        if(rows.size()!=count)store(context,rows);
        return true;
    }

    static synchronized void relocate(Context context,Favorite before,Favorite after){
        if(!inside(after.tree,after.uri))return;
        List<Favorite> rows=list(context);
        for(int i=0;i<rows.size();i++)if(rows.get(i).same(before)){
            if(!before.same(after)&&contains(rows,after))rows.remove(i);else rows.set(i,after);
            store(context,rows);return;
        }
    }

    static FilesCatalog.Entry resolve(Context context,Uri selected,Favorite favorite,CancellationSignal signal) {
        if(selected==null || !selected.equals(favorite.tree) || !inside(selected,favorite.uri)
                || !FilesFolders.allowed(context,selected)) return null;
        try(Cursor cursor=context.getContentResolver().query(favorite.uri,COLUMNS,null,signal)) {
            if(cursor==null||!cursor.moveToFirst())return null;
            String id=string(cursor,Document.COLUMN_DOCUMENT_ID),mime=string(cursor,Document.COLUMN_MIME_TYPE);
            if(!DocumentsContract.getDocumentId(favorite.uri).equals(id) || mime==null)return null;
            boolean directory=Document.MIME_TYPE_DIR.equals(mime);
            if(directory!=favorite.directory)return null;
            String name=label(string(cursor,Document.COLUMN_DISPLAY_NAME));
            long size=number(cursor,Document.COLUMN_SIZE),modified=number(cursor,Document.COLUMN_LAST_MODIFIED);
            if(!FilesFolders.allowed(context,selected))return null;
            return new FilesCatalog.Entry(favorite.uri,name,directory?mime:FilesCatalog.concreteMime(name,mime),
                    "",directory?-1:size,modified>0?modified:-1,directory);
        } catch(android.os.OperationCanceledException canceled) { throw canceled; }
        catch(RuntimeException unavailable) {return null;}
    }

    private static String string(Cursor cursor,String name) {
        int i=cursor.getColumnIndex(name);
        return i<0?null:cursor.getString(i);
    }
    private static long number(Cursor cursor,String name) {
        int i=cursor.getColumnIndex(name);
        return i<0||cursor.isNull(i)?-1:Math.max(-1,cursor.getLong(i));
    }
    private static boolean inside(Uri tree,Uri uri) {
        try {
            if(tree==null||uri==null||!"content".equals(tree.getScheme())||!"content".equals(uri.getScheme())||
                    tree.getAuthority()==null||!Objects.equals(tree.getAuthority(),uri.getAuthority())
                    ||tree.toString().length()>3000||uri.toString().length()>6000
                    ||!DocumentsContract.isTreeUri(tree)||!DocumentsContract.isTreeUri(uri)
                    ||!DocumentsContract.getTreeDocumentId(tree).equals(DocumentsContract.getTreeDocumentId(uri)))
                return false;
            // Android enforces descent under this grant. A noncanonical URI can never be bookmarked.
            return DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getDocumentId(uri)).equals(uri);
        } catch(IllegalArgumentException invalid) {return false;}
    }
    private static String label(String name) {
        if(name==null||name.isEmpty())return "Unnamed document";
        return name.length()<=512?name:name.substring(0,511)+"…";
    }
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
    }
    private static void store(Context c,List<Favorite> rows) {
        JSONArray array=new JSONArray();
        for(Favorite row:rows) {
            JSONObject value=new JSONObject();
            try {
                value.put("tree",row.tree.toString()).put("uri",row.uri.toString())
                        .put("name",row.name).put("dir",row.directory);
                array.put(value);
            } catch(JSONException malformed) { /* Ignore invalid records. */ }
        }
        prefs(c).edit().putString(KEY,array.toString()).apply();
    }

    private FileFavorites() {}
}
