package za.co.edgeswitch.sidebar;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import java.util.LinkedHashSet;
import java.util.List;

/** Opt-in window events only; no screen content, polling or app launch. */
public final class ForegroundEnableService extends AccessibilityService {
    private final LinkedHashSet<String> pending=new LinkedHashSet<>();
    private EnableRuleRun run;
    private String active;
    private SharedPreferences rules,sidebar;
    private List<String> targets=java.util.Collections.emptyList();
    private java.util.Set<String> excluded=java.util.Collections.emptySet();
    private boolean hidden;
    private boolean initialFilter=true, packageReceiverRegistered;
    private final RuleEventBudget budget=new RuleEventBudget();
    private final java.util.Map<String,java.util.Set<String>> helperOwners=new java.util.HashMap<>();
    private final java.util.Set<String> gamesOwners=new java.util.HashSet<>();
    private final BroadcastReceiver packageChanges=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent intent){
            if(intent!=null&&intent.getData()!=null)invalidatePackage(intent.getData().getSchemeSpecificPart());
        }
    };
    private static volatile ForegroundEnableService connected;
    private static Runnable visibilityChanged;
    /** A durable rule commit may notify SharedPreferences listeners before
     * the background writer finishes. Refresh the existing subscription once
     * after the confirmed state is visible, without starting the service. */
    static void confirmedRulesChanged(){
        new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
            ForegroundEnableService service=connected;
            if(service!=null){service.budget.reset();service.rebuildDependencies();service.updatePackages();}
        });
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener hiddenChanges=(prefs,key)->{
        if(key==null||HandleHiddenApps.KEY.equals(key))updatePackages();
    };

    // Both services run in this process on the main thread. Never start the
    // sidebar or broadcast a foreground package because of an accessibility event.
    static void observeHandle(Runnable observer) {
        visibilityChanged=observer;
        if(connected!=null)connected.updatePackages();
    }

    static boolean hideHandle() {
        return connected!=null&&connected.hidden;
    }

    /** Fixed, user-selected system controls only. No screen reading or automatic gestures. */
    static boolean performHandleAction(int action){
        ForegroundEnableService service=connected;
        if(service==null||!HandleActionsPolicy.needsAccessibility(action)
                ||!HandleActionsActivity.unlocked(service)
                ||(HandleActionsActivity.config(service)&action)==0)return false;
        int global;
        switch(action){
            case HandleActionsPolicy.RECENTS:global=GLOBAL_ACTION_RECENTS;break;
            case HandleActionsPolicy.NOTIFICATIONS:global=GLOBAL_ACTION_NOTIFICATIONS;break;
            case HandleActionsPolicy.QUICK_SETTINGS:global=GLOBAL_ACTION_QUICK_SETTINGS;break;
            case HandleActionsPolicy.LOCK_SCREEN:global=GLOBAL_ACTION_LOCK_SCREEN;break;
            case HandleActionsPolicy.SCREENSHOT:global=GLOBAL_ACTION_TAKE_SCREENSHOT;break;
            default:return false;
        }
        if(android.os.Build.VERSION.SDK_INT>=30){
            boolean available=false;
            for(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction candidate:service.getSystemActions())
                if(candidate.getId()==global){available=true;break;}
            if(!available)return false;
        }
        return service.performGlobalAction(global);
    }

    private void setHidden(boolean value) {
        if(hidden==value)return;
        hidden=value;
        if(visibilityChanged!=null)visibilityChanged.run();
    }

    private boolean isActivity(String pkg,CharSequence type) {
        if(type==null||type.length()==0)return false;
        String name=type.toString();
        if(name.startsWith("."))name=pkg+name;
        try{
            getPackageManager().getActivityInfo(new ComponentName(pkg,name),0);
            return true;
        }catch(PackageManager.NameNotFoundException|SecurityException notAnActivity){return false;}
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener changes=(prefs,key)->{
        budget.reset();
        rebuildDependencies();
        updatePackages();
    };
    private void rebuildDependencies(){
        helperOwners.clear();gamesOwners.clear();
        for(String owner:EnableRules.targets(this)){
            for(String helper:EnableRules.helpers(this,owner))
                helperOwners.computeIfAbsent(helper,k->new java.util.HashSet<>()).add(owner);
            for(AccessibilityDemand.Rule action:EnableRules.accessibility(this,owner))
                helperOwners.computeIfAbsent(AccessibilityKeepAlivePolicy.pkg(action.id),k->new java.util.HashSet<>()).add(owner);
            if(EnableRules.allGames(this,owner))gamesOwners.add(owner);
        }
    }
    private void invalidatePackage(String pkg){
        if(pkg==null)return;
        if(targets.contains(pkg))budget.invalidate(pkg);
        java.util.Set<String> owners=helperOwners.get(pkg);
        if(owners!=null)for(String owner:owners)budget.invalidate(owner);
        for(String owner:gamesOwners)budget.invalidate(owner);
    }
    /** All verified freezer providers also notify here, including hidden Dhizuku packages. */
    static void packageChanged(String pkg){
        if(connected==null)return;
        if(android.os.Looper.myLooper()==android.os.Looper.getMainLooper()){
            if(connected!=null)connected.invalidatePackage(pkg);
        }else new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
            if(connected!=null)connected.invalidatePackage(pkg);
        });
    }
    private void watchPackageChanges(boolean wanted){
        if(packageReceiverRegistered==wanted)return;
        if(wanted){
            IntentFilter filter=new IntentFilter(Intent.ACTION_PACKAGE_CHANGED);
            filter.addAction(Intent.ACTION_PACKAGE_ADDED);
            filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
            filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
            filter.addDataScheme("package");
            if(android.os.Build.VERSION.SDK_INT>=33)registerReceiver(packageChanges,filter,Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(packageChanges,filter);
        }else unregisterReceiver(packageChanges);
        packageReceiverRegistered=wanted;
    }

    static boolean enabled(Context context) {
        AccessibilityManager manager=context.getSystemService(AccessibilityManager.class);
        if(manager==null)return false;
        ComponentName own=new ComponentName(context,ForegroundEnableService.class);
        for(AccessibilityServiceInfo info:manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)){
            android.content.pm.ServiceInfo service=info.getResolveInfo().serviceInfo;
            if(own.equals(new ComponentName(service.packageName,service.name)))return true;
        }
        return false;
    }

    @Override protected void onServiceConnected(){
        super.onServiceConnected();
        if(rules!=null)rules.unregisterOnSharedPreferenceChangeListener(changes);
        if(sidebar!=null)sidebar.unregisterOnSharedPreferenceChangeListener(hiddenChanges);
        rules=EnableRules.prefs(this);
        rules.registerOnSharedPreferenceChangeListener(changes);
        sidebar=Ui.prefs(this);
        sidebar.registerOnSharedPreferenceChangeListener(hiddenChanges);
        connected=this;
        initialFilter=true;
        rebuildDependencies();
        updatePackages();
    }

    private void updatePackages(){
        AccessibilityServiceInfo info=getServiceInfo();
        if(info==null)return;
        List<String> newTargets=EnableRules.targets(this);
        java.util.Set<String> newExcluded=visibilityChanged==null
                ?java.util.Collections.emptySet():HandleHiddenApps.selected(this);
        boolean changed=!newExcluded.equals(excluded);
        // Listen to other apps only while excluding at least one package, so
        // the handle can return on leaving an excluded app. Otherwise restore
        // the original tight package filter (empty means ALL to Android).
        info.eventTypes=newTargets.isEmpty()&&newExcluded.isEmpty()?0:AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        info.packageNames=!newExcluded.isEmpty()?null
                :newTargets.isEmpty()?new String[]{getPackageName()}:newTargets.toArray(new String[0]);
        if(changed||!newTargets.equals(targets)||initialFilter) {
            setServiceInfo(info);
            initialFilter=false;
        }
        targets=newTargets;
        excluded=newExcluded;
        watchPackageChanges(!targets.isEmpty());
        budget.retain(new java.util.HashSet<>(targets));
        if(changed)setHidden(false);
        pending.retainAll(targets);
        if(active!=null&&!targets.contains(active)){
            if(run!=null){run.close();run=null;}
            active=null;
            next();
        }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        if(event==null||event.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                ||event.getPackageName()==null||!ManualData.interactive(this))return;
        String pkg=event.getPackageName().toString();
        if(!excluded.isEmpty()) {
            boolean shouldHide=excluded.contains(pkg);
            // Popup menus, the keyboard, and notification shade generate
            // window events too. Only an actual installed Activity switches state.
            if(shouldHide!=hidden&&isActivity(pkg,event.getClassName()))setHidden(shouldHide);
        }
        if(!targets.contains(pkg)||pkg.equals(active))return;
        if(!budget.due(pkg,android.os.SystemClock.elapsedRealtime()))return;
        pending.add(pkg);
        next();
    }

    private void next(){
        if(run!=null||!ManualData.interactive(this)){if(run==null)pending.clear();return;}
        while(!pending.isEmpty()){
            String pkg=pending.iterator().next();
            pending.remove(pkg);
            if(!targets.contains(pkg)||!budget.due(pkg,android.os.SystemClock.elapsedRealtime()))continue;
            active=pkg;
            run=EnableRuleRun.forRule(this,pkg,EnableRuleReport.DETECTION,failures->{
                run=null;
                active=null;
                long now=android.os.SystemClock.elapsedRealtime();
                budget.completed(pkg,now,failures>0);
                if(failures>0&&budget.notice(pkg,now)){
                    android.util.Log.i("EdgeSwitchRules","Passive helper warning shown");
                    android.widget.Toast.makeText(this,
                            "EdgeSwitch: a configured helper or accessibility action could not be verified. Open Enable rules for details.",
                            android.widget.Toast.LENGTH_LONG).show();
                }
                next();
            });
            if(run!=null){run.start();return;}
            budget.completed(pkg,android.os.SystemClock.elapsedRealtime(),false);
            active=null;
        }
    }
    @Override public void onInterrupt(){stopRules();}
    @Override public boolean onUnbind(Intent intent){
        stopRules();
        watchPackageChanges(false);
        releaseHandleState();
        return super.onUnbind(intent);
    }
    private void releaseHandleState(){
        if(connected==this){
            connected=null;
            setHidden(false);
        }
    }
    private void stopRules(){
        if(run!=null){run.close();run=null;}
        active=null;
        pending.clear();
        budget.reset();
    }
    @Override public void onDestroy(){
        stopRules();
        watchPackageChanges(false);
        releaseHandleState();
        if(rules!=null){rules.unregisterOnSharedPreferenceChangeListener(changes);rules=null;}
        if(sidebar!=null){sidebar.unregisterOnSharedPreferenceChangeListener(hiddenChanges);sidebar=null;}
        super.onDestroy();
    }
}
