package za.co.edgeswitch.sidebar;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteCantOpenDatabaseException;
import android.database.sqlite.SQLiteDatabaseCorruptException;
import android.database.sqlite.SQLiteDiskIOException;
import android.database.sqlite.SQLiteFullException;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteDatabase;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

final class NotificationArchiveStore {
    static final ExecutorService WORK=new ThreadPoolExecutor(0,1,10,TimeUnit.SECONDS,
            new LinkedBlockingQueue<Runnable>());
    static final int PAGE=100;
    static final String AUTO="auto", POWER="import_on_power", LAST="last_nonempty_read", STATUS="status";
    private static final int MANUAL=0, TIMER=1, CONNECT=2;
    private static final Object LOCK=new Object();
    static final String PAUSED="auto_import_paused";
    private static int generation, backgroundGeneration, liveGeneration;
    static final String LIVE="live_opt_in", LIVE_LAST="live_last", LIVE_STATUS="live_status";
    static boolean liveEnabled(Context c){return prefs(c).getBoolean(LIVE,false);}
    static long lastLive(Context c){return prefs(c).getLong(LIVE_LAST,0);}
    static boolean liveOptIn(Context c,boolean on){
        synchronized(LOCK){
            liveGeneration++;
            return prefs(c).edit().putBoolean(LIVE,on).remove(LIVE_STATUS).commit();
        }
    }
    static int liveToken(Context c){
        synchronized(LOCK){return liveEnabled(c)?liveGeneration:-1;}
    }
    static void saveLive(Context c,List<NotificationArchiveWire.Row> rows,int token){
        synchronized(LOCK){
            if(token<0||token!=liveGeneration||!liveEnabled(c)||!LiveNotificationArchive.granted(c))return;
            long now=System.currentTimeMillis();
            try(SQLiteDatabase db=open(c)){
                int saved=0;
                db.beginTransaction();
                try{
                    prune(db,now);
                    for(NotificationArchiveWire.Row row:rows){
                        if(!NotificationArchivePolicy.accept(0,row.user,row.time,now))continue;
                        ContentValues record=new ContentValues();
                        record.put("id",identity(row,0));record.put("posted",row.time);
                        record.put("pkg",row.pkg);record.put("title",row.title);record.put("body",row.body);
                        if(db.insertWithOnConflict("history",null,record,SQLiteDatabase.CONFLICT_IGNORE)!=-1)saved++;
                    }
                    db.setTransactionSuccessful();
                }finally{db.endTransaction();}
                if(saved>0)prefs(c).edit().putLong(LIVE_LAST,now).remove(LIVE_STATUS).apply();
            }catch(RuntimeException error){
                prefs(c).edit().putString(LIVE_STATUS,"Couldn’t save a new notification on this phone.").apply();
            }
        }
    }

    static boolean timedEnabled(Context c) {
        return !prefs(c).getBoolean(PAUSED,false)&&prefs(c).getBoolean(AUTO,false);
    }

    static boolean powerEnabled(Context c) {
        return !prefs(c).getBoolean(PAUSED,false)&&prefs(c).getBoolean(POWER,false);
    }

    static boolean automaticEnabled(Context c) {
        return timedEnabled(c)||powerEnabled(c);
    }

    static boolean setAutomaticEnabled(Context c,boolean enabled) {
        synchronized(LOCK) {
            SharedPreferences p=prefs(c);
            if(!enabled) {
                if(!p.edit().putBoolean(PAUSED,true).commit())return false;
                backgroundGeneration++;
                NotificationArchiveSchedule.update(c,false);
                return true;
            }
            if(!NotificationArchiveImport.supported()||last(c)==0)return false;
            boolean timer=p.getBoolean(AUTO,false);
            boolean needsTimer=timer||!p.getBoolean(POWER,false);
            if(needsTimer&&!NotificationArchiveSchedule.update(c,true))return false;
            if(p.edit().putBoolean(PAUSED,false).putBoolean(AUTO,needsTimer).commit())return true;
            NotificationArchiveSchedule.update(c,timedEnabled(c));
            return false;
        }
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("notification_archive_local",Context.MODE_PRIVATE);
    }

    static boolean setAutomatic(Context c,boolean on) {
        synchronized(LOCK) {
            if(!on) generation++;
            if(on && (!NotificationArchiveImport.supported()||prefs(c).getLong(LAST,0)==0))
                return false;
            if(!prefs(c).edit().putBoolean(AUTO,on).commit()) return false;
            if(NotificationArchiveSchedule.update(c,timedEnabled(c))) return true;
            prefs(c).edit().putBoolean(AUTO,false).commit();
            return false;
        }
    }

    static int intervalHours(Context c) {
        return NotificationArchiveInterval.normalized(prefs(c).getInt(
                NotificationArchiveInterval.PREF,NotificationArchiveInterval.DEFAULT));
    }

    static boolean setIntervalHours(Context c,int hours) {
        if(!NotificationArchiveInterval.valid(hours))return false;
        synchronized(LOCK) {
            SharedPreferences p=prefs(c);
            int before=intervalHours(c);
            if(!p.edit().putInt(NotificationArchiveInterval.PREF,hours).commit())return false;
            if(!timedEnabled(c)||NotificationArchiveSchedule.update(c,true))return true;
            // A failed replacement should leave the old cadence, rather than claim a new one.
            p.edit().putInt(NotificationArchiveInterval.PREF,before).commit();
            NotificationArchiveSchedule.update(c,true);
            return false;
        }
    }

    static boolean setPower(Context c,boolean on) {
        synchronized(LOCK){
            if(on&&(!NotificationArchiveImport.supported()||last(c)==0))return false;
            return prefs(c).edit().putBoolean(POWER,on).commit();
        }
    }

    static long last(Context c) {return prefs(c).getLong(LAST,0);}

    static void readAndSave(Context c,boolean auto) {read(c,auto?TIMER:MANUAL);}
    static void readOnPower(Context c) {read(c,CONNECT);}

    private static boolean allowed(Context c,int trigger) {
        if(trigger==MANUAL)return true;
        if(trigger==TIMER)return timedEnabled(c);
        return powerEnabled(c);
    }

    private static void read(Context c,int trigger) {
        final int start, backgroundStart;
        synchronized(LOCK) {
            if(!allowed(c,trigger))return;
            start=generation;
            backgroundStart=backgroundGeneration;
        }
        List<NotificationArchiveWire.Row> rows=null;
        try {rows=NotificationArchiveImport.read(c);}
        catch(InterruptedException e){Thread.currentThread().interrupt();return;}
        catch(Exception | LinkageError e){/* no private diagnostics */}
        synchronized(LOCK) {
            if(start!=generation||(trigger!=MANUAL&&backgroundStart!=backgroundGeneration)||
                    Thread.currentThread().isInterrupted()||
                    !allowed(c,trigger))return;
            if(rows==null){
                SharedPreferences.Editor status=prefs(c).edit().putString(STATUS,
                        trigger==MANUAL?"Couldn’t read Android history. You can use Live capture for new notifications.":(trigger==CONNECT
                                ?"Power imports paused after a failed Android history read. Check Magisk access."
                                :"Timed imports paused after a failed Android history read. Check Magisk access."));
                if(trigger==TIMER)status.putBoolean(AUTO,false);
                if(trigger==CONNECT)status.putBoolean(POWER,false);
                status.apply();
                if(trigger==TIMER)NotificationArchiveSchedule.update(c,false);
                return;
            }
            long now=System.currentTimeMillis();
            try (SQLiteDatabase db=open(c)) {
                db.beginTransaction();
                int added=0;
                try {
                    prune(db,now);
                    Map<String,Integer> seen=new HashMap<>();
                    for(NotificationArchiveWire.Row r:rows) {
                        if(!NotificationArchivePolicy.accept(0,r.user,r.time,now))continue;
                        String key=identity(r,0);
                        int n=seen.getOrDefault(key,0);seen.put(key,n+1);
                        ContentValues values=new ContentValues();
                        values.put("id",n==0?key:identity(r,n));values.put("posted",r.time);
                        values.put("pkg",r.pkg);values.put("title",r.title);values.put("body",r.body);
                        if(db.insertWithOnConflict("history",null,values,SQLiteDatabase.CONFLICT_IGNORE)!=-1)added++;
                    }
                    db.setTransactionSuccessful();
                } finally {db.endTransaction();}
                SharedPreferences.Editor status=prefs(c).edit();
                if(rows.isEmpty())status.putString(STATUS,"No readable entries. Turn on Android Notification history and post a test notification.");
                else status.putLong(LAST,now).putString(STATUS,added+" new saved • "+rows.size()+" read");
                status.apply();
            } catch(RuntimeException failed) {
                prefs(c).edit().putString(STATUS,"Couldn’t save local archive ["+storageCode(failed)+
                        "]. Android returned "+rows.size()+" entries.").apply();
            }
        }
    }

    private static String identity(NotificationArchiveWire.Row r, int n) {
        return NotificationArchivePolicy.id(r.user,r.uid,r.time,r.pkg,r.channel,r.title,r.body,n);
    }

    static List<NotificationArchiveWire.Row> page(Context c,int index,String query) {
        List<NotificationArchiveWire.Row> result=new ArrayList<>();
        synchronized(LOCK) {
            try(SQLiteDatabase db=open(c)) {
                prune(db,System.currentTimeMillis());
                String[] tokens=NotificationArchivePresentation.terms(query);
                String[] args=java.util.Arrays.copyOf(tokens,tokens.length+2);
                args[tokens.length]=String.valueOf(PAGE+1);
                args[tokens.length+1]=String.valueOf((long)PAGE*Math.max(0,index));
                java.util.Set<String> hidden=new java.util.HashSet<>();
                if(AppLockConfig.hideNotifications(c)){
                    try(Cursor packages=db.rawQuery("SELECT DISTINCT pkg FROM history",null)){
                        while(packages.moveToNext()){
                            String pkg=packages.getString(0);
                            if(AppLockController.suppressNotification(c,pkg))hidden.add(pkg);
                        }
                    }
                }
                try(Cursor cursor=db.rawQuery(NotificationArchivePresentation.searchSql(tokens.length,hidden),args)) {
                    while(cursor.moveToNext()) result.add(new NotificationArchiveWire.Row(
                            0,0,cursor.getLong(0),cursor.getString(1),null,cursor.getString(2),cursor.getString(3)));
                }
            }
        }
        return result;
    }

    static void writeBackup(Context c,OutputStream target)throws IOException {
        synchronized(LOCK){
            long cutoff=System.currentTimeMillis()-NotificationArchivePolicy.RETENTION_MS;
            try(SQLiteDatabase db=open(c);
                    Cursor rows=db.rawQuery("SELECT id,posted,pkg,title,body FROM history "
                            +"WHERE posted > ? ORDER BY posted DESC,id DESC",
                            new String[]{Long.toString(cutoff)})){
                BackupArchive.Writer archive=new BackupArchive.Writer(target);
                while(rows.moveToNext())archive.row(new BackupArchive.Row(rows.getString(0),
                        rows.getLong(1),rows.getString(2),rows.getString(3),rows.getString(4)));
                archive.finish();
            }
        }
    }

    static int mergeBackup(Context c,InputStream source)throws IOException {
        synchronized(LOCK){
            long now=System.currentTimeMillis();
            try(SQLiteDatabase db=open(c)){
                db.beginTransaction();
                int[] added={0};
                try{
                    BackupArchive.read(source,row->{
                        if(!NotificationArchivePolicy.accept(0,0,row.posted,now))return;
                        ContentValues values=new ContentValues();
                        values.put("id",row.id);values.put("posted",row.posted);values.put("pkg",row.pkg);
                        values.put("title",row.title);values.put("body",row.body);
                        // Existing rows win, including live imports newer than this backup.
                        if(db.insertWithOnConflict("history",null,values,SQLiteDatabase.CONFLICT_IGNORE)!=-1)
                            added[0]++;
                    });
                    db.setTransactionSuccessful();
                }finally{db.endTransaction();}
                return added[0];
            }
        }
    }

    static void clear(Context c) {
        synchronized(LOCK) {
            setAutomatic(c,false);
            setPower(c,false);
            LiveNotificationArchive.set(c,false);
            try(SQLiteDatabase db=open(c)){db.execSQL("DELETE FROM history");}
            prefs(c).edit().remove(LAST).remove(STATUS).remove(PAUSED).remove(LIVE_LAST).remove(LIVE_STATUS).putBoolean(AUTO,false).commit();
        }
    }

    private static void prune(SQLiteDatabase db,long now) {
        if(now>=NotificationArchivePolicy.RETENTION_MS) db.delete("history","posted <= ?",
                new String[]{Long.toString(now-NotificationArchivePolicy.RETENTION_MS)});
    }

    static String storageCode(RuntimeException e) {
        if(e instanceof SQLiteFullException)return "FULL";
        if(e instanceof SQLiteCantOpenDatabaseException)return "OPEN";
        if(e instanceof SQLiteDatabaseCorruptException)return "CORRUPT";
        if(e instanceof SQLiteDiskIOException)return "DISK";
        if(e instanceof SQLiteException)return "SQL";
        if(e instanceof SecurityException)return "PERMISSION";
        return "STORE";
    }

    private static SQLiteDatabase open(Context c) {
        SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(
                new File(c.getNoBackupFilesDir(),"edgeswitch-notification-archive.db"),null);
        try {
            // secure_delete returns a value. Query it on the primary connection rather
            // than passing it to execSQL, which rejects result rows on this Android path.
            db.beginTransaction();
            try {
                long policy=DatabaseUtils.longForQuery(db,"PRAGMA secure_delete=ON",null);
                if(policy!=1)throw new SQLiteException("Archive secure deletion unavailable");
                db.execSQL("CREATE TABLE IF NOT EXISTS history(id TEXT PRIMARY KEY NOT NULL, "
                        +"posted INTEGER NOT NULL, pkg TEXT NOT NULL, title TEXT, body TEXT)");
                db.execSQL("CREATE INDEX IF NOT EXISTS history_order ON history(posted DESC,id DESC)");
                db.setTransactionSuccessful();
            } finally {db.endTransaction();}
            return db;
        } catch(RuntimeException e){db.close();throw e;}
    }
}
