package za.co.edgeswitch.sidebar;

public final class PolicyTest {
    private static void equal(long actual,long expected){
        if(actual!=expected)throw new AssertionError(actual+" != "+expected);
    }

    public static void main(String[] args){
        long now=1_800_000_000_000L;
        long shortEnd=FreezePause.deadline(now,FreezePause.FIFTEEN_MINUTES);
        long longEnd=FreezePause.deadline(now,FreezePause.ONE_HOUR);
        equal(shortEnd,now+900_000L);
        equal(longEnd,now+3_600_000L);
        equal(FreezePause.activeUntil(0,now),0);
        equal(FreezePause.activeUntil(-1,now),0);
        equal(FreezePause.activeUntil(shortEnd,shortEnd-1),shortEnd);
        equal(FreezePause.activeUntil(shortEnd,shortEnd),0);
        equal(FreezePause.activeUntil(longEnd,longEnd-1),longEnd);
        equal(FreezePause.activeUntil(longEnd,longEnd+1),0);
        equal(FreezePause.activeUntil(FreezePause.UNTIL_RESUME,longEnd),FreezePause.UNTIL_RESUME);
        System.out.println("PASS: per-app pause durations expire at their exact deadline, and indefinite pause does not expire.");
    }
}
