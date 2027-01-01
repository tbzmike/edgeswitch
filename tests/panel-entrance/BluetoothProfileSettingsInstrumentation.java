package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public final class BluetoothProfileSettingsInstrumentation extends Instrumentation {
    private static final String DEVICE="12:34:56:78:9A:03";
    private static final String FIRST="za.co.edgeswitch.testfixture";
    private static final String SECOND="za.co.edgeswitch.filehandler";
    @Override public void onCreate(Bundle arguments){super.onCreate(arguments);start();}

    @Override public void onStart(){
        Context app=getTargetContext();
        Bundle report=new Bundle();
        try{
            List<String> original=Arrays.asList(FIRST,SECOND), reversed=Arrays.asList(SECOND,FIRST);
            require(BluetoothPanelProfiles.save(app,DEVICE,"Test garage",original),"Could not seed profile");
            startActivitySync(new Intent(app,EnableRulesActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            String label=app.getPackageManager().getApplicationLabel(
                    app.getPackageManager().getApplicationInfo(FIRST,0)).toString();
            require(tap("Edit panel profile: Test garage",false),"Profile not visible in settings");
            require(tap("Move "+label+" down",true),"Could not reorder first app");
            require(tap("Cancel",false),"Could not cancel the edit");
            require(original.equals(packages(app)),"Cancel changed the stored order");

            require(tap("Edit panel profile: Test garage",false),"Could not reopen profile");
            require(tap("Move "+label+" down",true),"Could not reorder saved profile");
            require(tap("Save profile",false),"Could not save the new order");
            require(reversed.equals(packages(app)),"Saved profile order did not change");
            require(tap("Edit panel profile: Test garage",false),"Saved editor unavailable");
            require(tap("Remove profile",false),"Could not remove the profile");
            require(BluetoothPanelProfiles.load(app,DEVICE)==null,"Removed profile still exists");
            report.putString("stream","\nPASS: Bluetooth profile settings reorder, Cancel, save and remove.\n");
            finish(Activity.RESULT_OK,report);
        }catch(Throwable failure){
            report.putString("stream","\nFAIL: "+failure+"\n");
            finish(Activity.RESULT_CANCELED,report);
        }finally{BluetoothPanelProfiles.remove(app,DEVICE);}
    }

    private List<String> packages(Context app){
        BluetoothPanelProfiles.Profile profile=BluetoothPanelProfiles.load(app,DEVICE);
        return profile==null?java.util.Collections.emptyList():profile.packages;
    }
    private boolean tap(String label,boolean description){
        long until=SystemClock.elapsedRealtime()+14000;
        while(SystemClock.elapsedRealtime()<until){
            AtomicBoolean clicked=new AtomicBoolean();
            runOnMainSync(()->{
                List<View> windows=WindowInspector.getGlobalWindowViews();
                for(int i=windows.size()-1;i>=0;i--){
                    View target=find(windows.get(i),label,description);
                    if(target!=null){target.performClick();clicked.set(true);break;}
                }
            });
            if(clicked.get()){waitForIdleSync();return true;}
            SystemClock.sleep(150);
        }
        return false;
    }
    private static View find(View root,String label,boolean description){
        if(root==null||!root.isShown())return null;
        if(root.isEnabled()&&root.isClickable()){
            if(description&&label.contentEquals(String.valueOf(root.getContentDescription())))return root;
            if(!description&&root instanceof TextView&&label.contentEquals(((TextView)root).getText()))return root;
        }
        if(root instanceof ViewGroup){
            ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){
                View match=find(group.getChildAt(i),label,description);
                if(match!=null)return match;
            }
        }
        return null;
    }
    private static void require(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
}
