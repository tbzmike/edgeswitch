package za.co.edgeswitch.undotest;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public final class FreezeUndoInstrumentation extends Instrumentation {
    private static final String APP="za.co.edgeswitch.sidebar";
    private static final String A="za.co.edgeswitch.testfixture",B="za.co.edgeswitch.filehandler";
    private static final int DISABLED_USER=PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER;
    Context app;
    UiAutomation ui;
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle report=new Bundle();
        try{
            app=getTargetContext();ui=getUiAutomation();
            runOnMainSync(()->app.stopService(new Intent().setComponent(
                    new ComponentName(APP,APP+".SidebarService"))));
            status("Undo test: starting the first manual freeze.");

            app.getSharedPreferences("auto_freeze",0).edit().remove("lock_freezer_entry")
                    .putString("freeze_provider","SHIZUKU").commit();
            save(Collections.emptySet(),true);
            save(new LinkedHashSet<>(Arrays.asList(A,B)),false);
            shell("pm enable --user 0 "+A);
            shell("pm enable --user 0 "+B);

            freeze();
            has("Frozen: 2");
            expect(A,DISABLED_USER);expect(B,DISABLED_USER);
            // Simulate a later Android settings change without removing package data.
            status("Undo test: first batch froze both apps.");
            shell("pm enable --user 0 "+B);
            require(enabled(B),"The external change did not enable the second app.");
            undo();
            has("Restored: 1");
            has("Skipped because the app changed: 1");
            require(enabled(A),"Undo did not re-enable the first app.");
            require(enabled(B),"Undo altered the app that was enabled outside EdgeSwitch.");
            tap("Done");

            status("Undo test: restored only the unchanged app; testing an app already frozen.");
            shell("pm disable-user --user 0 "+B);
            expect(B,DISABLED_USER);
            tap("Bulk actions");
            tap("Freeze all checked apps");
            tap("Freeze 2");
            has("Freeze All report");
            has("Frozen: 1");
            has("Already frozen: 1");
            undo();
            require(enabled(A),"Undo did not re-enable the only app changed by the batch.");
            expect(B,DISABLED_USER);
            tap("Done");

            report.putString("stream","\nPASS: Freeze All and Undo restore only unchanged apps modified by their batch; pre-frozen and externally changed apps retain their state.\n");
            finish(Activity.RESULT_OK,report);
        }catch(Throwable failure){
            report.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED,report);
        }finally{
            try{shell("pm enable --user 0 "+A);shell("pm enable --user 0 "+B);}catch(Exception ignored){}
        }
    }
    private void save(Set<String> pkgs,boolean system)throws Exception{
        Class<?> freezer=app.getClassLoader().loadClass(APP+".AutoFreeze");
        Method method=freezer.getDeclaredMethod("save",Context.class,Set.class,boolean.class);
        method.setAccessible(true);
        require(Boolean.TRUE.equals(method.invoke(null,app,pkgs,system)),"Could not set only test packages.");
    }
    private void freeze(){
        Intent open=new Intent(APP+".action.FREEZE_ALL")
                .setComponent(new ComponentName(APP,APP+".AutoFreezeActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        runOnMainSync(()->app.startActivity(open));
        tap("Freeze 2");
        has("Freeze All report");
    }
    private void undo(){
        tap("Undo Freeze All");
        tap("Restore");
        has("Undo Freeze All complete");
    }
    private boolean enabled(String pkg)throws Exception{
        int state=app.getPackageManager().getApplicationEnabledSetting(pkg);
        return state==PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                ||state==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                &&app.getPackageManager().getApplicationInfo(pkg,0).enabled;
    }
    private void expect(String pkg,int state){
        int actual=app.getPackageManager().getApplicationEnabledSetting(pkg);
        require(actual==state,"Wrong enabled state for "+pkg+": "+actual+" instead of "+state);
    }
    private void has(String label){require(waitFor(label,false),"Did not display "+label);}
    private void tap(String label){require(waitFor(label,true),"Did not tap "+label+": "+visible(ui.getRootInActiveWindow(),0));}
    private String visible(AccessibilityNodeInfo n,int depth){
        if(n==null||depth>7)return "";
        String s=String.valueOf(n.getText());
        for(int i=0;i<n.getChildCount()&&s.length()<1200;i++)s+=" "+visible(n.getChild(i),depth+1);
        return s;
    }
    private boolean waitFor(String label,boolean click){
        long deadline=SystemClock.elapsedRealtime()+45_000;
        do{
            AccessibilityNodeInfo node=find(ui.getRootInActiveWindow(),label,click);
            if(node!=null){
                if(!click)return true;
                for(int i=0;i<4&&node!=null;i++,node=node.getParent())
                    if(node.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;
            }
            SystemClock.sleep(200);
        }while(SystemClock.elapsedRealtime()<deadline);
        return false;
    }
    private AccessibilityNodeInfo find(AccessibilityNodeInfo n,String label,boolean exact){
        if(n==null)return null;
        String value=String.valueOf(n.getText());
        if(APP.contentEquals(String.valueOf(n.getPackageName()))
                &&(exact?label.equalsIgnoreCase(value):value.contains(label)))return n;
        for(int i=0;i<n.getChildCount();i++){
            AccessibilityNodeInfo match=find(n.getChild(i),label,exact);
            if(match!=null)return match;
        }
        return null;
    }
    private void shell(String command)throws Exception{
        try(ParcelFileDescriptor f=ui.executeShellCommand(command);
            java.io.InputStream s=new ParcelFileDescriptor.AutoCloseInputStream(f)){
            byte[] bytes=new byte[512];while(s.read(bytes)!=-1){} // Wait for command completion.
        }
    }
    private void status(String message){Bundle b=new Bundle();b.putString("stream","\n"+message+"\n");sendStatus(1,b);}
    private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
