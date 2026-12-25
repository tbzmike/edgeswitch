package za.co.edgeswitch.sidebar;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/** Local, replaceable store text; no files, queries, or routed URLs are recorded. */
final class AppDescriptions extends SQLiteOpenHelper {
    static final String MAIN_SEARCH="main_search_app_descriptions";
    private static final int MAX=5000;
    private static final int BYTE_BUDGET=16*1024*1024;
    private static AppDescriptions instance;
    static synchronized AppDescriptions get(Context context){
        if(instance==null)instance=new AppDescriptions(context.getApplicationContext());
        return instance;
    }
    private AppDescriptions(Context c){super(c,"picker_descriptions.db",null,1);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE descriptions (pkg TEXT PRIMARY KEY, body TEXT NOT NULL,"
                +" store TEXT NOT NULL, checked INTEGER NOT NULL)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int from,int to){}
    String find(String pkg){
        try(Cursor result=getReadableDatabase().query("descriptions",new String[]{"body"},"pkg=?",
                new String[]{pkg},null,null,null)){
            return result.moveToFirst()?result.getString(0):"";
        }catch(RuntimeException unavailable){return "";}
    }
    int count(){
        try(Cursor rows=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM descriptions",null)){
            return rows.moveToFirst()?rows.getInt(0):0;
        }catch(RuntimeException unavailable){return 0;}
    }
    void save(String pkg,String body,String store){
        if(body==null||body.isEmpty())return;
        ContentValues values=new ContentValues();
        values.put("pkg",pkg);
        values.put("body",body);
        values.put("store",store);
        values.put("checked",System.currentTimeMillis());
        SQLiteDatabase db=getWritableDatabase();
        if(db.insertWithOnConflict("descriptions",null,values,SQLiteDatabase.CONFLICT_REPLACE)==-1L)
            throw new android.database.SQLException("Description not saved");
        db.execSQL("DELETE FROM descriptions WHERE pkg IN (SELECT pkg FROM descriptions"
                +" ORDER BY checked DESC,pkg LIMIT -1 OFFSET "+MAX+")");
        // Bound the replaceable cache even on devices with thousands of very long listings.
        boolean trim;
        try(Cursor sizes=db.rawQuery("SELECT COALESCE(SUM(length(CAST(body AS BLOB))),0) FROM descriptions",null)){
            trim=sizes.moveToFirst()&&sizes.getLong(0)>BYTE_BUDGET;
        }
        if(trim)db.execSQL("DELETE FROM descriptions WHERE pkg IN (SELECT pkg FROM descriptions"
                +" ORDER BY checked,pkg LIMIT 32)");
    }
    java.util.Map<String,String> searchIndex(){
        java.util.Map<String,String> index=new java.util.HashMap<>();
        try(Cursor rows=getReadableDatabase().query("descriptions",new String[]{"pkg","body"},null,null,null,null,null)){
            while(!Thread.currentThread().isInterrupted()&&rows.moveToNext())
                index.put(rows.getString(0),PickerAppFilter.key(rows.getString(1)));
        }catch(RuntimeException unavailable){}
        return index;
    }
    java.util.Map<String,String> rawDescriptions(){
        java.util.Map<String,String> index=new java.util.TreeMap<>();
        try(Cursor rows=getReadableDatabase().query("descriptions",new String[]{"pkg","body"},null,null,null,null,null)){
            while(!Thread.currentThread().isInterrupted()&&rows.moveToNext())
                index.put(rows.getString(0),rows.getString(1));
        }
        return index;
    }
    void clear(){getWritableDatabase().delete("descriptions",null,null);}
}
