package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.CancellationSignal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** App-private, opt-in history of deliberate searches. Independent of the Recents display cap. */
final class SearchArchive extends SQLiteOpenHelper {
    static final String PHONE_ENABLED="archive_phone_searches", WEB_ENABLED="archive_web_searches",
            CLEARED="archive_searches_cleared";
    private static final String PHONE="phone", DB="search_archive.db";
    private static final Object DB_LOCK=new Object();
    private static final int DISPLAY_LIMIT=40;
    private static final ThreadPoolExecutor WRITES=new ThreadPoolExecutor(0,1,8,TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(),r->new Thread(r,"EdgeSwitch search history"));
    static final class Item {
        final String query;
        final WebSearchPolicy.Engine engine;
        final long stamp;
        Item(String query,WebSearchPolicy.Engine engine,long stamp){this.query=query;this.engine=engine;this.stamp=stamp;}
    }

    private SearchArchive(Context c){super(c,DB,null,1);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE searches(kind TEXT NOT NULL, ident TEXT NOT NULL, term TEXT NOT NULL, query TEXT NOT NULL,"
                +"stamp INTEGER NOT NULL, uses INTEGER NOT NULL, PRIMARY KEY(kind,ident)) WITHOUT ROWID");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int from,int to){}

    static boolean enabled(Context c,boolean web){
        return Ui.prefs(c).getBoolean(web?WEB_ENABLED:PHONE_ENABLED,false);
    }
    static boolean any(Context c){return enabled(c,false)||enabled(c,true);}
    static void save(Context c,WebSearchPolicy.Engine engine,CharSequence raw,long stamp){
        if(!enabled(c,engine!=null)||stamp<=0)return;
        String query=WebSearchPolicy.query(raw),term=SearchRank.key(query);
        if(term.isEmpty())return;
        Context app=c.getApplicationContext();
        String kind=engine==null?PHONE:engine.id;
        String ident=query.toLowerCase(java.util.Locale.ROOT);
        WRITES.execute(()->{
            if(!enabled(app,engine!=null))return;
            synchronized(DB_LOCK){try(SearchArchive store=new SearchArchive(app)){
                SQLiteDatabase db=store.getWritableDatabase();
                db.beginTransaction();
                try{
                    db.execSQL("INSERT OR IGNORE INTO searches(kind,ident,term,query,stamp,uses) VALUES(?,?,?,?,?,0)",
                        new Object[]{kind,ident,term,query,stamp});
                    db.execSQL("UPDATE searches SET query=CASE WHEN stamp<=? THEN ? ELSE query END,"
                            +" stamp=MAX(stamp,?), uses=uses+1 WHERE kind=? AND ident=?",
                        new Object[]{stamp,query,stamp,kind,ident});
                    db.setTransactionSuccessful();
                }finally{db.endTransaction();}
            }catch(RuntimeException unavailable){
                android.util.Log.w("EdgeSwitch","Could not write search archive: "+unavailable.getClass().getSimpleName());
            }}
        });
    }

    static void clear(Context c,java.util.function.Consumer<Boolean> completed){
        Context app=c.getApplicationContext();
        WRITES.execute(()->{
            boolean removed=false;
            // No helper may hold an open database while it and its sidecars are removed.
            synchronized(DB_LOCK){
                try{
                    removed=!app.getDatabasePath(DB).exists()||app.deleteDatabase(DB);
                }catch(RuntimeException unavailable){
                    android.util.Log.w("EdgeSwitch","Could not clear search archive: "+unavailable.getClass().getSimpleName());
                }
            }
            if(removed)Ui.prefs(app).edit().putLong(CLEARED,System.currentTimeMillis()).apply();
            final boolean success=removed;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(()->completed.accept(success));
        });
    }

    static List<Item> match(Context c,String term,CancellationSignal signal){
        List<Item> out=new ArrayList<>();
        boolean phone=enabled(c,false),web=enabled(c,true);
        if(!phone&&!web||term.isEmpty()||term.startsWith("tag ")||term.length()>256
                )return out;
        String category=phone&&web?"1":phone?"kind='phone'":"kind!='phone'";
        String[] terms=term.split(" ");
        StringBuilder filter=new StringBuilder();
        ArrayList<String> args=new ArrayList<>();
        for(int i=0;i<Math.min(8,terms.length);i++){
            filter.append(" AND instr(term,?) > 0");
            args.add(terms[i]);
        }
        String ordering;
        if(SavedWebMatch.firstLetter(term)){
            // Apply the prefix filter before LIMIT, then choose the newest submissions.
            filter.setLength(0);
            args.clear();
            filter.append(" AND instr(term,?)=1");
            args.add(term);
            ordering="stamp DESC, kind, ident";
        }else{
            ordering="CASE WHEN term=? THEN 0 WHEN instr(term,?)=1 THEN 1 ELSE 2 END, stamp DESC";
            args.add(term);args.add(term);
        }
        synchronized(DB_LOCK){
        if(signal.isCanceled()||!c.getDatabasePath(DB).exists())return out;
        try(SearchArchive store=new SearchArchive(c);
            Cursor rows=store.getReadableDatabase().rawQuery(
                "SELECT kind,query,stamp FROM searches WHERE "+category+filter
                    +" ORDER BY "+ordering+" LIMIT "+DISPLAY_LIMIT,args.toArray(new String[0]),signal)){
            while(rows.moveToNext()){
                String kind=rows.getString(0),query=rows.getString(1);
                if(SavedWebMatch.rank(term,query)==SearchRank.NO_MATCH)continue;
                out.add(new Item(query,PHONE.equals(kind)?null:WebSearchPolicy.Engine.from(kind),rows.getLong(2)));
            }
        }catch(android.os.OperationCanceledException canceled){
            return out;
        }catch(RuntimeException unavailable){
            android.util.Log.w("EdgeSwitch","Could not read search archive: "+unavailable.getClass().getSimpleName());
        }}
        return out;
    }
}
