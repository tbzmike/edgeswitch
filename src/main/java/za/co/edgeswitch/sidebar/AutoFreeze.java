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
import za.co.edgeswitch.sidebar.FreezeRunReport.Decision;
import za.co.edgeswitch.sidebar.PackageChangePolicy.Result;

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
    static final String KEEP_NOTIFICATIONS="skip_active_notifications", KEEP_FOREGROUND="skip_foreground_apps", KEEP_BLUETOOTH="skip_bluetooth_rule_apps";
    private static final String SYSTEM_SELECTION="manual_system_selection";
    private static final String ACTION="za.co.edgeswitch.sidebar.AUTO_FREEZE";
    private static final java.util.concurrent.atomic.AtomicLong ARMED=new java.util.concurrent.atomic.AtomicLong(-1);
    private static volatile long screenOffWall;
    private static volatile boolean busy;
    private static int retries;
    private static final int MAX_RETRIES=3;
    // Retained only during a screen-off session, never written as a background queue.
    private static volatile Continuation continuation;
    private static final class Continuation {
        final long token;
        final AutoFreezePolicy.PassProgress progress=new AutoFreezePolicy.PassProgress();
        FreezeRunReport.Run report;
        int frozen,failed,paused,foreground,notifications,bluetooth;
        Continuation(long token){this.token=token;}
    }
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
    static boolean isSelected(Context c,String pkg){return isSelected(c,pkg,false);}
    static boolean isSelected(Context c,String pkg,boolean system){
        return prefs(c).getStringSet(system?SYSTEM_SELECTION:APPS,Collections.emptySet()).contains(pkg);
    }
    static void save(Context c,Set<String> apps) { save(c,apps,false); }
    static synchronized void save(Context c,Set<String> apps,boolean system) {
        SharedPreferences p=prefs(c);
        SharedPreferences.Editor edit=p.edit().putStringSet(system?SYSTEM_SELECTION:APPS,new HashSet<>(apps));
        if(!system){
            Set<String> auto=new HashSet<>(p.getStringSet(NewAppEnrollment.AUTO_SELECTED,Collections.emptySet()));
            auto.retainAll(apps);
            edit.putStringSet(NewAppEnrollment.AUTO_SELECTED,auto);
        }
        edit.apply();
    }
    /** Merge just the rows edited by a picker or drag, preserving an app
     * installed while a selection view was open. */
    static synchronized void selectRows(Context c,Collection<String> rows,Set<String> checked,boolean system){
        Set<String> next=selected(c,system);
        next.removeAll(rows);
        next.addAll(checked);
        save(c,next,system);
    }
    static synchronized void arm(Context c) {
        cancel(c);
        retries=0;
        int delay=prefs(c).getInt(DELAY,0);
        if(!AutoFreezePolicy.validDelay(delay)||scheduled(c).isEmpty()||!SidebarService.running
                ||ManualData.interactive(c))return;
        AlarmManager alarms=c.getSystemService(AlarmManager.class);
        if(alarms==null)return;
        long now=SystemClock.elapsedRealtime();
        screenOffWall=System.currentTimeMillis();
        continuation=new Continuation(now);
        ARMED.set(now);
        try { alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,now+delay*60_000L,alarm(c)); }
        catch(RuntimeException unavailable){finish(now); }
    }
    static synchronized void cancel(Context c) {
        continuation=null;
        if(ARMED.getAndSet(-1)<0)return;
        AlarmManager alarms=c.getSystemService(AlarmManager.class);
        if(alarms!=null)alarms.cancel(alarm(c));
    }
    private static synchronized void finish(long token){
        if(ARMED.compareAndSet(token,-1)&&continuation!=null&&continuation.token==token)continuation=null;
    }
    /** A few delayed attempts for a temporarily missing provider; progress can
     * continue for any number of apps without repeatedly starting at the beginning.
     * Same screen-off token, cancelled on wake. Never wakes an engine by itself. */
    private static boolean retry(Context c,long token,int delay){return retry(c,token,delay,false);}
    private static synchronized boolean retry(Context c,long token,int delay,boolean progressed){
        if(!stillDue(c,token,delay))return false;
        if(progressed)retries=0;
        if(retries>=MAX_RETRIES)return false;
        AlarmManager alarms=c.getSystemService(AlarmManager.class);
        if(alarms==null)return false;
        try{
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime()+30_000L,alarm(c));
            retries++;
            return true;
        }catch(RuntimeException denied){return false;}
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
    static Set<String> recentForeground(Context c,long end){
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
    static boolean safeState(Context c){return safetyBlock(c)==null;}
    static Decision safetyBlock(Context c){
        AudioManager a=c.getSystemService(AudioManager.class);
        if(a==null)return Decision.STATE_UNKNOWN;
        if(powerException(c))return Decision.CHARGING;
        if(a.isMusicActive())return Decision.MEDIA;
        if(a.getMode()!=AudioManager.MODE_NORMAL)return Decision.CALL;
        if(FreeformOverlayService.hasManaged(c))return Decision.WINDOWS;
        return null;
    }
    static final class ExceptionSnapshot {
        final Set<String> foreground, notifications;
        final String error;
        final Decision reason;
        ExceptionSnapshot(Set<String> foreground,Set<String> notifications,String error){
            this(foreground,notifications,error,null);
        }
        ExceptionSnapshot(Set<String> foreground,Set<String> notifications,String error,Decision reason){
            this.foreground=foreground;this.notifications=notifications;this.error=error;this.reason=reason;
        }
        boolean blocks(Set<String> candidates){
            return AutoFreezePolicy.blocksIdle(error!=null,candidates,foreground,notifications);
        }
    }
    private static ExceptionSnapshot blocked(Decision reason){
        return new ExceptionSnapshot(Collections.emptySet(),Collections.emptySet(),"Skipped: "+reason.text,reason);
    }
    private static ExceptionSnapshot exceptions(Context c,Set<String> candidates,long foregroundAt,
            ShizukuRecents access,long deadline,java.util.function.BooleanSupplier current)
            throws InterruptedException {
        return exceptions(c,candidates,foregroundAt,access,deadline,current,null,true);
    }
    private static ExceptionSnapshot exceptions(Context c,Set<String> candidates,long foregroundAt,
            ShizukuRecents access,long deadline,java.util.function.BooleanSupplier current,
            Set<String> verifiedForeground,boolean preconnect) throws InterruptedException {
        Decision unsafe=safetyBlock(c);
        if(unsafe!=null)return blocked(unsafe);
        if(candidates.isEmpty())return new ExceptionSnapshot(Collections.emptySet(),Collections.emptySet(),null);
        SharedPreferences settings=prefs(c);
        boolean keepForeground=settings.getBoolean(KEEP_FOREGROUND,true);
        Set<String> foreground=verifiedForeground!=null?new HashSet<>(verifiedForeground)
                :keepForeground?recentForeground(c,foregroundAt):Collections.emptySet();
        if(foreground==null)return blocked(Decision.FOREGROUND_UNKNOWN);
        if(!current.getAsBoolean())return blocked(Decision.NOT_CHECKED);
        if(keepForeground&&RecentTaskSnapshot.enabled(c)){
            Set<String> recent=AppLaunch.recentPackages(c);
            if(!Collections.disjoint(recent,candidates)){
                Map<String,Integer> live=access==null?null:access.read(2000);
                if(live==null&&RecentTaskSnapshot.rootAllowed(c))live=RecentTaskSnapshot.readRoot();
                if(live==null)return blocked(Decision.RECENTS_UNKNOWN);
                recent.retainAll(live.keySet());
                foreground.addAll(recent);
            }
        }
        if(!current.getAsBoolean())return blocked(Decision.NOT_CHECKED);
        // Actual freezer transactions may warm their mutation channel. An
        // idle-only exception probe never needs that binding unless a read
        // (Live Recents or notifications) itself requests it.
        if(preconnect&&access!=null&&SystemClock.elapsedRealtime()<deadline)
            access.connected(Math.max(0,Math.min(2500,deadline-SystemClock.elapsedRealtime())));
        if(!current.getAsBoolean())return blocked(Decision.NOT_CHECKED);
        Set<String> notifications=Collections.emptySet();
        if(settings.getBoolean(KEEP_NOTIFICATIONS,false)){
            notifications=access==null?null:access.notificationPackages(Math.max(0,Math.min(2500,deadline-SystemClock.elapsedRealtime())));
            if(notifications==null)notifications=LiveNotificationArchive.activePackages(c);
            if(notifications==null&&rootFallback(c))notifications=activeNotifications(
                    new String[]{"su","-c","exec /system/bin/cmd notification list"},
                    android.os.Process.myUid()/100000);
            if(notifications==null)return blocked(Decision.NOTIFICATION_UNKNOWN);
        }
        return new ExceptionSnapshot(foreground,notifications,null);
    }
    static ExceptionSnapshot ruleExceptions(Context c,Set<String> candidates,ShizukuRecents access,
            long deadline,java.util.function.BooleanSupplier current) throws InterruptedException {
        return exceptions(c,candidates,System.currentTimeMillis(),access,deadline,current);
    }
    static ExceptionSnapshot sessionExceptions(Context c,Set<String> candidates,Set<String> verifiedForeground,
            ShizukuRecents access,long deadline,java.util.function.BooleanSupplier current) throws InterruptedException {
        if(verifiedForeground==null)return blocked(Decision.FOREGROUND_UNKNOWN);
        return exceptions(c,candidates,System.currentTimeMillis(),access,deadline,current,verifiedForeground,true);
    }
    static String idleBlockReason(Context c,long foregroundAt){
        Decision unsafe=safetyBlock(c);
        if(unsafe!=null)return unsafe.text;
        Set<String> active=scheduled(c);
        PackageManager pm=c.getPackageManager();
        active.removeIf(pkg->{
            try{
                ApplicationInfo info=pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
                return AppLaunch.isDisabled(pm,info)||DhizukuFreezer.owns(c,pkg)||!manageable(c,info)
                        ||NewAppEnrollment.protectedSelection(c,info)||!stillSelected(c,info)||(system(info)&&(provider(c)==Provider.DHIZUKU
                        ||!FreezerSystemTargets.canAutoFreeze(c,pkg)));
            }catch(PackageManager.NameNotFoundException missing){return true;}
        });
        if(active.isEmpty())return null;
        try(ShizukuRecents access=ShizukuEnable.allowed()?new ShizukuRecents(c,"idle",false):null){
            ExceptionSnapshot checks=exceptions(c,active,foregroundAt,access,SystemClock.elapsedRealtime()+6000L,
                    ()->!Thread.currentThread().isInterrupted(),null,false);
            if(checks.error!=null)return checks.reason==null?checks.error:checks.reason.text;
            if(!Collections.disjoint(active,checks.foreground))return "A selected app was protected as foreground or in Live Recents.";
            if(!Collections.disjoint(active,checks.notifications))return "A selected app had an active notification.";
            return null;
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();return Decision.STATE_UNKNOWN.text;}
        catch(RuntimeException unavailable){return Decision.STATE_UNKNOWN.text;}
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
    private static Result change(Context c,ShizukuRecents session,String pkg,boolean freeze,
                                  java.util.function.BooleanSupplier stillAllowed) throws InterruptedException {
        return change(c,session,pkg,freeze,stillAllowed,false);
    }
    private static Result change(Context c,ShizukuRecents session,String pkg,boolean freeze,
                                  java.util.function.BooleanSupplier stillAllowed,boolean allowDhizukuSystem)
            throws InterruptedException {
        AccessibilityKeepAlive.Freeze keep=provider(c)==Provider.DHIZUKU?null:AccessibilityKeepAlive.beforeFreeze(c,pkg,freeze);
        boolean confirmed=false;
        try{Result result=changeRaw(c,session,pkg,freeze,stillAllowed,allowDhizukuSystem);
            confirmed=result.confirmed();return result;}
        finally{AccessibilityKeepAlive.afterChange(c,pkg,keep,freeze,confirmed);}
    }
    private static Result changeRaw(Context c,ShizukuRecents session,String pkg,boolean freeze,
                                  java.util.function.BooleanSupplier stillAllowed,boolean allowDhizukuSystem)
            throws InterruptedException {
        if(freeze&&EnableCommand.providerProtected(pkg))return Result.CANCELLED;
        if(!stillAllowed.getAsBoolean()){android.util.Log.w("EdgeRecents","Freezer operation canceled before access check");return Result.CANCELLED;}
        if(!freeze&&DhizukuFreezer.owns(c,pkg))
            return DhizukuFreezer.change(c,pkg,null,false,stillAllowed)?Result.CONFIRMED:Result.REJECTED;
        Provider provider=provider(c);
        if(provider==Provider.DHIZUKU){
            PackageManager pm=c.getPackageManager();
            try{
                ApplicationInfo info=pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
                return DhizukuFreezer.change(c,pkg,info.loadLabel(pm).toString(),freeze,stillAllowed,allowDhizukuSystem)
                        ?Result.CONFIRMED:Result.REJECTED;
            }catch(PackageManager.NameNotFoundException missing){return Result.STATE_UNKNOWN;}
        }
        Result prior=Result.UNAVAILABLE;
        if(provider==Provider.SHIZUKU&&session!=null&&session.connected(1000)){
            prior=session.setFrozenDetailed(pkg,freeze,0,stillAllowed);
            if(!prior.permitsFallback())return prior;
        }
        if(!rootFallback(c)||Thread.currentThread().isInterrupted()||!stillAllowed.getAsBoolean())return prior;
        int uid=android.os.Process.myUid();
        return PackageMutation.perform(c,pkg,freeze,stillAllowed,()->PackageMutation.run(
                freeze?EnableCommand.freezePackage(pkg,uid):EnableCommand.forPackage(pkg,uid),2000));
    }
    private static Decision systemBlock(Context c,String pkg){
        if(provider(c)==Provider.DHIZUKU)return Decision.SYSTEM_PROVIDER_UNSUPPORTED;
        switch(FreezerSystemTargets.autoBlock(c,pkg)){
            case NONE:return null;
            case SCREEN_LOCK:return Decision.SYSTEM_SCREEN_LOCK_REQUIRED;
            case NOT_ELIGIBLE:return Decision.NOT_ELIGIBLE;
            case STATE_UNKNOWN:return Decision.STATE_UNKNOWN;
            default:return Decision.PROTECTED_SYSTEM;
        }
    }
    private static Decision mutationFailure(Result result){
        switch(result){
            case ACCEPTED_PENDING:return Decision.PACKAGE_CHANGE_PENDING;
            case OUTCOME_UNVERIFIED:return Decision.PACKAGE_OUTCOME_UNKNOWN;
            case REJECTED:return Decision.PACKAGE_REJECTED;
            case UNAVAILABLE:return Decision.ACCESS_UNAVAILABLE;
            case STATE_UNKNOWN:return Decision.STATE_UNKNOWN;
            case CANCELLED:return Decision.NOT_CHECKED;
            default:return Decision.FAILED;
        }
    }
    static boolean manual(Context c,String pkg,boolean freeze,boolean allowSystem,ShizukuRecents session) {
        return manual(c,pkg,freeze,allowSystem,session,()->true);
    }
    static boolean manual(Context c,String pkg,boolean freeze,boolean allowSystem,ShizukuRecents session,
                          java.util.function.BooleanSupplier authorized) {
        return manual(c,pkg,freeze,allowSystem,session,authorized,false,false);
    }
    /** Explicit one-app action, independent of the scheduled selection. The caller must
     * authenticate system targets; Dhizuku can then hide eligible system packages too. */
    static boolean manualQuickFreeze(Context c,String pkg,boolean allowSystem,ShizukuRecents session,
                                     java.util.function.BooleanSupplier authorized) {
        return manual(c,pkg,true,allowSystem,session,authorized,false,allowSystem);
    }
    static boolean freezeSelected(Context c,String pkg,boolean allowSystem,ShizukuRecents session,
                                  java.util.function.BooleanSupplier authorized,boolean combinedShortcut){
        return manual(c,pkg,true,allowSystem,session,authorized,true,combinedShortcut);
    }
    private static boolean manualResult(Context c,String pkg,boolean freeze,boolean success,String reason){
        if(freeze)AccessibilityKeepAlive.recordFreeze(c,pkg,true,reason);
        return success;
    }
    private static boolean manual(Context c,String pkg,boolean freeze,boolean allowSystem,ShizukuRecents session,
                                  java.util.function.BooleanSupplier authorized,boolean requireSelected,boolean combinedShortcut) {
        java.util.function.BooleanSupplier interactive=()->ManualData.interactive(c)
                && !Thread.currentThread().isInterrupted() && authorized.getAsBoolean();
        if(DhizukuFreezer.owns(c,pkg)){
            if(freeze){
                boolean allowed=interactive.getAsBoolean()&&(!requireSelected||isSelected(c,pkg)
                    ||allowSystem&&selected(c,true).contains(pkg));
                return manualResult(c,pkg,true,allowed,allowed?"Already frozen by Dhizuku.":"Manual freeze canceled or no longer selected.");
            }
            boolean changed=DhizukuFreezer.change(c,pkg,null,false,interactive);
            if(changed)rememberChanged(c,pkg);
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
            if(!manageable(c,info)||freeze&&EnableCommand.providerProtected(pkg))
                return manualResult(c,pkg,freeze,false,"Protected provider, EdgeSwitch itself or unavailable package.");
            if(!stillAllowed.getAsBoolean())
                return manualResult(c,pkg,freeze,false,"Manual freeze no longer authorized, interactive, selected or safe.");
            if(PackageMutation.verified(c,pkg,freeze))
                return manualResult(c,pkg,freeze,true,freeze?"Already frozen.":"Already enabled.");
            if(freeze) {
                try {ShortcutSearch.beforeManualFreeze(c,pkg);}
                catch(RuntimeException unavailable) {/* Optional discovery must not block freezing. */}
            }
            boolean useDhizuku=provider(c)==Provider.DHIZUKU;
            Result result=change(c,session,pkg,freeze,stillAllowed,combinedShortcut&&allowSystem);
            boolean confirmed=result.confirmed()&&(useDhizuku||PackageMutation.verified(c,pkg,freeze));
            if(confirmed)rememberChanged(c,pkg);
            return manualResult(c,pkg,freeze,confirmed,confirmed?"Manual freeze confirmed.":mutationFailure(result).text);
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();return manualResult(c,pkg,freeze,false,"Manual freeze interrupted.");}
        catch(PackageManager.NameNotFoundException|RuntimeException ex){return manualResult(c,pkg,freeze,false,"Manual freeze package or provider state unavailable.");}
    }
    static void rememberChanged(Context c,String pkg) {
        ForegroundEnableService.packageChanged(pkg);
        SidebarService.packagePresentationChanged(pkg);
        AccessibilityKeepAlive.packageChanged(c,pkg);
        FreezeBatchUndo.noteChanged(c,pkg);
        UseOnceSession.changedElsewhere(c,pkg);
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
        final Continuation session;
        synchronized(AutoFreeze.class){
            if(!stillDue(app,token,delay))return;
            if(continuation==null||continuation.token!=token)continuation=new Continuation(token);
            session=continuation;
        }
        final PendingResult pending=goAsync();
        busy=true;
        new Thread(()->{
            long started=SystemClock.elapsedRealtime(), deadline=started+6_000L;
            // Leave time for one dispatched command (+bounded verification) before goAsync timeout.
            final long mutationDeadline=deadline-1_000L;
            boolean maintenance=GoogleCacheMaintenance.enabled(app);
            FreezeRunReport.Run report=null;
            boolean rescheduled=false;
            try (ShizukuRecents access=ShizukuEnable.allowed()?new ShizukuRecents(app,"auto"):null) {
                final Set<String> all=scheduled(app);
                final Set<String> candidates=session.progress.remaining(all);
                if(session.report==null)session.report=new FreezeRunReport.Run(app,all);
                report=session.report;
                report.pending(candidates);
                final int before=session.progress.size();
                if(!candidates.isEmpty()&&!available(app)){
                    report.blockRemaining(Decision.ACCESS_UNAVAILABLE);
                    // Permission denial is not a transient disconnect; never retry against it.
                    if(provider(app)==Provider.SHIZUKU&&!ShizukuEnable.available()
                            &&EmbeddedEngineEntry.enabled(app))rescheduled=retry(app,token,delay);
                    status(app,"Skipped: selected Freeze provider unavailable."
                            +(rescheduled?" Will retry while screen remains off.":" Check Freezer access."));
                    return;
                }
                int keptPaused=0, keptBluetooth=0;
                for(Iterator<String> it=candidates.iterator();it.hasNext();) {
                    String pkg=it.next();
                    if(BluetoothRuleReceiver.protects(app,pkg)){
                        keptBluetooth++;
                        report.record(pkg,Decision.BLUETOOTH);
                        session.progress.complete(pkg);
                        it.remove();
                    }else if(FreezePause.active(app,pkg)){
                        keptPaused++;
                        report.record(pkg,Decision.PAUSED);
                        session.progress.complete(pkg);
                        it.remove();
                    }
                }
                // Maintenance targets are never auto-disabled by this optional mode;
                // the user requested cache-only force stop, not package disabling.
                if(maintenance){
                    for(String pkg:GoogleCachePolicy.TARGETS)
                        if(candidates.remove(pkg)){report.record(pkg,Decision.MAINTENANCE);session.progress.complete(pkg);}
                }
                session.paused+=keptPaused;
                session.bluetooth+=keptBluetooth;
                keptPaused=0;keptBluetooth=0;
                ExceptionSnapshot protections=exceptions(app,candidates,offTime,access,deadline,
                        ()->stillDue(app,token,delay));
                if(protections.error!=null){
                    if(stillDue(app,token,delay)){
                        report.blockRemaining(protections.reason);
                        if(provider(app)==Provider.SHIZUKU&&!ShizukuEnable.available()
                                &&EmbeddedEngineEntry.enabled(app))rescheduled=retry(app,token,delay);
                        status(app,protections.error+(rescheduled?" Will retry while screen remains off.":""));
                        if(maintenance)GoogleCacheMaintenance.record(app,"Skipped: "+protections.error);
                    }
                    return;
                }
                if(!stillDue(app,token,delay))return;
                Set<String> foreground=protections.foreground, notifications=protections.notifications;
                int count=0, failed=0, keptForeground=0, keptNotifications=0;
                boolean expired=false, unsafeBreak=false;
                PackageManager pm=app.getPackageManager();
                for(String pkg:candidates) {
                    if(SystemClock.elapsedRealtime()>=mutationDeadline){expired=true;break;}
                    if(!stillDue(app,token,delay))break;
                    Decision unsafe=safetyBlock(app);
                    if(unsafe!=null){report.blockRemaining(unsafe);unsafeBreak=true;break;}
                    // Each terminal decision advances the queue. A mid-command disconnect
                    // or interrupted screen-off session does not consume the target.
                    boolean completed=true;
                    try {
                        ApplicationInfo info=pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
                        if(BluetoothRuleReceiver.protects(app,pkg)){keptBluetooth++;report.record(pkg,Decision.BLUETOOTH);continue;}
                        if(UseOnceSession.owns(app,pkg)){report.record(pkg,Decision.SESSION);continue;}
                        if(AppLaunch.isDisabled(pm,info)||DhizukuFreezer.owns(app,pkg)){
                            report.record(pkg,Decision.ALREADY_FROZEN);continue;
                        }
                        if(EnableCommand.providerProtected(pkg)){report.record(pkg,Decision.PROTECTED_PROVIDER);continue;}
                        if(NewAppEnrollment.protectedSelection(app,info)){
                            report.record(pkg,Decision.PROTECTED_SYSTEM);continue;
                        }
                        if(!manageable(app,info)||!stillSelected(app,info)){
                            report.record(pkg,Decision.NOT_ELIGIBLE);continue;
                        }
                        if(FreezePause.active(app,pkg)){
                            keptPaused++;report.record(pkg,Decision.PAUSED);continue;
                        }
                        AutoFreezePolicy.ExceptionRule exception=AutoFreezePolicy.exceptionFor(pkg,foreground,notifications);
                        if(exception==AutoFreezePolicy.ExceptionRule.FOREGROUND){
                            keptForeground++;report.record(pkg,Decision.FOREGROUND);continue;
                        }
                        if(exception==AutoFreezePolicy.ExceptionRule.NOTIFICATIONS){
                            keptNotifications++;report.record(pkg,Decision.NOTIFICATION);continue;
                        }
                        if(system(info)){
                            Decision blocked=systemBlock(app,pkg);
                            if(blocked!=null){report.record(pkg,blocked);continue;}
                        }
                        boolean useDhizuku=provider(app)==Provider.DHIZUKU;
                        Result result;
                        synchronized(BluetoothRuleReceiver.APP_CHANGE_LOCK){
                            result=change(app,access,pkg,true,()->SystemClock.elapsedRealtime()<mutationDeadline
                                    && stillDue(app,token,delay)&&safeState(app)&&stillSelected(app,info)
                                    && !BluetoothRuleReceiver.protects(app,pkg)
                                    && !UseOnceSession.owns(app,pkg)&&!FreezePause.active(app,pkg)
                                    && !NewAppEnrollment.protectedSelection(app,info)
                                    && (!system(info)||FreezerSystemTargets.canAutoFreeze(app,pkg)));
                        }
                        if(BluetoothRuleReceiver.protects(app,pkg)){
                            keptBluetooth++;report.record(pkg,Decision.BLUETOOTH);continue;
                        }
                        // When a command may have reached Android, do not reissue it
                        // in this screen-off session even if the time budget expired.
                        // The next session checks actual package state before any write.
                        if(result.dispatchedUnverified()){
                            failed++;report.record(pkg,mutationFailure(result));continue;
                        }
                        if(!result.confirmed()){
                            if(!stillDue(app,token,delay)){completed=false;break;}
                            if(SystemClock.elapsedRealtime()>=mutationDeadline){completed=false;expired=true;break;}
                            if(provider(app)==Provider.SHIZUKU&&!ShizukuEnable.available()
                                    &&EmbeddedEngineEntry.enabled(app)){
                                completed=false;expired=true;report.record(pkg,Decision.ACCESS_UNAVAILABLE);break;
                            }
                            Decision nowUnsafe=safetyBlock(app);
                            if(nowUnsafe!=null){completed=false;report.blockRemaining(nowUnsafe);unsafeBreak=true;break;}
                            if(BluetoothRuleReceiver.protects(app,pkg)){keptBluetooth++;report.record(pkg,Decision.BLUETOOTH);continue;}
                            if(UseOnceSession.owns(app,pkg)){report.record(pkg,Decision.SESSION);continue;}
                            if(FreezePause.active(app,pkg)){
                                keptPaused++;report.record(pkg,Decision.PAUSED);continue;
                            }
                        }
                        if(result.confirmed()&&(useDhizuku||PackageMutation.verified(app,pkg,true))){
                            count++;
                            report.record(pkg,Decision.FROZEN);
                            rememberChanged(app,pkg);
                        } else {failed++;report.record(pkg,mutationFailure(result));}
                    } catch(PackageManager.NameNotFoundException gone) {
                        report.record(pkg,Decision.NOT_ELIGIBLE);
                    } catch(RuntimeException unknown) {
                        report.record(pkg,Decision.STATE_UNKNOWN);
                    } finally {
                        if(completed)session.progress.complete(pkg);
                    }
                }
                session.frozen+=count;session.failed+=failed;session.paused+=keptPaused;
                session.foreground+=keptForeground;session.notifications+=keptNotifications;session.bluetooth+=keptBluetooth;
                if(maintenance&&stillDue(app,token,delay)&&!expired){
                    String result;
                    if(unsafeBreak||session.failed>0||!safeState(app))result="Skipped: Auto Freeze did not finish safely.";
                    else result=GoogleCacheMaintenance.run(app,offTime,candidates.isEmpty()?null:foreground,
                            candidates.isEmpty()?null:notifications,started+16_000L,()->stillDue(app,token,delay));
                    GoogleCacheMaintenance.record(app,result);
                }
                if(stillDue(app,token,delay)&&(expired||provider(app)==Provider.SHIZUKU
                        &&failed>0&&!ShizukuEnable.available()&&EmbeddedEngineEntry.enabled(app)))
                    rescheduled=retry(app,token,delay,session.progress.size()>before);
                if(maintenance&&expired&&!rescheduled&&stillDue(app,token,delay))
                    GoogleCacheMaintenance.record(app,"Skipped: Auto Freeze did not finish safely.");
                if(stillDue(app,token,delay))status(app,"Last run: "+session.frozen+" frozen."+ (session.failed>0?" "+session.failed+" could not be frozen. Check Freezer access.":"")
                        +(session.paused>0?" Paused: "+session.paused+".":"")
                        +(session.bluetooth>0?" Bluetooth protected: "+session.bluetooth+".":"")
                        +(session.foreground>0?" Foreground kept: "+session.foreground+".":"")
                        +(session.notifications>0?" With notifications kept: "+session.notifications+".":"")
                        +(expired&&!rescheduled?" Stopped at the time limit.":"")
                        +(rescheduled?" Will continue remaining apps while screen remains off.":""));
            } catch(InterruptedException stopped){Thread.currentThread().interrupt();}
            catch(RuntimeException ex){if(report!=null)report.blockRemaining(Decision.STATE_UNKNOWN);status(app,"Auto Freeze could not finish.");}
            finally{
                try {if(report!=null)report.save(app);}
                finally {if(!rescheduled)finish(token);busy=false;pending.finish();}
            }
        },"EdgeSwitch auto freeze").start();
    }
    private static void status(Context c,String message){prefs(c).edit().putString(LAST,message).apply();}
}
