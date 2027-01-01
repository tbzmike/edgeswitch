package za.co.edgeswitch.sidebar;

/** Pure policy: bounded suspension uses elapsed time, not wall time. */
final class AppLockControlPolicy {
    static final long MAX_MS=30*60*1000L;
    static final int HISTORY_LIMIT=100;
    private AppLockControlPolicy(){}
    static long deadline(long now,int minutes){
        if(now<0||(minutes!=5&&minutes!=15&&minutes!=30))return 0;
        long duration=minutes*60_000L;
        if(now>Long.MAX_VALUE-duration)return 0;
        return now+duration;
    }
    static boolean active(long deadline,long now,boolean available,boolean interactive,boolean deviceSecure){
        return available&&interactive&&deviceSecure&&deadline>0&&now>=0&&deadline>now&&deadline-now<=MAX_MS;
    }
    static boolean groupAllows(java.util.Set<String> group,String key){
        return group!=null&&validPackage(key)&&group.contains(key);
    }
    static boolean allowedOutcome(String value){
        return "success".equals(value)||"cancel".equals(value)||"unavailable".equals(value)
            ||"failed".equals(value)||"suspended".equals(value)||"resumed".equals(value);
    }
    static boolean validPackage(String value){
        return value!=null&&value.length()<=255&&value.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+");
    }
}