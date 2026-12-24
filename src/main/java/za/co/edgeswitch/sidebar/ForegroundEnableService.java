package za.co.edgeswitch.sidebar;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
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
    private boolean initialFilter=true;
    private static ForegroundEnableService connected;
    private static Runnable visibilityChanged;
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
    private final SharedPreferences.OnSharedPreferenceChangeListener changes=(prefs,key)->updatePackages();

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
        info.packageNames=!newExcluded.isEmpty()?null
                :newTargets.isEmpty()?new String[]{getPackageName()}:newTargets.toArray(new String[0]);
        if(changed||!newTargets.equals(targets)||initialFilter) {
            setServiceInfo(info);
            initialFilter=false;
        }
        targets=newTargets;
        excluded=newExcluded;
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
        pending.add(pkg);
        next();
    }

    private void next(){
        if(run!=null||!ManualData.interactive(this)){if(run==null)pending.clear();return;}
        while(!pending.isEmpty()){
            String pkg=pending.iterator().next();
            pending.remove(pkg);
            if(!EnableRules.targets(this).contains(pkg))continue;
            active=pkg;
            run=EnableRuleRun.forRule(this,pkg,EnableRuleReport.DETECTION,failures->{
                run=null;
                active=null;
                if(failures>0)android.widget.Toast.makeText(this,
                        "EdgeSwitch: some helpers remain disabled. Check automatic enable access.",
                        android.widget.Toast.LENGTH_LONG).show();
                next();
            });
            if(run!=null){run.start();return;}
            active=null;
        }
    }
    @Override public void onInterrupt(){stopRules();}
    @Override public boolean onUnbind(Intent intent){
        stopRules();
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
    }
    @Override public void onDestroy(){
        stopRules();
        releaseHandleState();
        if(rules!=null){rules.unregisterOnSharedPreferenceChangeListener(changes);rules=null;}
        if(sidebar!=null){sidebar.unregisterOnSharedPreferenceChangeListener(hiddenChanges);sidebar=null;}
        super.onDestroy();
    }
}
