package za.co.edgeswitch.sidebar;

import android.app.AppOpsManager;
import android.app.usage.EventStats;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Process;
import android.os.UserManager;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Read-only, in-memory data pulled only by the foreground viewer's Refresh button. */
final class AndroidUsageSnapshot {
    static final String KIND_APP_USAGE="APP_USAGE", KIND_SCREEN_ON="SCREEN_ON",
            KIND_SCREEN_OFF="SCREEN_OFF", KIND_LOCKED="LOCKED", KIND_UNLOCKED="UNLOCKED",
            KIND_INSTALLED="INSTALLED", KIND_UPDATED="UPDATED", KIND_UNINSTALLED="UNINSTALLED",
            KIND_APP_INTERACTION="APP_INTERACTION", KIND_SHORTCUT="SHORTCUT", KIND_DEVICE_BOOT="DEVICE_BOOT";
    private static final int MAX_EXACT=30000, MAX_DAILY=50000;
    final long now;
    final List<TimelineEntry> exact=new ArrayList<>(), daily=new ArrayList<>(), installs=new ArrayList<>();
    final Map<String,PackageState> packages=new HashMap<>();
    final List<ScreenTotal> screens=new ArrayList<>();
    boolean limited;
    private AndroidUsageSnapshot(long now) { this.now=now; }

    static long dayAt(long now,int daysAgo) {
        ZoneId zone=ZoneId.systemDefault();
        return Instant.ofEpochMilli(now).atZone(zone).toLocalDate().minusDays(daysAgo)
                .atStartOfDay(zone).toInstant().toEpochMilli();
    }
    static long startOfDay(long now){return dayAt(now,0);}
    static boolean allowed(Context c) {
        AppOpsManager ops=c.getSystemService(AppOpsManager.class);
        UserManager users=c.getSystemService(UserManager.class);
        try {
            return ops!=null && users!=null && users.isUserUnlocked() &&
                    (Build.VERSION.SDK_INT>=29
                    ? ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),c.getPackageName())
                    : ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),c.getPackageName()))
                    ==AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException unavailable) { return false; }
    }

    static AndroidUsageSnapshot read(Context context) throws InterruptedException {
        if(!allowed(context)) throw new SecurityException("Usage access not granted");
        long now=System.currentTimeMillis();
        long since=dayAt(now,364);
        AndroidUsageSnapshot out=new AndroidUsageSnapshot(now);
        UsageStatsManager manager=context.getSystemService(UsageStatsManager.class);
        if(manager==null) throw new IllegalStateException("Usage service unavailable");
        PackageManager pm=context.getPackageManager();
        for(PackageInfo info:pm.getInstalledPackages(0)) {
            check();
            if(info.applicationInfo==null) continue;
            PackageState state=state(pm,info);
            out.packages.put(info.packageName,state);
            if(state.firstInstallMs>=since && state.firstInstallMs<=now)
                out.installs.add(out.entry(KIND_INSTALLED,info.packageName,state.firstInstallMs,state.firstInstallMs));
            if(state.lastUpdateMs>state.firstInstallMs && state.lastUpdateMs>=since && state.lastUpdateMs<=now)
                out.installs.add(out.entry(KIND_UPDATED,info.packageName,state.lastUpdateMs,state.lastUpdateMs));
        }
        List<UsageStats> totals=manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY,since,now);
        if(totals!=null) {
            totals=new ArrayList<>(totals);
            totals.sort(Comparator.comparingLong(UsageStats::getFirstTimeStamp).reversed());
            for(UsageStats total:totals) {
                check();
                if(out.daily.size()>=MAX_DAILY) { out.limited=true; break; }
                if(total.getTotalTimeInForeground()<=0L || total.getPackageName()==null) continue;
                long day=startOfDay(total.getFirstTimeStamp());
                if(day<since || day>now) continue;
                out.ensurePackage(pm,total.getPackageName());
                TimelineEntry row=out.entry("APP_DAILY_USAGE",total.getPackageName(),day,day);
                row.durationMs=total.getTotalTimeInForeground();
                row.lastUsedMs=Math.min(now,total.getLastTimeUsed());
                out.daily.add(row);
            }
        }
        List<EventStats> screen=manager.queryEventStats(UsageStatsManager.INTERVAL_DAILY,since,now);
        if(screen!=null) for(EventStats stat:screen) {
            check();
            long day=startOfDay(stat.getFirstTimeStamp());
            if(day>=since && day<=now)
                out.screens.add(new ScreenTotal(day,stat.getEventType(),stat.getTotalTime(),stat.getCount()));
        }

        long eventStart=dayAt(now,7);
        UsageEvents events;
        if(Build.VERSION.SDK_INT>=35) {
            // Ask Android for only types this viewer needs, never query notification contents.
            android.app.usage.UsageEventsQuery query=new android.app.usage.UsageEventsQuery.Builder(eventStart,now)
                    .setEventTypes(UsageEvents.Event.ACTIVITY_RESUMED,UsageEvents.Event.ACTIVITY_PAUSED,
                            UsageEvents.Event.ACTIVITY_STOPPED,UsageEvents.Event.SCREEN_INTERACTIVE,
                            UsageEvents.Event.SCREEN_NON_INTERACTIVE,UsageEvents.Event.KEYGUARD_SHOWN,
                            UsageEvents.Event.KEYGUARD_HIDDEN,UsageEvents.Event.DEVICE_STARTUP,
                            UsageEvents.Event.DEVICE_SHUTDOWN,UsageEvents.Event.USER_INTERACTION,
                            UsageEvents.Event.SHORTCUT_INVOCATION).build();
            events=manager.queryEvents(query);
        } else events=manager.queryEvents(eventStart,now);
        UsageSessions active=new UsageSessions((pkg,start,end)->out.add(out.entry(KIND_APP_USAGE,pkg,start,end)));
        UsageEvents.Event event=new UsageEvents.Event();
        long latest=0;
        while(events!=null && events.hasNextEvent() && events.getNextEvent(event)) {
            check();
            long stamp=event.getTimeStamp();
            if(stamp<eventStart || stamp>now || stamp<latest) continue;
            latest=stamp;
            String pkg=event.getPackageName(),activity=event.getClassName();
            switch(event.getEventType()) {
                case UsageEvents.Event.ACTIVITY_RESUMED:
                    out.ensurePackage(pm,pkg);
                    active.resume(pkg,activity,stamp);
                    break;
                case UsageEvents.Event.ACTIVITY_PAUSED:
                case UsageEvents.Event.ACTIVITY_STOPPED:
                    active.pause(pkg,activity,stamp);
                    break;
                case UsageEvents.Event.SCREEN_NON_INTERACTIVE:
                    active.endAll(stamp);
                    out.add(out.entry(KIND_SCREEN_OFF,null,stamp,stamp)); break;
                case UsageEvents.Event.SCREEN_INTERACTIVE:
                    out.add(out.entry(KIND_SCREEN_ON,null,stamp,stamp)); break;
                case UsageEvents.Event.KEYGUARD_SHOWN:
                    out.add(out.entry(KIND_LOCKED,null,stamp,stamp)); break;
                case UsageEvents.Event.KEYGUARD_HIDDEN:
                    out.add(out.entry(KIND_UNLOCKED,null,stamp,stamp)); break;
                case UsageEvents.Event.DEVICE_SHUTDOWN:
                    active.endAll(stamp); break;
                case UsageEvents.Event.DEVICE_STARTUP:
                    active.reset();
                    out.add(out.entry(KIND_DEVICE_BOOT,null,stamp,stamp)); break;
                case UsageEvents.Event.USER_INTERACTION:
                case UsageEvents.Event.SHORTCUT_INVOCATION:
                    if(pkg==null || pkg.isEmpty()) break;
                    out.ensurePackage(pm,pkg);
                    out.add(out.entry(event.getEventType()==UsageEvents.Event.USER_INTERACTION
                            ?KIND_APP_INTERACTION:KIND_SHORTCUT,pkg,stamp,stamp));
                    break;
            }
        }
        // Do not invent an end time for an unpaired or pruned event.
        if(!allowed(context)) throw new SecurityException("Usage access revoked");
        return out;
    }

    private void add(TimelineEntry row) {
        if(exact.size()>=MAX_EXACT) {
            exact.subList(0,MAX_EXACT/5).clear();
            limited=true;
        }
        exact.add(row);
    }
    private static void check() throws InterruptedException {
        if(Thread.currentThread().isInterrupted()) throw new InterruptedException();
    }
    private void ensurePackage(PackageManager pm,String pkg) {
        if(pkg==null || pkg.isEmpty() || packages.containsKey(pkg)) return;
        try { packages.put(pkg,state(pm,pm.getPackageInfo(pkg,0))); }
        catch (PackageManager.NameNotFoundException | RuntimeException unavailable) {
            packages.put(pkg,new PackageState(pkg,false,0,0,null,null));
        }
    }
    private static PackageState state(PackageManager pm,PackageInfo info) {
        ApplicationInfo app=info.applicationInfo;
        CharSequence label=app==null?null:app.loadLabel(pm);
        String labelText=label==null?info.packageName:label.toString();
        String source=null;
        try {
            source=Build.VERSION.SDK_INT>=30?pm.getInstallSourceInfo(info.packageName).getInstallingPackageName()
                    :pm.getInstallerPackageName(info.packageName);
        } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {}
        return new PackageState(labelText,app!=null&&(app.flags&ApplicationInfo.FLAG_SYSTEM)!=0,
                info.firstInstallTime,info.lastUpdateTime,source,null);
    }
    TimelineEntry entry(String kind,String pkg,long start,long end) {
        PackageState state=packages.get(pkg);
        return new TimelineEntry(null,start,end,kind,pkg,state==null?pkg:state.label,Math.max(0L,end-start),
                state!=null&&state.system,null,state==null?null:state.source,null);
    }
    static final class TimelineEntry {
        final long startMs,endMs;
        long durationMs,lastUsedMs;
        final String kind,packageName,appLabel,source,detail;
        final boolean systemApp;
        TimelineEntry(String unused,long start,long end,String kind,String pkg,String label,long duration,
                      boolean system,String detail,String source,String sourceUri) {
            startMs=start; endMs=end; this.kind=kind; packageName=pkg;appLabel=label;
            durationMs=duration;this.detail=detail;this.source=source;systemApp=system;
        }
    }
    static final class PackageState {
        final String label,source,sourceUri;
        final boolean system;
        final long firstInstallMs,lastUpdateMs;
        PackageState(String label,boolean system,long first,long last,String source,String sourceUri) {
            this.label=label;this.system=system;firstInstallMs=first;lastUpdateMs=last;
            this.source=source;this.sourceUri=sourceUri;
        }
    }
    static final class ScreenTotal {
        final long day,time;
        final int type,count;
        ScreenTotal(long day,int type,long time,int count) {
            this.day=day;this.type=type;this.time=time;this.count=count;
        }
    }
    static final class Summary {
        long screenOnMs,screenOffMs,appUsageMs;
        int unlockCount,appsUsed;
    }
}
