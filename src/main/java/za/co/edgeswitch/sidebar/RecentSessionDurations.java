package za.co.edgeswitch.sidebar;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Build;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/** One bounded read when Recents becomes visible. No listener, timer, or disk writes. */
final class RecentSessionDurations {
    static final long LOOKBACK=3L*24*60*60*1000;
    private static final int MAX_EVENTS=120000;
    static Map<String,Long> read(Context context,List<RecentSessionMatch.Launch> launches,long now) {
        if(launches.isEmpty()||!AndroidUsageSnapshot.allowed(context)) return Collections.emptyMap();
        UsageStatsManager manager=context.getSystemService(UsageStatsManager.class);
        if(manager==null)return Collections.emptyMap();
        long start=now;
        java.util.Set<String> packages=new java.util.HashSet<>();
        for(RecentSessionMatch.Launch launch:launches){
            packages.add(launch.pkg);
            if(launch.allowAppFallback)start=now-LOOKBACK;
            else start=Math.min(start,launch.at-RecentSessionMatch.BEFORE);
        }
        start=Math.max(now-LOOKBACK,start);
        if(start>=now)return Collections.emptyMap();
        RecentSessionMatch match=new RecentSessionMatch(launches);
        UsageSessions sessions=new UsageSessions(match::span);
        try {
            UsageEvents events=Build.VERSION.SDK_INT>=35
                    ?manager.queryEvents(new android.app.usage.UsageEventsQuery.Builder(start,now)
                        .setEventTypes(UsageEvents.Event.ACTIVITY_RESUMED,UsageEvents.Event.ACTIVITY_PAUSED,
                                UsageEvents.Event.ACTIVITY_STOPPED,UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                                UsageEvents.Event.KEYGUARD_SHOWN,UsageEvents.Event.DEVICE_SHUTDOWN,
                                UsageEvents.Event.DEVICE_STARTUP).build())
                    :manager.queryEvents(start,now);
            UsageEvents.Event event=new UsageEvents.Event();
            int count=0;
            long latest=start;
            while(events!=null&&events.hasNextEvent()&&events.getNextEvent(event)) {
                if(Thread.currentThread().isInterrupted()||++count>MAX_EVENTS)return Collections.emptyMap();
                long time=event.getTimeStamp();
                if(time<latest||time>now)continue;
                latest=time;
                switch(event.getEventType()){
                    case UsageEvents.Event.ACTIVITY_RESUMED:
                        if(packages.contains(event.getPackageName()))sessions.resume(event.getPackageName(),event.getClassName(),time);break;
                    case UsageEvents.Event.ACTIVITY_PAUSED:
                    case UsageEvents.Event.ACTIVITY_STOPPED:
                        sessions.pause(event.getPackageName(),event.getClassName(),time);break;
                    case UsageEvents.Event.SCREEN_NON_INTERACTIVE:
                    case UsageEvents.Event.KEYGUARD_SHOWN:
                    case UsageEvents.Event.DEVICE_SHUTDOWN:
                        sessions.endAll(time);break;
                    case UsageEvents.Event.DEVICE_STARTUP:
                        sessions.reset();break;
                }
            }
        } catch(RuntimeException deniedOrUnavailable) {return Collections.emptyMap();}
        return AndroidUsageSnapshot.allowed(context)?match.results():Collections.emptyMap();
    }
}
