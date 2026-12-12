package za.co.edgeswitch.sidebar;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Match a completed foreground span to at most one EdgeSwitch launch. */
final class RecentSessionMatch {
    static final long BEFORE=4000L, AFTER=8000L;
    static final class Launch {
        final String key, pkg;
        final long at;
        final boolean allowAppFallback;
        Launch(String key,String pkg,long at) { this(key,pkg,at,false); }
        Launch(String key,String pkg,long at,boolean allowAppFallback) {
            this.key=key; this.pkg=pkg; this.at=at; this.allowAppFallback=allowAppFallback;
        }
    }
    private final Map<String,List<Launch>> launches=new HashMap<>();
    private final Map<String,long[]> latest=new HashMap<>();
    private final Map<String,Long> distance=new HashMap<>();
    private final Map<String,Long> durations=new HashMap<>();
    RecentSessionMatch(List<Launch> input) {
        for(Launch launch:input)
            launches.computeIfAbsent(launch.pkg,k->new java.util.ArrayList<>()).add(launch);
    }
    void span(String pkg,long start,long end) {
        List<Launch> options=launches.get(pkg);
        if(options==null||end<=start)return;
        long[] old=latest.get(pkg);
        if(old==null||end>old[0])latest.put(pkg,new long[]{end,end-start});
        Launch best=null;
        long closest=Long.MAX_VALUE;
        boolean tied=false;
        for(Launch launch:options) {
            long delta=start-launch.at;
            if(delta< -BEFORE||delta>AFTER||end<launch.at)continue;
            long d=Math.abs(delta);
            if(d<closest){best=launch;closest=d;tied=false;}
            else if(d==closest)tied=true;
        }
        if(best==null||tied||closest>=distance.getOrDefault(best.key,Long.MAX_VALUE))return;
        distance.put(best.key,closest);
        durations.put(best.key,end-start);
    }
    Map<String,Long> results(){
        Map<String,Long> result=new HashMap<>(durations);
        for(List<Launch> options:launches.values())for(Launch launch:options) {
            long[] span=latest.get(launch.pkg);
            // Negative marks app-only fallback, not the duration of that exact launch.
            if(launch.allowAppFallback&&span!=null)result.putIfAbsent(launch.key,-span[1]);
        }
        return result;
    }
}
