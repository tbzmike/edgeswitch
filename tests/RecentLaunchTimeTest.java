package za.co.edgeswitch.sidebar;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

public final class RecentLaunchTimeTest {
    private static void check(boolean b) { if(!b)throw new AssertionError(); }
    public static void main(String[] args) {
        long now=Instant.parse("2026-12-10T22:10:00Z").toEpochMilli();
        check(RecentLaunchTime.minutes(0,now)==RecentLaunchTime.UNKNOWN);
        check(RecentLaunchTime.minutes(now+1,now)==RecentLaunchTime.EXACT);
        check(RecentLaunchTime.minutes(now-59_999,now)==0);
        check(RecentLaunchTime.minutes(now-300_000,now)==5);
        check(RecentLaunchTime.minutes(now-3_599_999,now)==59);
        check(RecentLaunchTime.minutes(now-3_600_000,now)==RecentLaunchTime.EXACT);
        check(RecentLaunchTime.parse(Long.toString(now))==now);
        for(String invalid:new String[]{null,"","-5","32 1","9223372036854775808","not-set"})
            check(RecentLaunchTime.parse(invalid)==0);
        check(RecentLaunchTime.isKey(RecentLaunchTime.key("pkg/.Main")));
        check(!RecentLaunchTime.isKey("recent_time:"));
        ZoneId local=ZoneId.of("Africa/Johannesburg");
        check(RecentLaunchTime.day(now,local).equals(LocalDate.of(2026,12,11)));
        check(RecentLaunchTime.day(now-3_600_000,local).equals(LocalDate.of(2026,12,10)));
        System.out.println("PASS: unknown, just now, minutes, exact time threshold, timezone and timestamp validation.");
    }
}
