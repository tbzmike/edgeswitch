package za.co.edgeswitch.sidebar;

import android.app.AlarmManager;
import android.app.AppOpsManager;
import android.app.PendingIntent;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.*;
import android.content.pm.*;
import android.media.AudioManager;
import android.os.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.FutureTask;
import fr.neamar.kiss.freeform.FreeformOverlayService;

/** One alarm per screen-off session, only while the user-enabled sidebar is running. */
public final class AutoFreeze extends BroadcastReceiver {
    static final String DELAY="delay", APPS="apps", CHARGE="skip_charging", LAST="last";
    enum Provider { SHIZUKU, ROOT, DHIZUKU }
    private static final String PROVIDER="freeze_provider";
    static Provider provider(Context c){
        try{return Provider.valueOf(prefs(c).getString(PROVIDER,Provider.SHIZUKU.name()));}
        catch(IllegalArgumentException invalid){return Provider.SHIZUKU;}
    }
    static void setProvider(Context c,Provider provider){
        prefs(c).edit().putString(PROVIDER,provider.name()).apply();
    }
    static boolean available(Context c){
        switch(provider(c)){
            case DHIZUKU:return DhizukuFreezer.ready(c);
            case ROOT:return rootFallback(c);
            default:return ShizukuEnable.allowed()||rootFallback(c);
        }
    }
    static final String ROOT_FALLBACK="freezer_root_fallback";
    static final String KEEP_NOTIFICATIONS="skip_active_notifications", KEEP_FOREGROUND="skip_foreground_apps";
    private static final String SYSTEM_SELECTION="manual_system_selection";
    private static final String ACTION="za.co.edgeswitch.sidebar.AUTO_FREEZE";
    static final int LIMIT=128;
    private static final java.util.concurrent.atomic.AtomicLong ARMED=new java.util.concurrent.atomic.AtomicLong(-1);
    private static volatile long screenOffWall;
    private static volatile boolean busy;
    private static final Set<String> RECHECK = java.util.concurrent.ConcurrentHashMap.newKeySet();
    static Set<String> recheck(){return new HashSet<>(RECHECK);}
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("auto_freeze",Context.MODE_PRIVATE);}
    static Set<String> selected(Context c){return selected(c,false);}
    static Set<String> selected(Context c,boolean system){
        return new TreeSet<>(prefs(c).getStringSet(system?SYSTEM_SELECTION:APPS,Collections.emptySet()));
    }
    static Set<String> scheduled(Context c) {
        return AutoFreezePolicy.scheduled(selected(c,false),selected(c,true));
    }
    private static boolean stillSelected(Context c,ApplicationInfo info) {
        SharedPreferences p=prefs(c);
        return AutoFreezePolicy.selectedForType(info.packageName,system(info),
                p.getStringSet(APPS,Collections.emptySet()),p.getStringSet(SYSTEM_SELECTION,Collections.emptySet()));
    }
    static boolean isSelected(Context c,String pkg){
        return prefs(c).getStringSet(APPS,Collections.emptySet()).contains(pkg);
    }
    static boolean save(Context c,Set<String> apps) { return save(c,apps,false); }
    static boolean save(Context c,Set<String> apps,boolean system) {
        if(apps.size()>LIMIT)return false;
        prefs(c).edit().putStringSet(system?SYSTEM_SELECTION:APPS,new HashSet<>(apps)).apply();
        return true;
    }
    static void arm(Context c) {
        cancel(c);
        int delay=prefs(c).getInt(DELAY,0);
        if(!AutoFreezePolicy.validDelay(delay)||scheduled(c).isEmpty()||!SidebarService.running
                ||ManualData.interactive(c))return;
        AlarmManager alarms=c.getSystemService(AlarmManager.class);
        if(alarms==null)return;
        long now=SystemClock.elapsedRealtime();
        screenOffWall=System.currentTimeMillis();
        ARMED.set(now);
        try { alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,now+delay*60_000L,alarm(c)); }
        catch(RuntimeException unavailable){ARMED.compareAndSet(now,-1);}
    }
    static void cancel(Context c) {
        if(ARMED.getAndSet(-1)<0)return;
        AlarmManager alarms=c.getSystemService(AlarmManager.class);
        if(alarms!=null)alarms.cancel(alarm(c));
    }
    private static PendingIntent alarm(Context c) {
        return PendingIntent.getBroadcast(c,481,new Intent(c,AutoFreeze.class).setAction(ACTION),
                PendingIntent.FLAG_IMMUTABLE);
    }
    static boolean usageGranted(Context c){
        AppOpsManager ops=c.getSystemService(AppOpsManager.class);
        return ops!=null&&ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),c.getPackageName())==AppOpsManager.MODE_ALLOWED;
    }
    private static Set<String> recentForeground(Context c,long end){
        if(!usageGranted(c))return null;
        UsageStatsManager stats=c.getSystemService(UsageStatsManager.class);
        if(stats==null)return null;
        UsageEvents events=Build.VERSION.SDK_INT>=35
                ? stats.queryEvents(new android.app.usage.UsageEventsQuery.Builder(end-86_400_000L,end)
                    .setEventTypes(UsageEvents.Event.ACTIVITY_RESUMED,UsageEvents.Event.ACTIVITY_PAUSED,
                            UsageEvents.Event.ACTIVITY_STOPPED).build())
                : stats.queryEvents(end-86_400_000L,end);
        if(events==null)return null;
        String last=null;
        Map<String,String> resumed=new HashMap<>();
        UsageEvents.Event event=new UsageEvents.Event();
        while(events.hasNextEvent()){
            if(!events.getNextEvent(event))break;
            String pkg=event.getPackageName();
            if(pkg==null||"com.android.systemui".equals(pkg))continue;
            String key=pkg+"/"+event.getClassName();
            int type=event.getEventType();
            if(type==UsageEvents.Event.ACTIVITY_RESUMED){resumed.put(key,pkg);last=pkg;}
            else if(type==UsageEvents.Event.ACTIVITY_PAUSED||type==UsageEvents.Event.ACTIVITY_STOPPED)resumed.remove(key);
        }
        if(last==null)return null;
        Set<String> foreground=new HashSet<>(resumed.values());
        foreground.add(last);
        return foreground;
    }
    static Set<String> activeNotifications(String[] args,int user) {
        java.lang.Process process=null;
        FutureTask<Set<String>> read=null;
        try {
            process=new ProcessBuilder(args)
                    .redirectErrorStream(true).start();
            final java.lang.Process command=process;
            read=new FutureTask<>(()->{
                try(java.io.Reader out=new java.io.InputStreamReader(command.getInputStream(),java.nio.charset.StandardCharsets.UTF_8)){
                    return FreezeNotificationKeys.packages(out,user);
                }
            });
            Thread reader=new Thread(read,"Freezer notification keys");
            reader.setDaemon(true);
            reader.start();
            long until=SystemClock.elapsedRealtime()+1800;
            Set<String> packages=read.get(1800,TimeUnit.MILLISECONDS);
            return process.waitFor(Math.max(0,until-SystemClock.elapsedRealtime()),TimeUnit.MILLISECONDS)
                    &&process.exitValue()==0?packages:null;
        }catch(InterruptedException e){Thread.currentThread().interrupt();return null;}
        catch(java.io.IOException|java.util.concurrent.ExecutionException
                |java.util.concurrent.TimeoutException|RuntimeException failure){return null;}
        finally{
            if(read!=null)read.cancel(true);
            if(process!=null)process.destroyForcibly();
        }
    }
    private static boolean powered(Context c){
        Intent b=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return b==null||b.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0;
    }
    static boolean powerException(Context c){
        return prefs(c).getBoolean(CHARGE,true)&&powered(c);
    }
    static boolean safeState(Context c){
        AudioManager a=c.getSystemService(AudioManager.class);
        if(a==null)return false;
        return AutoFreezePolicy.safe(powered(c),prefs(c).getBoolean(CHARGE,true),
                a.isMusicActive()||a.getMode()!=AudioManager.MODE_NORMAL,FreeformOverlayService.hasManaged(c));
    }
    static final class ExceptionSnapshot {
        final Set<String> foreground, notifications;
        final String error;
        ExceptionSnapshot(Set<String> foreground,Set<String> notifications,String error){
            this.foreground=foreground;this.notifications=notifications;this.error=error;
        }
        boolean blocks(Set<String> candidates){
            return AutoFreezePolicy.blocksIdle(error!=null,candidates,foreground,notifications);
        }
    }
    private static ExceptionSnapshot blocked(String reason){
        return new ExceptionSnapshot(Collections.emptySet(),Collections.emptySet(),reason);
    }
    private static ExceptionSnapshot exceptions(Context c,Set<String> candidates,long foregroundAt,
            ShizukuRecents access,long deadline,java.util.function.BooleanSupplier current)
            throws InterruptedException {
        if(!safeState(c))return blocked("Skipped: charging, media, a call, or floating windows.");
        if(candidates.isEmpty())return new ExceptionSnapshot(Collections.emptySet(),Collections.emptySet(),null);
        SharedPreferences settings=prefs(c);
        boolean keepForeground=settings.getBoolean(KEEP_FOREGROUND,true);
        Set<String> foreground=keepForeground?recentForeground(c,foregroundAt):Collections.emptySet();
        if(foreground==null)return blocked("Skipped: couldn’t verify foreground apps. Check Usage Access.");
        if(!current.getAsBoolean())return blocked("Skipped: interrupted.");
        if(keepForeground&&RecentTaskSnapshot.enabled(c)){
            Set<String> recent=AppLaunch.recentPackages(c);
            if(!Collections.disjoint(recent,candidates)){
                Map<String,Integer> live=access==null?null:access.read(2000);
                if(live==null&&RecentTaskSnapshot.rootAllowed(c))live=RecentTaskSnapshot.readRoot();
                if(live==null)return blocked("Skipped: couldn’t verify live recent apps. Check Live Recents access.");
                recent.retainAll(live.keySet());
                foreground.addAll(recent);
            }
        }
        if(!current.getAsBoolean())return blocked("Skipped: interrupted.");
        if(access!=null&&SystemClock.elapsedRealtime()<deadline)
            access.connected(Math.max(0,Math.min(2500,deadline-SystemClock.elapsedRealtime())));
        if(!current.getAsBoolean())return blocked("Skipped: interrupted.");
        Set<String> notifications=Collections.emptySet();
        if(settings.getBoolean(KEEP_NOTIFICATIONS,false)){
            notifications=access==null?null:access.notificationPackages(0);
            if(notifications==null)notifications=LiveNotificationArchive.activePackages(c);
            if(notifications==null&&rootFallback(c))notifications=activeNotifications(
                    new String[]{"su","-c","exec /system/bin/cmd notification list"},
                    android.os.Process.myUid()/100000);
            if(notifications==null)return blocked("Skipped: couldn’t check active notifications. Check Freezer access.");
        }
        return new ExceptionSnapshot(foreground,notifications,null);
    }
    static ExceptionSnapshot ruleExceptions(Context c,Set<String> candidates,ShizukuRecents access,
            long deadline,java.util.function.BooleanSupplier current) throws InterruptedException {
        return exceptions(c,candidates,System.currentTimeMillis(),access,deadline,current);
    }
    static boolean blocksIdle(Context c,long foregroundAt){
        if(!safeState(c))return true;
        Set<String> active=scheduled(c);
        PackageManager pm=c.getPackageManager();
        active.removeIf(pkg->{
            try{
                ApplicationInfo info=pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
                return AppLaunch.isDisabled(pm,info)||DhizukuFreezer.owns(c,pkg)||!manageable(c,info)
                        ||!stillSelected(c,info)||(system(info)&&(provider(c)==Provider.DHIZUKU
                        ||!FreezerSystemTargets.canAutoFreeze(c,pkg)));
            }catch(PackageManager.NameNotFoundException missing){return true;}
        });
        if(active.isEmpty())return false;
        try(ShizukuRecents access=ShizukuEnable.allowed()?new ShizukuRecents(c,"idle"):null){
            return exceptions(c,active,foregroundAt,access,SystemClock.elapsedRealtime()+6000L,
                    ()->!Thread.currentThread().isInterrupted()).blocks(active);
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();return true;}
        catch(RuntimeException unavailable){return true;}
    }
    static boolean system(ApplicationInfo info){
        return (info.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0;
    }
    static boolean eligible(Context c,ApplicationInfo info) {
        return !system(info)&&manageable(c,info);
    }
    static boolean manageable(Context c,ApplicationInfo info) {
        return AutoFreezePolicy.manualTarget(info.packageName,c.getPackageName(),
                (info.flags&ApplicationInfo.FLAG_INSTALLED)!=0);
    }
    static boolean rootFallback(Context c){
        // A nonzero delay in older versions was only saved after explicit root authorization.
        return prefs(c).getBoolean(ROOT_FALLBACK,prefs(c).getInt(DELAY,0)>0);
    }
    private static boolean change(Context c,ShizukuRecents session,String pkg,boolean freeze,
                                  java.util.function.BooleanSupplier stillAllowed) throws InterruptedException {
        return change(c,session,pkg,freeze,stillAllowed,false);
    }
    private static boolean change(Context c,ShizukuRecents session,String pkg,boolean freeze,
                                  java.util.function.BooleanSupplier stillAllowed,boolean allowDhizukuSystem)
            throws InterruptedException {
        if(!stillAllowed.getAsBoolean()){android.util.Log.w("EdgeRecents","Freezer operation canceled before access check");return false;}
        if(!freeze&&DhizukuFreezer.owns(c,pkg))
            return DhizukuFreezer.change(c,pkg,null,false,stillAllowed);
        Provider provider=provider(c);
        if(provider==Provider.DHIZUKU){
            PackageManager pm=c.getPackageManager();
            try{
                ApplicationInfo info=pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
                return DhizukuFreezer.change(c,pkg,info.loadLabel(pm).toString(),freeze,stillAllowed,allowDhizukuSystem);
            }catch(PackageManager.NameNotFoundException missing){return false;}
        }
        if(provider==Provider.SHIZUKU&&session!=null&&session.setFrozen(pkg,freeze,0))return true;
        if(!rootFallback(c)||Thread.currentThread().isInterrupted()||!stillAllowed.getAsBoolean())return false;
        int uid=android.os.Process.myUid();
        return runCommand(freeze?EnableCommand.freezePackage(pkg,uid):EnableCommand.forPackage(pkg,uid),false);
    }
    static boolean manual(Context c,String pkg,boolean freeze,boolean allowSystem,ShizukuRecents session) {
        return manual(c,pkg,freeze,allowSystem,session,()->true);
    }
    static boolean manual(Context c,String pkg,boolean freeze,boolean allowSystem,ShizukuRecents session,
                          java.util.function.BooleanSupplier authorized) {
        return manual(c,pkg,freeze,allowSystem,session,authorized,false,false);
    }
    static boolean freezeSelected(Context c,String pkg,boolean allowSystem,ShizukuRecents session,
                                  java.util.function.BooleanSupplier authorized,boolean combinedShortcut){
        return manual(c,pkg,true,allowSystem,session,authorized,true,combinedShortcut);
    }
    private static boolean manual(Context c,String pkg,boolean freeze,boolean allowSystem,ShizukuRecents session,
                                  java.util.function.BooleanSupplier authorized,boolean requireSelected,boolean combinedShortcut) {
        java.util.function.BooleanSupplier interactive=()->ManualData.interactive(c)
                && !Thread.currentThread().isInterrupted() && authorized.getAsBoolean();
        if(DhizukuFreezer.owns(c,pkg)){
            if(freeze)return interactive.getAsBoolean()&&(!requireSelected||isSelected(c,pkg)
                    ||allowSystem&&selected(c,true).contains(pkg));
            boolean changed=DhizukuFreezer.change(c,pkg,null,false,interactive);
            if(changed)rememberChanged(pkg);
            return changed;
        }
        PackageManager pm=c.getPackageManager();
        try {
            ApplicationInfo info=pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
            boolean systemTarget=system(info);
            java.util.function.BooleanSupplier stillAllowed=()->ManualData.interactive(c)
                    && !Thread.currentThread().isInterrupted() && authorized.getAsBoolean()
                    && (!requireSelected || stillSelected(c,info))
                    && (!systemTarget || (allowSystem && FreezerSystemTargets.canChange(c,pkg,freeze)));
            if(!manageable(c,info)||!stillAllowed.getAsBoolean())return false;
            if(SearchAction.frozen(c,pkg)==freeze)return true;
            if(freeze) {
                try {ShortcutSearch.beforeManualFreeze(c,pkg);}
                catch(RuntimeException unavailable) {/* Optional discovery must not block freezing. */}
            }
            boolean useDhizuku=provider(c)==Provider.DHIZUKU;
            boolean changed=change(c,session,pkg,freeze,stillAllowed,combinedShortcut&&allowSystem);
            boolean confirmed=useDhizuku?changed:SearchAction.frozen(c,pkg)==freeze;
            if(confirmed)rememberChanged(pkg);
            return confirmed;
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();return false;}
        catch(PackageManager.NameNotFoundException|RuntimeException ex){return false;}
    }
    static void rememberChanged(String pkg) {
        if(RECHECK.size()>=64)RECHECK.clear();
        RECHECK.add(pkg);
    }
    static boolean probeRoot(){
        return runCommand(new String[]{"su","-c","id -u"},true);
    }
    static boolean runCommand(String[] command,boolean checkUid){
        java.lang.Process p=null;
        try {
            p=new ProcessBuilder(command).redirectErrorStream(true).start();
            if(!p.waitFor(checkUid?25:2,TimeUnit.SECONDS)){
                if(!checkUid)android.util.Log.w("EdgeRecents","Freezer command timed out");
                return false;
            }
            int exit=p.exitValue();
            if(!checkUid&&exit!=0){
                byte[] bytes=new byte[512];
                int length=p.getInputStream().read(bytes);
                String error=length>0?new String(bytes,0,length,java.nio.charset.StandardCharsets.UTF_8):"";
                String category=error.contains("SecurityException")?"security":error.contains("Permission")?"permission"
                        :error.contains("Unknown")?"unknown-command":"other";
                android.util.Log.w("EdgeRecents","Freezer command rejected: "+exit+" "+category);
            }
            if(exit!=0)return false;
            if(!checkUid)return true;
            return "0".equals(new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream())).readLine());
        }catch(InterruptedException ex){Thread.currentThread().interrupt();return false;}
        catch(java.io.IOException|RuntimeException failure){if(!checkUid)android.util.Log.w("EdgeRecents","Freezer command error: "+failure.getClass().getSimpleName());return false;}
        finally{if(p!=null)p.destroyForcibly();}
    }
    private static boolean stillDue(Context c,long token,int delay){
        return ARMED.get()==token && SidebarService.running && prefs(c).getInt(DELAY,0)==delay
                && AutoFreezePolicy.due(delay,token,SystemClock.elapsedRealtime(),ManualData.interactive(c));
    }
    @Override public void onReceive(Context c,Intent i) {
        if(i==null||!ACTION.equals(i.getAction())||busy)return;
        final Context app=c.getApplicationContext();
        final long token=ARMED.get(), offTime=screenOffWall;
        final int delay=prefs(app).getInt(DELAY,0);
        if(!stillDue(app,token,delay))return;
        final PendingResult pending=goAsync();
        busy=true;
        new Thread(()->{
            long deadline=SystemClock.elapsedRealtime()+6_000L;
            try (ShizukuRecents access=ShizukuEnable.allowed()?new ShizukuRecents(app,"auto"):null) {
                final Set<String> candidates=scheduled(app);
                ExceptionSnapshot protections=exceptions(app,candidates,offTime,access,deadline,
                        ()->stillDue(app,token,delay));
                if(protections.error!=null){
                    if(stillDue(app,token,delay))status(app,protections.error);
                    return;
                }
                if(!stillDue(app,token,delay))return;
                Set<String> foreground=protections.foreground, notifications=protections.notifications;
                int count=0, failed=0, keptForeground=0, keptNotifications=0;
                boolean expired=false;
                PackageManager pm=app.getPackageManager();
                for(String pkg:candidates) {
                    if(SystemClock.elapsedRealtime()>=deadline){expired=true;break;}
                    if(!stillDue(app,token,delay)||!safeState(app))break;
                    try {
                        ApplicationInfo info=pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
                        if(AppLaunch.isDisabled(pm,info)||DhizukuFreezer.owns(app,pkg)
                                ||!manageable(app,info)||!stillSelected(app,info))continue;
                        AutoFreezePolicy.ExceptionRule exception=AutoFreezePolicy.exceptionFor(pkg,foreground,notifications);
                        if(exception==AutoFreezePolicy.ExceptionRule.FOREGROUND){keptForeground++;continue;}
                        if(exception==AutoFreezePolicy.ExceptionRule.NOTIFICATIONS){keptNotifications++;continue;}
                        if(system(info)&&(provider(app)==Provider.DHIZUKU||!FreezerSystemTargets.canAutoFreeze(app,pkg)))continue;
                        boolean useDhizuku=provider(app)==Provider.DHIZUKU;
                        boolean changed=change(app,access,pkg,true,()->SystemClock.elapsedRealtime()<deadline
                                && stillDue(app,token,delay)&&safeState(app)&&stillSelected(app,info)
                                && (!system(info)||FreezerSystemTargets.canAutoFreeze(app,pkg)));
                        if(!changed&&(!stillDue(app,token,delay)||!safeState(app)))break;
                        if(useDhizuku?changed:SearchAction.frozen(app,pkg)){
                            count++;
                            rememberChanged(pkg);
                        } else failed++;
                    } catch(PackageManager.NameNotFoundException|RuntimeException gone) { /* No package to change. */ }
                }
                if(stillDue(app,token,delay))status(app,"Last run: "+count+" frozen."+ (failed>0?" "+failed+" could not be frozen. Check Freezer access.":"")
                        +(keptForeground>0?" Foreground kept: "+keptForeground+".":"")
                        +(keptNotifications>0?" With notifications kept: "+keptNotifications+".":"")
                        +(expired?" Stopped at the time limit.":""));
            } catch(InterruptedException stopped){Thread.currentThread().interrupt();}
            catch(RuntimeException ex){status(app,"Auto Freeze could not finish.");}
            finally{ARMED.compareAndSet(token,-1);busy=false;pending.finish();}
        },"EdgeSwitch auto freeze").start();
    }
    private static void status(Context c,String message){prefs(c).edit().putString(LAST,message).apply();}
}
