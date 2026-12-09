package za.co.edgeswitch.sidebar;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/** Local, replaceable store text; no files, queries, or routed URLs are recorded. */
final class AppDescriptions extends SQLiteOpenHelper {
    private static final int MAX=5000;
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
        db.insertWithOnConflict("descriptions",null,values,SQLiteDatabase.CONFLICT_REPLACE);
        db.execSQL("DELETE FROM descriptions WHERE pkg IN (SELECT pkg FROM descriptions"
                +" ORDER BY checked DESC,pkg LIMIT -1 OFFSET "+MAX+")");
    }
    void clear(){getWritableDatabase().delete("descriptions",null,null);}
}
