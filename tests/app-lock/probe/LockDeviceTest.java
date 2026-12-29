package za.co.edgeswitch.applocktest;

import android.app.*;
import android.content.*;
import android.graphics.Rect;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;

public final class LockDeviceTest extends Instrumentation {
    private static final String EDGE="za.co.edgeswitch.sidebar",FIX="za.co.edgeswitch.lockfixture",PIN="4826";
    private UiAutomation ui;
    private Context c;
    private SharedPreferences prefs;
    private String phase="";
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            c=getTargetContext();ui=getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
            android.accessibilityservice.AccessibilityServiceInfo automation=ui.getServiceInfo();
            automation.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                |android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            ui.setServiceInfo(automation);
            prefs=c.getSharedPreferences("private_app_lock",0);
            phase="disposable emulator credential setup";
            if(!"1".equals(shell("getprop ro.kernel.qemu").trim())&&!"1".equals(shell("getprop ro.boot.qemu").trim()))throw new AssertionError("Emulator only");
            shell("svc power stayon true");shell("input keyevent KEYCODE_WAKEUP");
            shell("wm dismiss-keyguard");shell("input keyevent KEYCODE_HOME");
            android.app.KeyguardManager keyguard=c.getSystemService(android.app.KeyguardManager.class);
            waitUntil(()->keyguard!=null&&!keyguard.isDeviceLocked(),10000,"emulator initially unlocked");
            shell("locksettings set-pin "+PIN);
            waitUntil(()->keyguard.isDeviceSecure()&&!keyguard.isDeviceLocked(),8000,"emulator PIN configured");
            phase="service permission";
            // Bind after instrumenting the target process. Pre-binding in adb before
            // am instrument can kill the service process and leave old-OS access disconnected.
            shell("settings put secure accessibility_enabled 0");
            shell("settings delete secure enabled_accessibility_services");
            shell("settings put secure enabled_accessibility_services "+EDGE+"/"+EDGE+".AppLockService:"+EDGE+"/"+EDGE+".AppLockScreenService");
            shell("settings put secure accessibility_enabled 1");
            waitUntil(()->ready("AppLockService")&&ready("AppLockScreenService"),25000,"both services connected");
            phase="authenticated settings and whole app UI";
            startEdge("AppLockSettingsActivity");waitText("App Lock settings locked");
            press("Unlock App Lock settings");authenticate();waitText("Enable App Lock");
            press("Enable App Lock");waitUntil(()->prefs.getBoolean("enabled",false),4000,"master toggle");
            press("Choose whole apps (0)");waitText("Choose whole apps");
            filterApps();waitText("Lock Fixture");
            pressDescription("Protect Lock Fixture "+FIX);
            waitUntil(()->prefs.getStringSet("whole_apps",Collections.emptySet()).contains(FIX),4000,"selected app");
            home();
            phase="whole app external launch cancel/reopen";
            startFixture();waitCredential();shell("input keyevent KEYCODE_BACK");
            waitUntil(()->!isTop(FIX),5000,"cancel must leave protected app");
            startFixture();authenticate();waitText("Fixture home");
            home();startFixture();authenticate();waitText("Fixture home");
            phase="advanced exact activity UI";
            home();startEdge("AppLockSettingsActivity");waitText("Unlock App Lock settings");press("Unlock App Lock settings");authenticate();
            waitText("Advanced mode");press("Advanced mode");
            press("Choose whole apps (1)");filterApps();waitText("Lock Fixture");pressDescription("Protect Lock Fixture "+FIX);
            waitUntil(()->prefs.getStringSet("whole_apps",Collections.emptySet()).isEmpty(),4000,"whole rule removed");
            press("Back");press("Activity Browser (0 rules)");filterApps();waitText("Lock Fixture");press("Lock Fixture");
            waitText("Protected feature");pressDescription("Protect Protected feature "+FIX+".FeatureActivity · Internal");
            waitUntil(()->prefs.getStringSet("activity_features",Collections.emptySet()).contains(FIX+"/"+FIX+".FeatureActivity"),4000,"selected exact Activity");
            home();startFixture();waitText("Fixture home");assertNoGate("unprotected fixture main");
            press("Open protected feature");authenticate();waitText("Fixture protected feature");
            back();waitText("Fixture home");press("Open protected feature");authenticate();waitText("Fixture protected feature");
            phase="same-Activity exact screen header mark";
            home();
            runOnMainSync(()->{
                prefs.edit().putBoolean("screen_headers_enabled",true).apply();
                try{
                    Object marked=invoke("AppLockScreenService","arm",new Class<?>[]{Context.class,String.class,String.class,String.class},c,FIX,FIX+".SharedActivity","");
                    if(!Boolean.TRUE.equals(marked))throw new AssertionError("marker arm refused");
                }catch(Exception e){throw new RuntimeException(e);}
            });
            startFixture();waitText("Fixture home");press("Open shared screen A");
            waitText("Mark screen header");press("Mark screen header");
            waitUntil(()->prefs.getStringSet("screen_header_rules",Collections.emptySet()).size()==1,8000,"header rule stored");
            if(isCredential())authenticate();
            else{
                SystemClock.sleep(700);
                if(isCredential())authenticate();
            }
            waitText("Owner private conversation");
            String stored=prefs.getAll().toString();
            if(stored.contains("Owner private conversation")||stored.contains("Fixture message body"))throw new AssertionError("plaintext screen material in rule store");
            press("Switch to B");waitText("Public conversation");assertNoGate("distinct unprotected header same Activity");
            press("Switch to A");authenticate();waitText("Owner private conversation");
            press("Switch to B");waitText("Public conversation");press("Switch to A");authenticate();waitText("Owner private conversation");
            phase="master toggle off/on";
            home();runOnMainSync(()->prefs.edit().putBoolean("enabled",false).apply());
            startFixture();press("Open protected feature");waitText("Fixture protected feature");assertNoGate("master off");
            home();runOnMainSync(()->prefs.edit().putBoolean("enabled",true).apply());
            startFixture();press("Open protected feature");authenticate();waitText("Fixture protected feature");
            phase="backup export auth";
            home();startEdge("AppLockBackupActivity");waitText("Export protection rules");press("Export protection rules");waitCredential();
            shell("input keyevent KEYCODE_BACK");waitText("Export protection rules");
            phase="done";result.putString("stream","\nPASS: authenticated App Lock settings, whole-app external launch/cancel/relock, advanced exact internal Activity, distinct shared-screen header with no plaintext, master on/off, export auth.\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable e){
            result.putString("stream","\nFAIL "+phase+": "+android.util.Log.getStackTraceString(e)+"\ncurrent UI "+currentText()+"\n");
            finish(Activity.RESULT_CANCELED,result);
        }
    }
    private Object invoke(String type,String method,Class<?>[] sig,Object... args)throws Exception{
        Class<?> k=Class.forName(EDGE+"."+type,true,c.getClassLoader());Method m=k.getDeclaredMethod(method,sig);m.setAccessible(true);return m.invoke(null,args);
    }
    private boolean ready(String service){try{return Boolean.TRUE.equals(invoke(service,"ready",new Class<?>[]{Context.class},c));}catch(Exception e){return false;}}
    private void startEdge(String activity){c.startActivity(new Intent().setClassName(EDGE,EDGE+"."+activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
    private void startFixture(){shell("am start -n "+FIX+"/.MainActivity");}
    private void home(){shell("input keyevent KEYCODE_HOME");SystemClock.sleep(500);}
    private void back(){shell("input keyevent KEYCODE_BACK");SystemClock.sleep(400);}
    private boolean isTop(String pkg){try{for(String line:shell("dumpsys activity activities").split("\n"))if((line.contains("topResumedActivity")||line.contains("mResumedActivity"))&&line.contains(pkg+"/"))return true;return false;}catch(Exception x){return false;}}
    private boolean isCredential(){String t=shell("dumpsys activity activities");for(String line:t.split("\n"))
        if((line.contains("topResumedActivity")||line.contains("mResumedActivity"))&&(line.contains("ConfirmLock")||line.contains("ConfirmDeviceCredential")))return true;
        return false;}
    private AccessibilityNodeInfo label(String value){
        AccessibilityNodeInfo n=node(value,false);return n!=null?n:node(value,true);
    }
    private void waitCredential(){waitUntil(()->isCredential()||label("Use PIN")!=null||label("Use screen lock")!=null,18000,"Android native device credential");}
    private void authenticate(){
        waitCredential();
        // Match the independently passing native PIN controls fixture: the Settings
        // credential Activity appears before Android has drawn/focused its keypad.
        SystemClock.sleep(1000);
        AccessibilityNodeInfo pin=label("Use PIN");
        if(pin==null)pin=label("Use screen lock");
        if(pin!=null){click(pin);SystemClock.sleep(600);}
        AccessibilityNodeInfo area=label("PIN area");
        if(area!=null){Rect r=new Rect();area.getBoundsInScreen(r);shell("input tap "+r.centerX()+" "+r.centerY());area.recycle();}
        // Allow a stable native input window, not merely the trampoline activity.
        SystemClock.sleep(600);
        shell("input text "+PIN);shell("input keyevent KEYCODE_ENTER");
        waitUntil(()->!isCredential()&&label("Use PIN")==null&&label("Use screen lock")==null,18000,"native auth completed");
    }
    private void assertNoGate(String where){SystemClock.sleep(800);if(isCredential()||node("Unlock with device authentication",false)!=null)throw new AssertionError(where+" unexpectedly gated");}
    private void filterApps(){
        waitUntil(()->node("Search app or package",false)!=null,5000,"app filter");
        AccessibilityNodeInfo n=node("Search app or package",false);Bundle b=new Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"Lock Fixture");
        if(!n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b)){click(n);shell("input text Lock%sFixture");shell("input keyevent KEYCODE_BACK");}
        SystemClock.sleep(300);
    }
    private void waitText(String text){waitUntil(()->node(text,false)!=null,10000,"visible "+text);}
    private void press(String text){waitText(text);click(node(text,false));SystemClock.sleep(200);}
    private void pressDescription(String text){waitUntil(()->node(text,true)!=null,10000,"description "+text);click(node(text,true));SystemClock.sleep(200);}
    private void click(AccessibilityNodeInfo n){
        if(n==null)throw new AssertionError("target not visible");
        if(n.performAction(AccessibilityNodeInfo.ACTION_CLICK))return;
        Rect r=new Rect();n.getBoundsInScreen(r);shell("input tap "+r.centerX()+" "+r.centerY());
    }
    private AccessibilityNodeInfo node(String value,boolean desc){
        AccessibilityNodeInfo root=ui.getRootInActiveWindow();AccessibilityNodeInfo match=find(root,value,desc);
        if(match!=null)return match;
        for(AccessibilityWindowInfo window:ui.getWindows()){
            match=find(window.getRoot(),value,desc);if(match!=null)return match;
        }
        return null;
    }
    private AccessibilityNodeInfo find(AccessibilityNodeInfo n,String value,boolean desc){
        if(n==null)return null;CharSequence got=desc?n.getContentDescription():n.getText();
        if(!desc&&got==null&&Build.VERSION.SDK_INT>=26)got=n.getHintText();
        if(got!=null&&got.toString().equals(value)&&n.isVisibleToUser())return n;
        for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo match=find(n.getChild(i),value,desc);if(match!=null)return match;}
        return null;
    }
    private String currentText(){try{ArrayList<String> text=new ArrayList<>();collect(ui.getRootInActiveWindow(),text);return text.toString();}catch(Exception e){return"";}}
    private void collect(AccessibilityNodeInfo n,List<String> out){
        if(n==null||out.size()>25)return;if(n.getText()!=null)out.add(n.getText().toString());
        for(int i=0;i<n.getChildCount();i++)collect(n.getChild(i),out);
    }
    private String shell(String command){
        try(ParcelFileDescriptor.AutoCloseInputStream in=new ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command))){
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;
            while((n=in.read(buf))>=0)out.write(buf,0,n);return out.toString("UTF-8");
        }catch(IOException e){throw new AssertionError(e);}
    }
    private void waitUntil(java.util.function.BooleanSupplier rule,long ms,String why){
        long end=SystemClock.elapsedRealtime()+ms;while(SystemClock.elapsedRealtime()<end){if(rule.getAsBoolean())return;SystemClock.sleep(150);}
        throw new AssertionError("Timed out: "+why);
    }
}
