package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class UsageSessionsTest {
    private static void eq(Object actual,Object expected) {
        if(!expected.equals(actual)) throw new AssertionError(actual+" != "+expected);
    }
    public static void main(String[] args) {
        List<String> spans=new ArrayList<>();
        UsageSessions sessions=new UsageSessions((pkg,start,end)->spans.add(pkg+":"+start+":"+end));
        sessions.pause("no-start","X",1);
        sessions.resume("one","A",10);
        sessions.resume("one","A",11);
        sessions.resume("one","B",12);
        sessions.pause("one","A",13);
        sessions.pause("one","missing",14);
        eq(spans.size(),0);
        sessions.resume("two","Q",15);
        sessions.pause("one","B",18);
        sessions.pause("one","B",19);
        sessions.pause("two","Q",21);
        eq(spans,Arrays.asList("one:10:18","two:15:21"));
        sessions.resume("lost","L",30);
        sessions.reset();
        sessions.pause("lost","L",50);
        sessions.resume("screen","C",60);
        sessions.endAll(70);
        sessions.pause("screen","C",80);
        eq(spans,Arrays.asList("one:10:18","two:15:21","screen:60:70"));
        System.out.println("Android usage spans: duplicate events, overlapping activities, reboot and screen-off passed.");
    }
}
