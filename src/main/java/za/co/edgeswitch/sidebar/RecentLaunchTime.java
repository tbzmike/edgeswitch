package za.co.edgeswitch.sidebar;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Timestamp for the same successful launch event that creates a Recent entry. */
final class RecentLaunchTime {
    private static final String PREFIX="recent_time:";
    static final int UNKNOWN=-2, EXACT=-1;
    private RecentLaunchTime() {}
    static String key(String entry) { return PREFIX+entry; }
    static boolean isKey(String key) {
        return key!=null&&key.startsWith(PREFIX)&&key.length()>PREFIX.length();
    }
    static long parse(String stored) {
        if(stored==null||stored.isEmpty()||stored.length()>15)return 0;
        for(int i=0;i<stored.length();i++)
            if(stored.charAt(i)<'0'||stored.charAt(i)>'9')return 0;
        return Long.parseLong(stored);
    }
    static int minutes(long launched,long now) {
        if(launched<=0)return UNKNOWN;
        if(launched>now)return EXACT;
        long whole=(now-launched)/60_000;
        return whole<60?(int)whole:EXACT;
    }
    static LocalDate day(long epoch,ZoneId zone) {return Instant.ofEpochMilli(epoch).atZone(zone).toLocalDate();}
}
