package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;

/** Per-app Auto Freeze overrides, read on demand. No alarms or scheduled cleanup. */
final class FreezePause {
    static final int FIFTEEN_MINUTES=15, ONE_HOUR=60;
    static final long UNTIL_RESUME=Long.MAX_VALUE;

    private static SharedPreferences prefs(Context c){
        return c.getSharedPreferences("auto_freeze_pauses",Context.MODE_PRIVATE);
    }

    static long activeUntil(Context c,String pkg){
        long value=prefs(c).getLong(pkg,0);
        return activeUntil(value,System.currentTimeMillis());
    }

    static long activeUntil(long value,long now){
        return value>0&&(value==UNTIL_RESUME||value>now)?value:0;
    }

    static boolean active(Context c,String pkg){return activeUntil(c,pkg)!=0;}

    static long deadline(long now,int minutes){
        if(minutes!=FIFTEEN_MINUTES&&minutes!=ONE_HOUR)throw new IllegalArgumentException();
        return now+minutes*60_000L;
    }

    static void pause(Context c,String pkg,int minutes){
        prefs(c).edit().putLong(pkg,deadline(System.currentTimeMillis(),minutes)).apply();
    }

    static void pauseUntilResume(Context c,String pkg){
        prefs(c).edit().putLong(pkg,UNTIL_RESUME).apply();
    }

    static void resume(Context c,String pkg){prefs(c).edit().remove(pkg).apply();}

    private FreezePause(){}
}
