package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.os.Bundle;
import android.widget.Toast;

/** Run a specific launcher component or a saved publisher shortcut chosen when pinning. */
public final class FreezerShortcutActivity extends Activity {
    static Intent intent(Context c,ComponentName launcher,String key){
        Intent out=new Intent(c,FreezerShortcutActivity.class).setAction(Intent.ACTION_VIEW);
        if(key!=null)out.putExtra("shortcut",key);
        else if(launcher!=null)out.putExtra(EnableActivity.TARGET,launcher.flattenToString());
        return out.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
    private static final String APP_INFO="pinned_app_info";
    static Intent appInfo(Context c,String packageName){
        return new Intent(c,FreezerShortcutActivity.class).setAction(Intent.ACTION_VIEW)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(APP_INFO,packageName);
    }
    static java.util.Set<String> protectedKeys(Context c){
        return new java.util.HashSet<>(c.getSharedPreferences("freezer_home_shortcuts",MODE_PRIVATE)
                .getStringSet("pinned",java.util.Collections.emptySet()));
    }
    static synchronized boolean reserve(Context c,String key){
        java.util.Set<String> keys=protectedKeys(c);
        if(keys.contains(key))return true;
        if(keys.size()>=64)return false;
        keys.add(key);
        return c.getSharedPreferences("freezer_home_shortcuts",MODE_PRIVATE).edit().putStringSet("pinned",keys).commit();
    }
    private EnableRuleRun ruleRun;
    private boolean appLockWaiting;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        String key=getIntent().getStringExtra("shortcut");
        String target=getIntent().getStringExtra(EnableActivity.TARGET);
        String info=getIntent().getStringExtra(APP_INFO);
        try {
            if(info!=null&&target==null&&key==null){
                if(!EnableRules.valid(this,info)){finish();return;}
                ApplicationInfo app=getPackageManager().getApplicationInfo(info,AppLaunch.MATCH_INACTIVE);
                if((app.flags&ApplicationInfo.FLAG_INSTALLED)!=0)
                    startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.fromParts("package",info,null)));
            } else if(key!=null&&SavedShortcuts.find(this,key)!=null){
                SearchAction shortcut=SavedShortcuts.find(this,key);
                if(shortcut==null){finish();return;}
                withRule(shortcut.contact?null:shortcut.packageName,AccessibilityDemand.route(null,shortcut),()->{
                    startActivity(SavedShortcutLaunchActivity.intent(this,key));
                });
                return;
            } else if(target!=null&&key==null){
                ComponentName component=ComponentName.unflattenFromString(target);
                if(component==null){finish();return;}
                String pkg=component.getPackageName();
                boolean hidden=DhizukuFreezer.owns(this,pkg);
                if(!hidden&&(!EnableRules.valid(this,pkg)||!SavedAppPairs.selectableLauncher(this,component))){finish();return;}
                withRule(pkg,AccessibilityDemand.route(component,null),()->openComponent(component,target));
                return;
            } else Toast.makeText(this,"This launcher shortcut is unavailable.",Toast.LENGTH_SHORT).show();
        } catch(android.content.pm.PackageManager.NameNotFoundException|RuntimeException removed){
            Toast.makeText(this,"This app is no longer available.",Toast.LENGTH_SHORT).show();
        }
        finish();
    }

    private void withRule(String pkg,String route,Runnable open){
        ruleRun=EnableRuleRun.forLaunch(this,pkg,route,failed->{
            ruleRun=null;
            if(isFinishing()||isDestroyed())return;
            if(failed>0){EnableRuleRun.showBlocked(this);finish();}
            else finishLaunch(open);
        });
        if(ruleRun==null)finishLaunch(open);
        else ruleRun.start();
    }

    private void finishLaunch(Runnable open){
        try{open.run();}
        catch(RuntimeException unavailable){
            Toast.makeText(this,"This launcher shortcut is unavailable.",Toast.LENGTH_SHORT).show();
        }finally{if(!appLockWaiting)finish();}
    }

    private void openComponent(ComponentName component,String target){
        if(!EnableRules.enabled(this,component.getPackageName())){
            startActivity(new Intent(this,EnableActivity.class).putExtra(EnableActivity.TARGET,target)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        Intent launch=AppLaunch.enabledIntent(getPackageManager(),component);
        if(launch==null)Toast.makeText(this,"This app has no launchable screen.",Toast.LENGTH_SHORT).show();
        else{
            ComponentName exact=launch.getComponent();
            if(AppLockController.intercept(this,exact.getPackageName(),exact.getClassName(),()->{
                appLockWaiting=false;
                if(!isFinishing()&&!isDestroyed())finishLaunch(()->openComponent(component,target));
            },this::finish)){appLockWaiting=true;return;}
            startActivity(launch);AppLaunch.remember(this,exact);
        }
    }

    @Override protected void onDestroy(){
        if(ruleRun!=null)ruleRun.close();
        super.onDestroy();
    }
}
