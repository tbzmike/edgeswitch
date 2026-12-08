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
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        String key=getIntent().getStringExtra("shortcut");
        String target=getIntent().getStringExtra(EnableActivity.TARGET);
        try {
            if(key!=null&&SavedShortcuts.find(this,key)!=null){
                startActivity(SavedShortcutLaunchActivity.intent(this,key));
            } else if(target!=null&&key==null){
                ComponentName component=ComponentName.unflattenFromString(target);
                if(component==null||!EnableRules.valid(this,component.getPackageName())){finish();return;}
                ApplicationInfo app=getPackageManager().getApplicationInfo(component.getPackageName(),AppLaunch.MATCH_INACTIVE);
                if(AppLaunch.isDisabled(getPackageManager(),app))startActivity(new Intent(this,EnableActivity.class)
                        .putExtra(EnableActivity.TARGET,target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                else {
                    Intent launch=AppLaunch.enabledIntent(getPackageManager(),component);
                    if(launch==null){Toast.makeText(this,"This app has no launchable screen.",Toast.LENGTH_SHORT).show();}
                    else{startActivity(launch);AppLaunch.remember(this,component);}
                }
            } else Toast.makeText(this,"This launcher shortcut is unavailable.",Toast.LENGTH_SHORT).show();
        } catch(android.content.pm.PackageManager.NameNotFoundException|RuntimeException removed){
            Toast.makeText(this,"This app is no longer available.",Toast.LENGTH_SHORT).show();
        }
        finish();
    }
}
