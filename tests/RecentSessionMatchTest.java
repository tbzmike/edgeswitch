package za.co.edgeswitch.sidebar;
import java.util.Arrays;
import java.util.Map;
final class RecentSessionMatchTest {
    public static void main(String[] args) {
        RecentSessionMatch m=new RecentSessionMatch(Arrays.asList(
                new RecentSessionMatch.Launch("app","viewer",10000),
                new RecentSessionMatch.Launch("item","viewer",19000),
                new RecentSessionMatch.Launch("other","settings",30000),
                new RecentSessionMatch.Launch("old","old",9000,true),
                new RecentSessionMatch.Launch("old-item","old",9000),
                new RecentSessionMatch.Launch("tie-a","ambiguous",41000),
                new RecentSessionMatch.Launch("tie-b","ambiguous",41000)));
        UsageSessions sessions=new UsageSessions(m::span);
        sessions.resume("viewer","First",9900);
        sessions.resume("viewer","Second",11000);
        sessions.pause("viewer","First",11200);
        sessions.pause("viewer","Second",14000);
        sessions.resume("viewer","Shortcut",19700);
        sessions.endAll(23100);
        sessions.resume("settings","Page",30700); // no observed end
        sessions.resume("old","Later",17999);
        sessions.pause("old","Later",25000);
        m.span("ambiguous",41000,45000);
        Map<String,Long> got=m.results();
        if(got.size()!=3||!Long.valueOf(-7001L).equals(got.get("old"))||got.containsKey("old-item")||!Long.valueOf(4100).equals(got.get("app"))
                ||!Long.valueOf(3400).equals(got.get("item"))) throw new AssertionError(got);
        System.out.println("PASS: match completed foreground spans to app and item launches; skip open, unrelated and ambiguous spans.");
    }
}
