package za.co.edgeswitch.sidebar;

import java.util.concurrent.TimeUnit;

final class NotificationArchiveInterval {
    static final int FIRST=1, LAST=12, DEFAULT=12;
    static final String PREF="automatic_interval_hours";
    private NotificationArchiveInterval(){}
    static boolean valid(int hours){return hours>=FIRST&&hours<=LAST;}
    static int normalized(int hours){return valid(hours)?hours:DEFAULT;}
    static long interval(int hours){return TimeUnit.HOURS.toMillis(normalized(hours));}
    static long flex(int hours){return TimeUnit.MINUTES.toMillis(5L*normalized(hours));}
    static String label(int hours){return hours==1?"1 hour":hours+" hours";}
    static boolean same(long existingInterval,long existingFlex,int hours){
        return existingInterval==interval(hours)&&existingFlex==flex(hours);
    }
}
