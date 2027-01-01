package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import java.io.FileInputStream;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.concurrent.atomic.AtomicInteger;

public final class AppLockTrustDeviceTest extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    static void require(boolean ok,String text){if(!ok)throw new AssertionError(text);}
    private void shell(String command)throws Exception{
        ParcelFileDescriptor fd=getUiAutomation().executeShellCommand(command);
        try(FileInputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)){byte[] b=new byte[1024];while(in.read(b)>=0){}}
    }
    private View find(View root,String text){
        if(root instanceof TextView&&text.contentEquals(((TextView)root).getText()))return root;
        if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){View v=find(g.getChildAt(i),text);if(v!=null)return v;}}
        return null;
    }
    private boolean has(Activity a,String text){
        final boolean[] result={false};runOnMainSync(()->result[0]=find(a.getWindow().getDecorView(),text)!=null);return result[0];
    }
    private void await(Activity a,String text)throws Exception{
        long end=SystemClock.elapsedRealtime()+20_000L;
        while(!has(a,text)&&SystemClock.elapsedRealtime()<end)Thread.sleep(200);
        require(has(a,text),"missing UI: "+text);
    }
    private void tap(Activity a,String text)throws Exception{
        await(a,text);final boolean[] ok={false};runOnMainSync(()->{View v=find(a.getWindow().getDecorView(),text);if(v!=null&&v.isEnabled())ok[0]=v.performClick();});
        require(ok[0],"could not tap "+text);
    }
    private boolean focused(Activity a){
        final boolean[] focused={false};runOnMainSync(()->focused[0]=a.hasWindowFocus());return focused[0];
    }
    private void awaitOwnFocus(Activity a)throws Exception{
        long end=SystemClock.elapsedRealtime()+20_000L;
        while(!focused(a)&&SystemClock.elapsedRealtime()<end)Thread.sleep(200L);
        require(focused(a),"target settings did not regain window focus");
    }
    private boolean pinEntry(AccessibilityNodeInfo node){
        if(node==null||!node.isVisibleToUser())return false;
        String cls=String.valueOf(node.getClassName()),desc=String.valueOf(node.getContentDescription());
        String id=String.valueOf(node.getViewIdResourceName());
        if("PIN area".equalsIgnoreCase(desc)||"PIN area".equalsIgnoreCase(String.valueOf(node.getText()))
                ||(cls.endsWith("EditText")&&node.isEnabled())
                ||id.endsWith("/pinEntry")||id.endsWith("/pin_entry"))return true;
        for(int i=0;i<node.getChildCount();i++){
            AccessibilityNodeInfo child=node.getChild(i);
            try{if(pinEntry(child))return true;}finally{if(child!=null)child.recycle();}
        }
        return false;
    }
    private void awaitNativePin()throws Exception{
        long end=SystemClock.elapsedRealtime()+25_000L;
        while(SystemClock.elapsedRealtime()<end){
            AccessibilityNodeInfo window=getUiAutomation().getRootInActiveWindow();
            if(window!=null)try{
                String pkg=String.valueOf(window.getPackageName());
                boolean system=pkg.equals("com.android.systemui")||pkg.equals("com.android.settings")||pkg.equals("android");
                if(system){
                    boolean opened=false;
                    for(AccessibilityNodeInfo n:window.findAccessibilityNodeInfosByText("Use PIN")){
                        try{if("Use PIN".equals(String.valueOf(n.getText()))&&n.isVisibleToUser()&&n.isEnabled()
                                &&n.performAction(AccessibilityNodeInfo.ACTION_CLICK)){opened=true;break;}}
                        finally{n.recycle();}
                    }
                    if(!opened&&pinEntry(window)){Thread.sleep(350L);return;}
                }
            }finally{window.recycle();}
            Thread.sleep(200L);
        }
        throw new AssertionError("native PIN entry never became visible");
    }
    private void auth(Activity a,boolean cancel)throws Exception{
        awaitOwnFocus(a);
        tap(a,"Unlock trusted settings");
        // Credential launch can be followed by a SystemUI dialog on Android 16. Do not
        // press Back/input until that actual dialog is visible, or two prompt sessions can race.
        awaitNativePin();
        // The Android 14 SystemUI PIN dialog can expose its accessibility tree
        // during its enter animation before it accepts Back. Re-observe after
        // a brief stable interval rather than assuming a visible node is interactive.
        Thread.sleep(1300L);
        awaitNativePin();
        if(cancel){
            shell("input keyevent KEYCODE_BACK");
            long until=SystemClock.elapsedRealtime()+4000L;
            while(!focused(a)&&SystemClock.elapsedRealtime()<until)Thread.sleep(200L);
            if(!focused(a)){
                // Retry only if the same real native PIN surface is still visible.
                awaitNativePin();shell("input keyevent KEYCODE_BACK");
            }
        }
        else{shell("input text 4826");shell("input keyevent KEYCODE_ENTER");}
        awaitOwnFocus(a);
        Thread.sleep(300L);
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        Activity a=null;
        AppLockTrust.Monitor monitor=null;
        try{
            Context c=getTargetContext();
            require(AppLockTrust.secure(c),"emulator must have enrolled PIN and be unlocked");
            require(!AppLockTrust.enabled(c)&&!AppLockTrust.trusted(c),"trust must default off");
            a=startActivitySync(new Intent(c,AppLockTrustActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            await(a,"Unlock trusted settings");
            require(!has(a,"Enable trusted context unlocking"),"private settings visible before auth");
            auth(a,true);await(a,"Unlock trusted settings");
            require(!has(a,"Enable trusted context unlocking"),"cancel exposed private settings");
            auth(a,false);await(a,"Enable trusted context unlocking");
            await(a,"Add current Wi-Fi connection");
            await(a,"Choose paired Bluetooth devices");
            await(a,"Set trusted location using current position");
            LinkedHashSet<String>wifi=new LinkedHashSet<>();wifi.add("2\nAA:BB:CC:DD:EE:11\nTrust fixture");
            LinkedHashMap<String,String> bt=new LinkedHashMap<>();bt.put("AA:BB:CC:DD:EE:22","Bond fixture");
            AppLockTrust.Rules rules=new AppLockTrust.Rules(wifi,bt,new AppLockTrust.Place(0,0,100));
            require(AppLockTrust.save(c,true,rules),"could not seal test rules");
            require(AppLockTrust.enabled(c)&&AppLockTrust.rules(c).wifi.equals(wifi),"sealed rules not persisted");
            String stored=AppLockTrust.prefs(c).getAll().toString();
            require(!stored.contains("Trust fixture")&&!stored.contains("AA:BB:CC:DD:EE"),"rule identities were stored in clear text");
            require(!AppLockTrust.trusted(c),"no monitor but trust granted");
            AtomicInteger changes=new AtomicInteger();monitor=new AppLockTrust.Monitor(c,changes::incrementAndGet);
            final AppLockTrust.Monitor m=monitor;runOnMainSync(m::start);Thread.sleep(700L);
            require(!AppLockTrust.trusted(c),"synthetic identities or missing grants erroneously trusted");
            require(changes.get()>0,"monitor did not signal initial context");
            runOnMainSync(m::stop);monitor=null;
            require(!AppLockTrust.trusted(c),"trust continued after monitor stop");
            require(AppLockTrust.clear(c)&&!AppLockTrust.enabled(c)&&!AppLockTrust.trusted(c),"clear failed closed");
            // Leaving the settings page must never keep a permanent configuration grant.
            final Activity activity=a;runOnMainSync(activity::finish);a=null;
            Activity reopened=startActivitySync(new Intent(c,AppLockTrustActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            try{await(reopened,"Unlock trusted settings");require(!has(reopened,"Enable trusted context unlocking"),"new entry reused stale auth");}
            finally{runOnMainSync(reopened::finish);}
            result.putString("stream","\nPASS: Android trusted-context settings gate, native PIN cancellation and success, encrypted local rule record, fail-closed without a matching context, and monitor teardown.\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){
            result.putString("stream","\nFAIL: "+t.toString()+"\n");
            finish(Activity.RESULT_CANCELED,result);
        }finally{
            if(monitor!=null){final AppLockTrust.Monitor m=monitor;runOnMainSync(m::stop);}
            if(a!=null){final Activity activity=a;runOnMainSync(activity::finish);}
        }
    }
}
