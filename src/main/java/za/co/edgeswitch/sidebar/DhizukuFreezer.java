package za.co.edgeswitch.sidebar;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import com.rosan.dhizuku.api.Dhizuku;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

final class DhizukuFreezer {
    static final String MANAGER="com.rosan.dhizuku";
    static final String PACKAGE_SCOPE=DevicePolicyManager.DELEGATION_PACKAGE_ACCESS;
    private static final String FROZEN="frozen";
    private DhizukuFreezer(){}
    static boolean initialize(Context c){
        try {
            DevicePolicyManager dpm=c.getSystemService(DevicePolicyManager.class);
            return dpm!=null && dpm.isDeviceOwnerApp(MANAGER) && Dhizuku.init(c.getApplicationContext());
        } catch(RuntimeException|LinkageError x){return false;}
    }
    static boolean enable(Context c){
        if(!initialize(c)||!Dhizuku.isPermissionGranted())return false;
        try{
            ArrayList<String> scopes=new ArrayList<>(Arrays.asList(Dhizuku.getDelegatedScopes()));
            if(!scopes.contains(PACKAGE_SCOPE)){
                scopes.add(PACKAGE_SCOPE);
                Dhizuku.setDelegatedScopes(scopes.toArray(new String[0]));
            }
            return Arrays.asList(Dhizuku.getDelegatedScopes()).contains(PACKAGE_SCOPE);
        }catch(RuntimeException x){return false;}
    }
    static boolean ready(Context c){
        try{
            return initialize(c)&&Dhizuku.isPermissionGranted()
                    && Arrays.asList(Dhizuku.getDelegatedScopes()).contains(PACKAGE_SCOPE);
        }catch(RuntimeException x){return false;}
    }
    private static SharedPreferences ledger(Context c){
        return c.getSharedPreferences("dhizuku_freezer",Context.MODE_PRIVATE);
    }
    static Set<String> owned(Context c){
        return new HashSet<>(ledger(c).getStringSet(FROZEN,Collections.emptySet()));
    }
    static boolean owns(Context c,String pkg){
        return pkg!=null&&ledger(c).getStringSet(FROZEN,Collections.emptySet()).contains(pkg);
    }
    static ComponentName launcher(Context c,String pkg){
        ComponentName name=ComponentName.unflattenFromString(ledger(c).getString("launcher:"+pkg,""));
        return name!=null&&name.getPackageName().equals(pkg)?name:null;
    }
    static String label(Context c,String pkg){return ledger(c).getString("label:"+pkg,pkg);}
    private static boolean record(Context c,String pkg,String label,ComponentName launcher,boolean keep){
        Set<String> list=owned(c);
        if(keep)list.add(pkg);else list.remove(pkg);
        SharedPreferences.Editor editor=ledger(c).edit().putStringSet(FROZEN,list);
        if(keep){
            editor.putString("label:"+pkg,label);
            if(launcher!=null)editor.putString("launcher:"+pkg,launcher.flattenToString());
            else editor.remove("launcher:"+pkg);
        }else editor.remove("label:"+pkg).remove("launcher:"+pkg);
        return editor.commit();
    }
    static boolean eligible(Context c,ApplicationInfo a,Set<String> protectedApps){
        return !EnableCommand.providerProtected(a.packageName)&&!c.getPackageName().equals(a.packageName)
                && a.uid>=android.os.Process.FIRST_APPLICATION_UID
                && !AutoFreeze.system(a)&&AutoFreeze.manageable(c,a)
                && !FreezerSystemTargets.protectedPackage(a,false,protectedApps);
    }
    static boolean change(Context c,String pkg,String label,boolean freeze){
        return change(c,pkg,label,freeze,()->ManualData.interactive(c));
    }
    static boolean change(Context c,String pkg,String label,boolean freeze,
                          java.util.function.BooleanSupplier allowed){
        return change(c,pkg,label,freeze,allowed,false);
    }
    static boolean change(Context c,String pkg,String label,boolean freeze,
                          java.util.function.BooleanSupplier allowed,boolean allowSystem){
        AccessibilityKeepAlive.Freeze keep=AccessibilityKeepAlive.beforeFreeze(c,pkg,freeze);
        boolean confirmed=false;
        try{return confirmed=changeRaw(c,pkg,label,freeze,allowed,allowSystem);}
        finally{AccessibilityKeepAlive.afterChange(c,pkg,keep,freeze,confirmed);}
    }
    private static synchronized boolean changeRaw(Context c,String pkg,String label,boolean freeze,
                                       java.util.function.BooleanSupplier allowed,boolean allowSystem){
        if(pkg==null||!RecentDismissPolicy.validPackage(pkg)||MANAGER.equals(pkg)
                ||freeze&&EnableCommand.providerProtected(pkg)||!allowed.getAsBoolean()||!ready(c))return false;
        DevicePolicyManager policy=c.getSystemService(DevicePolicyManager.class);
        boolean ours=owns(c,pkg);
        try {
            if(freeze){
                ApplicationInfo a=c.getPackageManager().getApplicationInfo(pkg,0);
                boolean supported=AutoFreeze.system(a)
                        ?allowSystem&&AutoFreeze.manageable(c,a)&&FreezerSystemTargets.canChange(c,pkg,true)
                        :eligible(c,a,FreezerSystemTargets.active(c));
                if(!supported||AppLaunch.isDisabled(c.getPackageManager(),a))return false;
                if(policy.isApplicationHidden(null,pkg))return ours;
                // Write before changing policy. An interrupted call remains safely recoverable.
                Intent launch=c.getPackageManager().getLaunchIntentForPackage(pkg);
                ComponentName launcher=launch==null?null:launch.getComponent();
                if(!allowed.getAsBoolean()||!record(c,pkg,label,launcher,true))return false;
            } else if(!ours)return false;
            if(!allowed.getAsBoolean()){
                if(freeze)record(c,pkg,label,null,false);
                return false;
            }
            policy.setApplicationHidden(null,pkg,freeze);
            boolean hidden=policy.isApplicationHidden(null,pkg);
            if(!hidden)record(c,pkg,label,null,false);
            return hidden==freeze;
        }catch(PackageManager.NameNotFoundException|RuntimeException x){
            return false;
        }
    }
}
