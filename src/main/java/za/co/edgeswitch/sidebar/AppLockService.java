package za.co.edgeswitch.sidebar;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.*;
import android.os.Build;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import java.util.*;

/**
 * Explicitly enabled, metadata-only observer. No accessibility node retrieval, text, screenshots,
 * network, or timers. Listens for actual activity changes only while a selected lock is active.
 */
public final class AppLockService extends AccessibilityService {
    private static AppLockService connected;
    private final AppLockPolicy policy=new AppLockPolicy();
    private Set<String> whole=Collections.emptySet(),features=Collections.emptySet(),headers=Collections.emptySet();
    private Set<String> protectedPackages=Collections.emptySet(),homePackages=Collections.emptySet();
    private final Map<String,Boolean> activityCache=new LinkedHashMap<String,Boolean>(128,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,Boolean> e){return size()>128;}
    };
    private boolean active,receivers;
    private String pending,preGrant,lastPkg,lastClass,currentHeader,cancelExitKey,cancelExitClass;
    private long preGrantUntil,preGrantIssuedUptime,preflightCutoffUptime;
    private long generation,visibilityEpoch;
    private Thread detection;
    private AppLockGateActivity gate,cancelExitGate;
    private final AppLockForegroundPolicy.Cancellation cancellation=new AppLockForegroundPolicy.Cancellation();
    private AppLockTrust.Monitor trustMonitor;
    private SharedPreferences prefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener changes=(p,k)->{
        if(k==null||AppLockConfig.ENABLED.equals(k)||AppLockConfig.ADVANCED.equals(k)||AppLockConfig.APPS.equals(k)
            ||AppLockConfig.FEATURES.equals(k)||AppLockScreenRules.ENABLED.equals(k)||AppLockScreenRules.RULES.equals(k)
            ||AppLockPassword.RECORD.equals(k)||AppLockConfig.USE_BIOMETRICS.equals(k)||AppLockDetection.ENABLED.equals(k)
            ||k.startsWith(AppLockConfig.AUTH_PREFIX)||k.startsWith(AppLockConfig.TIMEOUT_PREFIX)){AppLockControls.clearSuspension();configure(true);}
    };
    private final BroadcastReceiver screen=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(Intent.ACTION_SCREEN_OFF.equals(i.getAction())){lastPkg=null;lastClass=null;currentHeader=null;visibilityEpoch++;AppLockScreenService.screenOff();AppLockControls.clearSuspension();invalidate(false);}
            else configure(false);
        }
    };
    private final BroadcastReceiver packages=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){if(AppLockControls.groupCount(c)>0)AppLockControls.clearSuspension();configure(false);}
    };

    static boolean ready(Context c){
        AccessibilityManager m=c.getSystemService(AccessibilityManager.class);
        if(m==null)return false;
        ComponentName name=new ComponentName(c,AppLockService.class);
        for(AccessibilityServiceInfo a:m.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)){
            if(a.getResolveInfo()!=null&&a.getResolveInfo().serviceInfo!=null){
                android.content.pm.ServiceInfo s=a.getResolveInfo().serviceInfo;
                if(name.equals(new ComponentName(s.packageName,s.name)))return connected!=null;
            }
        }
        return false;
    }
    @Override protected void onServiceConnected(){
        super.onServiceConnected();
        connected=this;
        prefs=AppLockConfig.prefs(this);
        prefs.registerOnSharedPreferenceChangeListener(changes);
        IntentFilter screenFilter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
        screenFilter.addAction(Intent.ACTION_USER_PRESENT);
        IntentFilter packageFilter=new IntentFilter();
        packageFilter.addAction(Intent.ACTION_PACKAGE_ADDED);
        packageFilter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        packageFilter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        packageFilter.addDataScheme("package");
        if(Build.VERSION.SDK_INT>=33){
            registerReceiver(screen,screenFilter,Context.RECEIVER_NOT_EXPORTED);
            registerReceiver(packages,packageFilter,Context.RECEIVER_NOT_EXPORTED);
        }else{registerReceiver(screen,screenFilter);registerReceiver(packages,packageFilter);}
        receivers=true;
        AppLockControls.setStateListener(()->{if(connected==this)controlsChanged();});
        AppLockConfig.syncNewApps(this);
        configure(true);
    }
    static void suspensionChanged(){if(connected!=null)connected.invalidate(false);}
    private void configure(boolean forceReset){
        visibilityEpoch++;activityCache.clear();
        boolean on=AppLockConfig.enabled(this)&&AppLockConfig.secure(this);
        boolean detail=AppLockConfig.advanced(this);
        Set<String> excluded=on?AppLockConfig.excluded(this):Collections.emptySet();
        Set<String> homes=new HashSet<>();
        if(on)try{for(android.content.pm.ResolveInfo r:getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),AppLaunch.MATCH_INACTIVE))
            if(r.activityInfo!=null)homes.add(r.activityInfo.packageName);}catch(RuntimeException ignored){}
        Set<String> nextWhole=on?AppLockConfig.validApps(this,excluded):Collections.emptySet();
        Set<String> nextFeatures=on&&detail?AppLockConfig.validFeatures(this,excluded):Collections.emptySet();
        Set<String> nextHeaders=on&&AppLockScreenRules.enabled(this)&&AppLockScreenService.ready(this)?AppLockScreenRules.validRules(this,excluded):Collections.emptySet();
        HashSet<String> watched=new HashSet<>(nextWhole);
        for(String f:nextFeatures){int i=f.indexOf('/');if(i>0)watched.add(f.substring(0,i));}
        for(String k:nextHeaders){AppLockScreenRules.Rule r=AppLockScreenRules.parse(k);if(r!=null)watched.add(r.pkg);}
        boolean configured=on&&!watched.isEmpty();
        String enrollment=AppLockScreenService.enrollmentPackage();
        if(on&&enrollment!=null)watched.add(enrollment);
        boolean nextActive=on&&!watched.isEmpty();
        // Package changes and USER_PRESENT can arrive during ordinary launches/credential
        // teardown. Revalidate eligibility, but never erase a valid exact grant merely because
        // Android broadcast a refresh unrelated to actual lock configuration.
        if(!forceReset&&nextActive==active&&whole.equals(nextWhole)&&features.equals(nextFeatures)
                &&headers.equals(nextHeaders)&&homePackages.equals(homes)&&protectedPackages.equals(watched))return;
        invalidate(false);
        if(trustMonitor!=null){trustMonitor.stop();trustMonitor=null;}
        homePackages=homes;whole=nextWhole;features=nextFeatures;headers=nextHeaders;
        protectedPackages=watched;active=nextActive;
        policy.configure(active,detail,whole,features);
        AppLockControls.setProtectionAvailable(configured);
        if(configured){trustMonitor=new AppLockTrust.Monitor(this,this::trustChanged);trustMonitor.start();}
        AccessibilityServiceInfo info=getServiceInfo();
        if(info!=null){
            // API 30 accumulates framework package filters rather than clearing old
            // names. Never seed a package filter for this metadata-only observer.
            // Disable delivery entirely while there are no active rules.
            info.eventTypes=active?AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED:0;
            info.packageNames=null;
            setServiceInfo(info);
        }
    }
    private boolean isActivity(String pkg,String cls){
        String k=AppLockPolicy.feature(pkg,cls);
        if(k==null)return false;
        Boolean hit=activityCache.get(k);
        if(hit!=null)return hit;
        boolean result=AppLockConfig.declared(this,pkg,cls);
        activityCache.put(k,result);return result;
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        if(!active||event==null||event.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                ||event.getPackageName()==null||event.getClassName()==null)return;
        long eventEpoch=++visibilityEpoch;
        if(!ManualData.interactive(this)||AppLockConfig.locked(this)){lastPkg=null;lastClass=null;invalidate(false);return;}
        String pkg=event.getPackageName().toString(),cls=event.getClassName().toString();
        if(AppLockForegroundPolicy.transientWindow(getPackageName(),pkg,cls))return;
        // Ignore events generated before the now-authenticated preflight actually dispatched its
        // destination. Later real Home, Recents or another Activity remains an immediate exit.
        long cutoff=preGrant!=null?preGrantIssuedUptime:preflightCutoffUptime;
        if(AppLockForegroundPolicy.queuedBeforeLaunch(event.getEventTime(),cutoff)||cancellation.stale(event.getEventTime()))return;
        String lower=cls.toLowerCase(Locale.ROOT);
        boolean real=isActivity(pkg,cls);
        boolean recents=(homePackages.contains(pkg)||pkg.equals("com.android.systemui"))
                &&(lower.contains("recents")||lower.contains("overview"));
        boolean homeExit=(homePackages.contains(pkg)&&real)||recents;
        if(cancelExitGate!=null){
            // Keep the gate opaque during asynchronous HOME, including callbacks
            // briefly exposing the previous route as the native credential closes.
            boolean sameTarget=Objects.equals(cancelExitKey,policy.target(pkg,cls));
            // A header-lock is scoped to its original Activity until another real
            // Activity confirms departure. Whole-app rules cover all its activities.
            boolean sameHeader=cancelExitKey!=null&&headers.contains(cancelExitKey)
                    &&packageOf(cancelExitKey).equals(pkg)&&Objects.equals(cancelExitClass,cls);
            boolean actualExit=homeExit||(real&&!sameTarget&&!sameHeader);
            if(!actualExit||!cancellation.canConfirmExit(event.getEventTime()))return;
            cancellation.confirm(event.getEventTime());
            AppLockGateActivity old=cancelExitGate;cancelExitGate=null;cancelExitKey=null;cancelExitClass=null;old.finishCancelled();
        }
        if(homeExit){handleActivity(pkg,cls);return;}
        if(homePackages.contains(pkg))return; // launcher decoration/window while launching, not a destination
        if(!protectedPackages.contains(pkg)&&!real)return;
        // Non-Activity windows of a protected package are enough for a whole-app rule,
        // but never count as a feature transition or match a feature rule.
        if(!whole.contains(pkg)&&!real){
            if(protectedPackages.contains(pkg)&&AppLockDetection.enabled(this)&&!AppLockControls.suspended(this)
                &&pending==null&&detection==null){
                detection=new Thread(()->{
                    ComponentName result=AppLockDetection.corroborate(this,pkg);
                    new android.os.Handler(getMainLooper()).post(()->{
                        detection=null;
                        if(connected==this&&active&&visibilityEpoch==eventEpoch&&pending==null
                            &&result!=null&&pkg.equals(result.getPackageName())&&ManualData.interactive(this)
                            &&!AppLockConfig.locked(this)&&!AppLockControls.suspended(this)){
                            String exact=result.getClassName();
                            if(policy.target(pkg,exact)!=null)handleActivity(pkg,exact);
                        }
                    });
                },"EdgeSwitch lock corroboration");detection.start();
            }
            return;
        }
        // Do not spend the preflight grant on an own-app splash, dialog or arbitrary window.
        // Its next matching real Activity alone consumes it. A missing Activity event still
        // gets a finite deadline instead of an indefinite implicit bypass.
        if(!real&&preGrant!=null&&preGrant.equals(pkg)&&android.os.SystemClock.elapsedRealtime()<=preGrantUntil){
            lastPkg=pkg;lastClass=null;
            return;
        }
        handleActivity(pkg,cls);
    }
    private String evaluate(String target){
        return policy.observe(target,android.os.SystemClock.elapsedRealtime(),AppLockConfig.relockSeconds(this,policy.observed()));
    }
    private void handleActivity(String pkg,String cls){
        boolean changed=!Objects.equals(lastPkg,pkg)||!Objects.equals(lastClass,cls);
        lastPkg=pkg;lastClass=cls;if(changed)currentHeader=null;
        AppLockScreenService.foreground(pkg,cls);
        if(AppLockControls.suspended(this)){invalidate(false);return;}
        processTarget(currentTarget());
    }
    private String currentTarget(){
        String basic=policy.target(lastPkg,lastClass);
        return basic!=null?basic:currentHeader!=null&&headers.contains(currentHeader)?currentHeader:null;
    }
    private void processTarget(String actual){
        if(cancelExitGate!=null)return;
        String next=evaluate(actual);
        if(preGrant!=null){
            if(preGrant.equals(actual)&&android.os.SystemClock.elapsedRealtime()<=preGrantUntil){
                if(policy.authorize(preGrant))preflightCutoffUptime=preGrantIssuedUptime;
                preGrant=null;preGrantIssuedUptime=0;return;
            }
            // Auth task disappearing may briefly return to an EdgeSwitch activity before launching.
            if(!getPackageName().equals(lastPkg)){preGrant=null;preGrantIssuedUptime=0;}
        }
        if(actual==null||!policy.authorized(actual,android.os.SystemClock.elapsedRealtime()))preflightCutoffUptime=0;
        if(next==null){
            if(pending!=null){AppLockGateActivity old=gate;pending=null;gate=null;generation++;if(old!=null)old.finishWithoutGrant();}
            return;
        }
        if(AppLockControls.unlockedFor(this,next)||AppLockTrust.trusted(this))return;
        challenge(next);
    }
    private void challenge(String next){
        if(next==null||cancelExitGate!=null||AppLockControls.suspended(this)||AppLockControls.unlockedFor(this,next))return;
        if(!AppLockConfig.eligible(this,packageOf(next),AppLockConfig.excluded(this))){invalidate(false);return;}
        if(next.equals(pending)&&gate!=null&&gate.challengeActive())return;
        if(next.equals(pending)&&gate==null)return;
        if(pending!=null){AppLockGateActivity old=gate;gate=null;if(old!=null)old.finishWithoutGrant();}
        pending=next;long token=++generation;
        Intent i=new Intent(this,AppLockGateActivity.class).putExtra(AppLockGateActivity.TOKEN,token)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
        try{startActivity(i);
            new android.os.Handler(getMainLooper()).postDelayed(()->{
                if(active&&generation==token&&pending!=null&&gate==null){
                    AppLockControls.record(this,packageOf(next),"unavailable");invalidate(true);
                }
            },1500);
        }catch(RuntimeException blocked){
            // Do not silently grant. Home is an accessibility action the user explicitly enabled.
            AppLockControls.record(this,packageOf(next),"unavailable");
            invalidate(false);
            performGlobalAction(GLOBAL_ACTION_HOME);
        }
    }
    private void controlsChanged(){
        invalidate(false);
        if(!AppLockControls.suspended(this))trustChanged();
    }
    private void trustChanged(){
        if(!active||lastPkg==null||!ManualData.interactive(this)||AppLockConfig.locked(this)
                ||AppLockControls.suspended(this))return;
        String next=evaluate(currentTarget());
        if(next==null||AppLockControls.unlockedFor(this,next)||AppLockTrust.trusted(this))return;
        challenge(next);
    }
    private void invalidate(boolean home){
        policy.reset();pending=null;preGrant=null;preGrantIssuedUptime=0;preflightCutoffUptime=0;generation++;
        AppLockGateActivity old=gate;gate=null;
        AppLockGateActivity canceled=cancelExitGate;cancelExitGate=null;cancelExitKey=null;cancelExitClass=null;cancellation.reset();
        if(home)performGlobalAction(GLOBAL_ACTION_HOME);
        if(canceled!=null)canceled.finishCancelled();
        if(old!=null)old.finishWithoutGrant();
    }
    static void screenConfigurationChanged(){
        AppLockService s=connected;if(s!=null){s.configure(false);}
    }
    static boolean needsHeaderScan(String pkg,String cls){
        AppLockService s=connected;
        if(s==null||!s.active||!Objects.equals(s.lastPkg,pkg)||!Objects.equals(s.lastClass,cls)
            ||s.policy.target(pkg,cls)!=null||AppLockControls.suspended(s)||!AppLockScreenRules.enabled(s))return false;
        for(String key:s.headers){
            AppLockScreenRules.Rule r=AppLockScreenRules.parse(key);
            if(r!=null&&r.pkg.equals(pkg)&&r.cls.equals(cls))return true;
        }
        return false;
    }
    static void headerChanged(String pkg,String cls,String header){
        AppLockService s=connected;
        if(s==null||!s.active||!Objects.equals(s.lastPkg,pkg)||!Objects.equals(s.lastClass,cls)
                ||!AppLockScreenRules.enabled(s)||AppLockControls.suspended(s))return;
        if(header!=null&&!s.headers.contains(header))return;
        s.currentHeader=header;s.processTarget(s.currentTarget());
    }
    static boolean hasActiveGrant(String key){
        AppLockService s=connected;
        return s!=null&&s.active&&(s.policy.authorized(key,android.os.SystemClock.elapsedRealtime())||AppLockControls.unlockedFor(s,key));
    }
    static boolean preAuthorize(String key){
        AppLockService s=connected;
        if(s==null||!s.active||key==null||AppLockControls.suspended(s))return false;
        if(!s.whole.contains(key)&&!s.features.contains(key))return false;
        s.preGrant=key;s.preGrantIssuedUptime=android.os.SystemClock.uptimeMillis();s.preGrantUntil=android.os.SystemClock.elapsedRealtime()+5000;
        long issued=s.preGrantIssuedUptime;
        new android.os.Handler(s.getMainLooper()).postDelayed(()->{
            if(connected==s&&s.preGrant!=null&&s.preGrantIssuedUptime==issued&&android.os.SystemClock.elapsedRealtime()>=s.preGrantUntil){
                s.preGrant=null;s.preGrantIssuedUptime=0;
                if(s.active&&ManualData.interactive(s)&&!AppLockConfig.locked(s))s.processTarget(s.currentTarget());
            }
        },5050);
        return true;
    }
    static String attach(AppLockGateActivity activity,long token){
        AppLockService s=connected;
        if(s==null||!s.active||token!=s.generation||!s.policy.current(s.pending))return null;
        s.gate=activity;return s.pending;
    }
    static boolean authorize(AppLockGateActivity activity,long token){
        AppLockService s=connected;
        if(s==null||s.gate!=activity||token!=s.generation||!s.active
            ||!ManualData.interactive(s)||AppLockConfig.locked(s)||AppLockControls.suspended(s)||!s.policy.authorize(s.pending))return false;
        AppLockControls.record(s,packageOf(s.pending),"success");
        s.pending=null;s.gate=null;
        return true;
    }
    static boolean cancel(AppLockGateActivity activity,long token){
        AppLockService s=connected;
        if(s==null||s.gate!=activity||token!=s.generation)return false;
        AppLockControls.record(s,packageOf(s.pending),"cancel");
        s.cancelExitKey=s.pending;s.cancelExitClass=s.lastClass;
        s.policy.reset();s.pending=null;s.preGrant=null;s.preGrantIssuedUptime=0;s.preflightCutoffUptime=0;
        s.gate=null;long cancelToken=++s.generation;
        s.cancelExitGate=activity;s.cancellation.begin(android.os.SystemClock.uptimeMillis());
        boolean accepted=s.performGlobalAction(GLOBAL_ACTION_HOME);
        new android.os.Handler(s.getMainLooper()).postDelayed(()->{
            if(connected!=s||s.generation!=cancelToken||s.cancelExitGate!=activity)return;
            s.cancelExitGate=null;s.cancelExitKey=null;s.cancelExitClass=null;s.cancellation.reset();
            if(!s.active||!ManualData.interactive(s)||AppLockConfig.locked(s)){
                activity.finishCancelled();return;
            }
            String next=s.evaluate(s.currentTarget());
            if(next==null){activity.finishCancelled();return;}
            // HOME was not confirmed. Restore the opaque challenge in place;
            // user may retry authentication or HOME. No grant is minted.
            if(!activity.isDestroyed()&&!activity.isFinishing()){
                s.pending=next;long retry=++s.generation;activity.retryCancelled(retry);
            }else s.challenge(next);
        },accepted?1500:0);
        return true;
    }
    private static String packageOf(String key){return key==null?"":key.contains("/")?key.substring(0,key.indexOf('/')):key;
    }
    @Override public void onInterrupt(){invalidate(false);}
    @Override public boolean onUnbind(Intent intent){release();return super.onUnbind(intent);}
    @Override public void onDestroy(){release();super.onDestroy();}
    private void release(){
        active=false;invalidate(false);
        visibilityEpoch++;
        if(detection!=null){detection.interrupt();detection=null;}
        if(connected==this){connected=null;AppLockControls.setStateListener(null);AppLockControls.setProtectionAvailable(false);}
        if(trustMonitor!=null){trustMonitor.stop();trustMonitor=null;}
        if(prefs!=null){prefs.unregisterOnSharedPreferenceChangeListener(changes);prefs=null;}
        if(receivers){unregisterReceiver(screen);unregisterReceiver(packages);receivers=false;}
    }
}
