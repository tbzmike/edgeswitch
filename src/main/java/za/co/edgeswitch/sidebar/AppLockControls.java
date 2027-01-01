package za.co.edgeswitch.sidebar;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Independent, in-process security controls. Suspension is never written to disk.
 * Only trusted, owner-authenticated UI may call suspend()/clearHistory().
 * The service must call setProtectionAvailable(false) when rules or detection are absent.
 */
final class AppLockControls {
    private static final String HISTORY="private_app_lock_history";
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static volatile long until;
    // null means an explicitly authenticated all-app suspension; otherwise exact whole-app packages.
    private static volatile java.util.Set<String> group;
    private static volatile boolean available;
    private static Runnable listener;
    private static Context receiverContext;
    private static boolean receiverRegistered;
    private static final Runnable EXPIRY=()->{
        if(until>0&&SystemClock.elapsedRealtime()>=until)clearSuspension();
    };
    private static final BroadcastReceiver SCREEN_OFF=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(Intent.ACTION_SCREEN_OFF.equals(i.getAction()))clearSuspension();
        }
    };

    private AppLockControls(){}
    static void setStateListener(Runnable callback){
        onMain(()->listener=callback);
    }
    static void setProtectionAvailable(boolean value){
        available=value;
        if(!value)clearSuspension();
    }
    static boolean protectionAvailable(){return available;}
    private static boolean interactive(Context c){
        PowerManager pm=c.getSystemService(PowerManager.class);
        return pm!=null&&pm.isInteractive();
    }
    private static boolean unlockedSecure(Context c){
        KeyguardManager kg=c.getSystemService(KeyguardManager.class);
        return kg!=null&&kg.isDeviceSecure()&&!kg.isDeviceLocked();
    }
    static boolean sessionActive(Context c){
        long d=until;
        if(d==0)return false;
        boolean active=AppLockControlPolicy.active(d,SystemClock.elapsedRealtime(),available,interactive(c),unlockedSecure(c));
        if(!active)clearSuspension();
        return active;
    }
    static boolean suspended(Context c){return sessionActive(c)&&group==null;}
    static boolean unlockedFor(Context c,String key){
        java.util.Set<String> exact=group;
        return exact!=null&&sessionActive(c)&&group==exact&&AppLockControlPolicy.groupAllows(exact,key);
    }
    static int groupCount(Context c){java.util.Set<String> exact=group;return exact!=null&&sessionActive(c)?exact.size():0;}
    static int remainingMinutes(Context c){
        return sessionActive(c)?(int)Math.max(1,(until-SystemClock.elapsedRealtime()+59_999L)/60_000L):0;
    }
    /** Main-thread only. Call after the OS successfully authenticated the owner. */
    static boolean suspend(Context c,int minutes){return begin(c,minutes,null);}
    static boolean unlockGroup(Context c,int minutes,java.util.Set<String> requested){
        if(requested==null||requested.isEmpty())return false;
        java.util.Set<String> valid=AppLockConfig.validApps(c,AppLockConfig.excluded(c));
        java.util.Set<String> selected=new java.util.HashSet<>(requested);selected.retainAll(valid);
        if(selected.isEmpty()||selected.size()!=requested.size())return false;
        return begin(c,minutes,java.util.Collections.unmodifiableSet(selected));
    }
    private static boolean begin(Context c,int minutes,java.util.Set<String> exact){
        if(Looper.myLooper()!=Looper.getMainLooper()||!available||!interactive(c)||!unlockedSecure(c))return false;
        long now=SystemClock.elapsedRealtime(), deadline=AppLockControlPolicy.deadline(now,minutes);
        if(deadline==0)return false;
        Context app=c.getApplicationContext();
        if(app==null)return false;
        if(!receiverRegistered){
            try{
                IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
                if(Build.VERSION.SDK_INT>=33)app.registerReceiver(SCREEN_OFF,filter,Context.RECEIVER_NOT_EXPORTED);
                else app.registerReceiver(SCREEN_OFF,filter);
                receiverContext=app;receiverRegistered=true;
            }catch(RuntimeException e){return false;}
        }
        if(!interactive(app)||!unlockedSecure(app)||!available){
            until=0;group=null;cleanUp();return false;
        }
        group=exact;until=deadline;
        MAIN.removeCallbacks(EXPIRY);
        MAIN.postDelayed(EXPIRY,Math.max(1,deadline-SystemClock.elapsedRealtime()));
        record(app,app.getPackageName(),"suspended");
        changed();
        return true;
    }
    static void clearSuspension(){
        if(Looper.myLooper()!=Looper.getMainLooper()){
            MAIN.post(AppLockControls::clearSuspension);return;
        }
        long old=until;
        until=0;group=null;
        Context app=receiverContext;
        cleanUp();
        if(old>0){
            if(app!=null)record(app,app.getPackageName(),"resumed");
            changed();
        }
    }
    private static void cleanUp(){
        MAIN.removeCallbacks(EXPIRY);
        if(receiverRegistered&&receiverContext!=null){
            try{receiverContext.unregisterReceiver(SCREEN_OFF);}catch(RuntimeException ignored){}
        }
        receiverRegistered=false;receiverContext=null;
    }
    private static void changed(){
        Runnable callback=listener;
        if(callback!=null)MAIN.post(callback);
    }
    private static void onMain(Runnable work){
        if(Looper.myLooper()==Looper.getMainLooper())work.run();else MAIN.post(work);
    }
    private static SharedPreferences historyPrefs(Context c){
        return c.getSharedPreferences(HISTORY,Context.MODE_PRIVATE);
    }
    private static JSONArray read(SharedPreferences p){
        try{return new JSONArray(p.getString("events","[]"));}
        catch(Exception malformed){return new JSONArray();}
    }
    /** Metadata only; caller must never pass class names, screen titles, URLs or message text. */
    static synchronized void record(Context c,String pkg,String outcome){
        if(!AppLockControlPolicy.validPackage(pkg)||!AppLockControlPolicy.allowedOutcome(outcome))return;
        SharedPreferences p=historyPrefs(c);
        JSONArray prior=read(p),next=new JSONArray();
        try{
            for(int i=Math.max(0,prior.length()-AppLockControlPolicy.HISTORY_LIMIT+1);i<prior.length();i++){
                JSONObject row=prior.optJSONObject(i);
                if(row!=null&&AppLockControlPolicy.validPackage(row.optString("package"))
                        &&AppLockControlPolicy.allowedOutcome(row.optString("outcome"))&&row.optLong("time",0)>0)
                    next.put(new JSONObject().put("time",row.optLong("time")).put("package",row.optString("package")).put("outcome",row.optString("outcome")));
            }
            next.put(new JSONObject().put("time",System.currentTimeMillis()).put("package",pkg).put("outcome",outcome));
            p.edit().putString("events",next.toString()).apply();
        }catch(Exception ignored){}
    }
    static final class Event {
        final long time;final String pkg,outcome;
        Event(long time,String pkg,String outcome){this.time=time;this.pkg=pkg;this.outcome=outcome;}
    }
    /** Read only after owner authentication; history is private and excluded from backup/export. */
    static synchronized List<Event> history(Context c){
        JSONArray rows=read(historyPrefs(c));
        ArrayList<Event> result=new ArrayList<>();
        for(int i=Math.max(0,rows.length()-AppLockControlPolicy.HISTORY_LIMIT);i<rows.length();i++){
            JSONObject o=rows.optJSONObject(i);
            if(o==null)continue;
            String pkg=o.optString("package"),outcome=o.optString("outcome");
            long t=o.optLong("time",0);
            if(t>0&&AppLockControlPolicy.validPackage(pkg)&&AppLockControlPolicy.allowedOutcome(outcome))
                result.add(new Event(t,pkg,outcome));
        }
        Collections.reverse(result);return result;
    }
    static synchronized void clearHistory(Context c){historyPrefs(c).edit().remove("events").apply();}
}