package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Builds app-level foreground spans from Android's retained activity events. */
final class UsageSessions {
    interface Sink { void span(String pkg,long start,long end); }
    private static final class Active {
        final long start;
        final Set<String> activities=new HashSet<>();
        Active(long start) { this.start=start; }
    }
    private final Map<String,Active> active=new HashMap<>();
    private final Sink sink;
    UsageSessions(Sink sink) { this.sink=sink; }
    void resume(String pkg,String activity,long time) {
        if(pkg==null || pkg.isEmpty()) return;
        Active a=active.get(pkg);
        if(a==null) { a=new Active(time); active.put(pkg,a); }
        a.activities.add(activity);
    }
    void pause(String pkg,String activity,long time) {
        Active a=active.get(pkg);
        if(a==null || !a.activities.remove(activity) || !a.activities.isEmpty()) return;
        close(pkg,time);
    }
    void reset() { active.clear(); }
    void endAll(long time) {
        for(String pkg:new ArrayList<>(active.keySet())) close(pkg,time);
    }
    private void close(String pkg,long time) {
        Active a=active.remove(pkg);
        if(time>a.start) sink.span(pkg,a.start,time);
    }
}
