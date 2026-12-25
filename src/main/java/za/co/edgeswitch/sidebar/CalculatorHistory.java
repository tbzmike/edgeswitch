package za.co.edgeswitch.sidebar;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import org.json.JSONArray;
import org.json.JSONObject;

/** Indexed on-device history, one row per calculation; no in-memory year-sized history list. */
final class CalculatorHistory extends SQLiteOpenHelper {
    static final String TABLE="calculations";
    static final String[] COLUMNS={"_id","expression","result","radians","fractions","created","updated"};
    CalculatorHistory(Context c){super(c,"calculator_history.db",null,1);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE calculations (_id INTEGER PRIMARY KEY AUTOINCREMENT, slot INTEGER NOT NULL CHECK(slot IN (0,1)), expression TEXT NOT NULL, result TEXT NOT NULL, radians INTEGER NOT NULL, fractions INTEGER NOT NULL, created INTEGER NOT NULL, updated INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX calculator_slot_time ON calculations(slot,updated DESC,_id DESC)");
        db.execSQL("CREATE INDEX calculator_retention ON calculations(updated)");
        db.execSQL("CREATE TABLE meta (name TEXT PRIMARY KEY)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){throw new IllegalStateException("Unexpected calculator history schema change");}
    private static ContentValues values(int slot,String expression,String result,boolean radians,boolean fractions,long created,long updated){
        ContentValues row=new ContentValues();
        row.put("slot",CalculatorHistoryPolicy.slot(slot));row.put("expression",CalculatorHistoryPolicy.editable(expression));
        row.put("result",result);row.put("radians",radians?1:0);row.put("fractions",fractions?1:0);
        row.put("created",created);row.put("updated",updated);return row;
    }
    private static void prune(SQLiteDatabase db,long now){
        db.delete(TABLE,"updated < ?",new String[]{Long.toString(CalculatorHistoryPolicy.cutoff(now))});
    }
    /** Migrate the old 200-entry primary calculator JSON exactly once. The marker is
     * committed with the rows so a process interruption cannot duplicate calculations. */
    void initialize(SharedPreferences prefs,long now){
        SQLiteDatabase db=getWritableDatabase();
        boolean migrated=false;
        db.beginTransaction();
        try{
            try(Cursor c=db.rawQuery("SELECT 1 FROM meta WHERE name='legacy-v1'",null)){migrated=c.moveToFirst();}
            if(!migrated){
                JSONArray list=new JSONArray(prefs.getString("history","[]"));
                for(int i=list.length()-1;i>=0;i--){
                    JSONObject item=list.optJSONObject(i);if(item==null)continue;
                    String expression=item.optString("expression",""),result=item.optString("result","");
                    long timestamp=item.optLong("time",0);
                    if(expression.isEmpty()||result.isEmpty())continue;
                    // Old releases always recorded time. Invalid timestamps are not
                    // presented as genuine historical dates; retain them from import.
                    long retention=timestamp>0?timestamp:now;
                    if(!CalculatorHistoryPolicy.retained(retention,now))continue;
                    db.insertOrThrow(TABLE,null,values(0,expression,result,item.optBoolean("radians"),
                            result.indexOf('÷')>=0,timestamp,retention));
                }
                db.execSQL("INSERT INTO meta(name) VALUES('legacy-v1')");
                migrated=true;
            }
            prune(db,now);
            db.setTransactionSuccessful();
        }catch(org.json.JSONException malformed){
            // Do not discard malformed legacy data; normal new history can still work.
        }finally{db.endTransaction();}
        if(migrated&&prefs.contains("history"))prefs.edit().remove("history").apply();
    }
    Cursor rows(int slot,long now){
        SQLiteDatabase db=getWritableDatabase();prune(db,now);
        return db.query(TABLE,COLUMNS,"slot=?",new String[]{Integer.toString(CalculatorHistoryPolicy.slot(slot))},null,null,"updated DESC,_id DESC");
    }
    long record(int slot,long resumeId,String expression,String result,boolean radians,boolean fractions,long now){
        SQLiteDatabase db=getWritableDatabase();
        long saved;
        db.beginTransaction();
        try{
            prune(db,now);
            ContentValues row=values(slot,expression,result,radians,fractions,now,now);
            if(resumeId>0){
                row.remove("created");
                int changed=db.update(TABLE,row,"_id=? AND slot=?",new String[]{Long.toString(resumeId),Integer.toString(CalculatorHistoryPolicy.slot(slot))});
                if(changed==1){db.setTransactionSuccessful();return resumeId;}
                row.put("created",now);
            }
            saved=db.insertOrThrow(TABLE,null,row);
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        return saved;
    }
    void clear(int slot){getWritableDatabase().delete(TABLE,"slot=?",new String[]{Integer.toString(CalculatorHistoryPolicy.slot(slot))});}
}
