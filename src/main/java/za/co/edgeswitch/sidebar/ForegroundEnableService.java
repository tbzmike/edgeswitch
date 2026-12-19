package za.co.edgeswitch.sidebar;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import java.util.LinkedHashSet;
import java.util.List;

/** Opt-in, package-filtered window events only; no screen content, polling or app launch. */
public final class ForegroundEnableService extends AccessibilityService {
    private final LinkedHashSet<String> pending=new LinkedHashSet<>();
    private EnableRuleRun run;
    private String active;
    private SharedPreferences rules;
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
        rules=EnableRules.prefs(this);
        rules.registerOnSharedPreferenceChangeListener(changes);
        updatePackages();
    }

    private void updatePackages(){
        AccessibilityServiceInfo info=getServiceInfo();
        if(info==null)return;
        List<String> targets=EnableRules.targets(this);
        // Empty packageNames means ALL packages to Android, so use our own as a
        // harmless sentinel with no rule when no configured trigger exists.
        info.packageNames=targets.isEmpty()?new String[]{getPackageName()}:targets.toArray(new String[0]);
        setServiceInfo(info);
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
        if(!EnableRules.targets(this).contains(pkg)||pkg.equals(active))return;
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
    private void stopRules(){
        if(run!=null){run.close();run=null;}
        active=null;
        pending.clear();
    }
    @Override public void onDestroy(){
        stopRules();
        if(rules!=null){rules.unregisterOnSharedPreferenceChangeListener(changes);rules=null;}
        super.onDestroy();
    }
}
