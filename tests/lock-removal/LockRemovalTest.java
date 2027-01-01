package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Collections;

/** A disposable same-signer emulator upgrade with actual legacy configuration. */
public final class LockRemovalTest extends Instrumentation {
    private static final String EDGE="za.co.edgeswitch.sidebar",FIXTURE="za.co.edgeswitch.testfixture";
    private boolean seed;
    @Override public void onCreate(Bundle args){super.onCreate(args);seed="true".equals(args.getString("seed"));start();}
    private static void check(boolean value,String description){if(!value)throw new AssertionError(description);}
    private String shell(String command)throws Exception{
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(command));ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];for(int n;(n=in.read(buffer))!=-1;)out.write(buffer,0,n);
            return out.toString("UTF-8");
        }
    }
    private boolean exists(PackageManager pm,String kind,String simple){
        ComponentName name=new ComponentName(EDGE,EDGE+"."+simple);
        try{switch(kind){case "activity":pm.getActivityInfo(name,PackageManager.MATCH_DISABLED_COMPONENTS);break;case "service":pm.getServiceInfo(name,PackageManager.MATCH_DISABLED_COMPONENTS);break;case "receiver":pm.getReceiverInfo(name,PackageManager.MATCH_DISABLED_COMPONENTS);break;default:throw new AssertionError(kind);}return true;}
        catch(PackageManager.NameNotFoundException no){return false;}
    }
    private boolean visible(AccessibilityNodeInfo node,String target){
        if(node==null)return false;try{if(node.isVisibleToUser()&&target.contentEquals(node.getText()==null?"":node.getText()))return true;
            for(int i=0;i<node.getChildCount();i++)if(visible(node.getChild(i),target))return true;return false;
        }finally{node.recycle();}
    }
    @Override public void onStart(){
        Bundle result=new Bundle(); Activity main=null;
        try{
            check("1".equals(shell("getprop ro.kernel.qemu").trim())||"1".equals(shell("getprop ro.boot.qemu").trim()),"Emulator only");
            Context c=getTargetContext();PackageManager pm=c.getPackageManager();
            SharedPreferences old=c.getSharedPreferences("private_app_lock",0),sidebar=c.getSharedPreferences("sidebar",0);
            if(seed){
                check(pm.getPackageInfo(EDGE,0).versionCode==244,"Wrong baseline");
                check(exists(pm,"activity","AppLockSettingsActivity")&&exists(pm,"service","AppLockService"),"baseline does not contain actual App Lock");
                check(old.edit().putBoolean("enabled",true).putBoolean("advanced",true).putBoolean("auto_add_new_apps",true)
                    .putStringSet("whole_apps",Collections.singleton(FIXTURE)).putStringSet("activity_features",Collections.singleton(FIXTURE+"/"+FIXTURE+".FixtureActivity")).commit(),"seed old active rules");
                check(sidebar.edit().putInt("recent_limit",73).commit(),"seed unrelated setting");
                result.putString("stream","\nPASS: seeded existing enabled App Lock and independent EdgeSwitch setting on 1.0.130.\n");
            }else{
                check(pm.getPackageInfo(EDGE,0).versionCode==245,"Wrong upgrade version");
                for(String a:new String[]{"AppLockSettingsActivity","AppLockControlsActivity","AppLockBackupActivity","AppLockTrustActivity","AppLockGateActivity","AppLockPreflightActivity"})check(!exists(pm,"activity",a),"retired Activity declared: "+a);
                for(String a:new String[]{"AppLockService","AppLockScreenService","AppLockTileService"})check(!exists(pm,"service",a),"retired Service declared: "+a);
                check(!exists(pm,"receiver","AppLockWidget"),"retired widget declared");
                for(String clazz:new String[]{"AppLockConfig","AppLockController","AppLockService","AppLockPassword"}){
                    try{Class.forName(EDGE+"."+clazz,false,c.getClassLoader());throw new AssertionError("retired implementation present: "+clazz);}catch(ClassNotFoundException expected){}
                }
                main=startActivitySync(new Intent(Intent.ACTION_MAIN).setClassName(EDGE,EDGE+".MainActivity").addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                check(!old.getBoolean("enabled",true)&&!old.getBoolean("auto_add_new_apps",true),"legacy feature state remained active");
                check(old.getStringSet("whole_apps",Collections.emptySet()).contains(FIXTURE),"unrelated migration erased prior private rule metadata");
                check(sidebar.getInt("recent_limit",0)==73,"unrelated Recents setting changed");
                check(exists(pm,"activity","FreezeAppsActivity")&&exists(pm,"service","ForegroundEnableService")&&exists(pm,"service","SidebarService"),"unrelated freezer/sidebar/enable functionality removed");
                // Trigger the exact app launch that was covered by the old stored rule.
                c.startActivity(new Intent(Intent.ACTION_MAIN).setClassName(FIXTURE,FIXTURE+".FixtureActivity").addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                long end=SystemClock.elapsedRealtime()+10000;boolean resumed=false;
                while(SystemClock.elapsedRealtime()<end){String dump=shell("dumpsys activity activities");if(java.util.Arrays.stream(dump.split("\n")).anyMatch(l->(l.contains("topResumedActivity")||l.contains("mResumedActivity"))&&l.contains(FIXTURE)&&l.contains("FixtureActivity"))){resumed=true;break;}SystemClock.sleep(250);}
                check(resumed,"previously protected fixture did not resume");
                check(!shell("dumpsys activity services "+EDGE).contains("AppLockService"),"retired detector still active");
                result.putString("stream","\nPASS: old App Lock components and implementation absent; previous rule inactive, fixture opens without EdgeSwitch gate, unrelated preference preserved.\n");
            }
            finish(Activity.RESULT_OK,result);
        }catch(Throwable e){result.putString("stream","\nFAIL: "+e+"\n"+android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);}
    }
}
