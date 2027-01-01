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
    private String phase="",mode="all";
    @Override public void onCreate(Bundle args){super.onCreate(args);if(args!=null)mode=args.getString("group","all");start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            c=getTargetContext();ui=getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
            android.accessibilityservice.AccessibilityServiceInfo automation=ui.getServiceInfo();
            automation.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                |android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            ui.setServiceInfo(automation);
            prefs=c.getSharedPreferences("private_app_lock",0);
            // Disposable emulator uses OS PIN deterministically; biometric fallback is
            // exercised separately by the production integration suite.
            runOnMainSync(()->prefs.edit().putBoolean("use_biometrics",false).commit());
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
            waitUntil(()->eventTypes("AppLockService")==0&&eventTypes("AppLockScreenService")==0,8000,"idle accessibility callbacks disabled");
            if("whole-simple".equals(mode)||"whole".equals(mode)||"all".equals(mode)){
            phase="authenticated settings and whole app UI";
            unlockSettings();
            switchPreference("Enable App Lock","enabled",true);
            press("Choose whole apps (0)");waitText("Choose whole apps");
            filterApps();waitText("Lock Fixture");pressDescription("Protect Lock Fixture "+FIX);
            waitUntil(()->prefs.getStringSet("whole_apps",Collections.emptySet()).contains(FIX),6000,"selected app");
            waitUntil(()->eventTypes("AppLockService")==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,8000,"metadata observer listening with selected rule");
            home();
            if("whole-simple".equals(mode)){
                phase="first whole app external native auth";
                checkpoint("authenticated settings selected whole app; metadata observer active");
                startFixture();waitCredential();checkpoint("external app native challenge visible");
                long before=historyCount("success");authenticate();
                waitFixture("Fixture home");waitGrant(FIX);
                waitUntil(()->historyCount("success")>before,8000,"actual whole-app native success history");
                checkpoint("exact protected whole app native grant and visible fixture");
                phase="screen off revokes native grant";
                shell("input keyevent KEYCODE_SLEEP");
                waitUntil(()->!hasGrant(FIX),10000,"screen off revokes grant");
                checkpoint("screen off revoked whole app grant");
                done(result,"first whole app external native PIN auth, exact grant and screen-off revoke");return;
            }
            phase="whole app external launch cancel/reopen";
            startFixture();waitCredential();
            long priorCancel=historyCount("cancel");cancelNative();
            waitUntil(()->historyCount("cancel")>priorCancel,20000,"native gate cancellation callback");
            waitUntil(()->homeIsTop()&&!nativeFocused()&&!hasGrant(FIX),20000,"actual foreground Home without grant");
            SystemClock.sleep(800);assertNoGate("cancel remains on Home");
            startFixture();authenticate();waitFixture("Fixture home");waitGrant(FIX);
            home();waitUntil(()->!hasGrant(FIX),8000,"Home revokes exact grant");
            startFixture();authenticate();waitFixture("Fixture home");waitGrant(FIX);
            if("whole".equals(mode)){
                phase="screen off revokes native grant";
                shell("input keyevent KEYCODE_SLEEP");waitUntil(()->!hasGrant(FIX),10000,"screen off revokes grant");
                done(result,"whole app external cancel/relock and screen-off");return;
            }
            }
            if("advanced".equals(mode)||"all".equals(mode)){
            phase="advanced exact activity UI";
            unlockSettings();switchPreference("Enable App Lock","enabled",true);
            switchPreference("Advanced mode","advanced",true);
            if("all".equals(mode)){
                press("Choose whole apps (1)");filterApps();waitText("Lock Fixture");pressDescription("Protect Lock Fixture "+FIX);
                waitUntil(()->prefs.getStringSet("whole_apps",Collections.emptySet()).isEmpty(),6000,"whole rule removed");press("Back");
            }
            press("Activity Browser (0 rules)");filterApps();waitText("Lock Fixture");press("Lock Fixture");
            waitText("Protected feature");pressDescription("Protect Protected feature "+FIX+".FeatureActivity · Internal");
            final String feature=FIX+"/"+FIX+".FeatureActivity";
            waitUntil(()->prefs.getStringSet("activity_features",Collections.emptySet()).contains(feature),6000,"selected exact Activity");
            home();startFixture();waitFixture("Fixture home");assertNoGate("unprotected fixture main");
            press("Open protected feature");authenticate();waitFixture("Fixture protected feature");waitGrant(feature);
            if(hasGrant(FIX))throw new AssertionError("feature authentication authorized whole app");
            back();waitFixture("Fixture home");
            waitUntil(()->!hasGrant(feature),8000,"leaving feature revokes exact grant");
            press("Open protected feature");authenticate();waitFixture("Fixture protected feature");waitGrant(feature);
            phase="master toggle off/on";
            home();runOnMainSync(()->prefs.edit().putBoolean("enabled",false).apply());
            waitUntil(()->eventTypes("AppLockService")==0&&eventTypes("AppLockScreenService")==0,8000,"master off disables callback delivery");
            freshFixture();waitFixture("Fixture home");press("Open protected feature");waitFixture("Fixture protected feature");assertNoGate("master off");
            home();runOnMainSync(()->prefs.edit().putBoolean("enabled",true).apply());
            freshFixture();waitFixture("Fixture home");press("Open protected feature");authenticate();waitFixture("Fixture protected feature");waitGrant(feature);
            if("advanced".equals(mode)){done(result,"native settings, exact internal Activity, scope/relock and master off/on");return;}
            }
            if("header".equals(mode)||"all".equals(mode)){
            phase="same-Activity exact screen header mark";
            if(!"all".equals(mode)){unlockSettings();switchPreference("Enable App Lock","enabled",true);switchPreference("Advanced mode","advanced",true);}home();
            runOnMainSync(()->{
                prefs.edit().putBoolean("screen_headers_enabled",true).apply();
                try{
                    Object marked=invoke("AppLockScreenService","arm",new Class<?>[]{Context.class,String.class,String.class,String.class},c,FIX,FIX+".SharedActivity","");
                    if(!Boolean.TRUE.equals(marked))throw new AssertionError("marker arm refused");
                }catch(Exception e){throw new RuntimeException(e);}
            });
            startFixture();waitFixture("Fixture home");press("Open shared screen A");
            waitText("Mark screen header");press("Mark screen header");
            waitUntil(()->prefs.getStringSet("screen_header_rules",Collections.emptySet()).size()==1,8000,"header rule stored");
            SystemClock.sleep(1000);
            String headerRule=prefs.getStringSet("screen_header_rules",Collections.emptySet()).iterator().next();
            if(isCredential()||label("Use PIN")!=null||label("Unlock with device authentication")!=null)authenticate();
            waitFixture("Owner private conversation");
            String stored=prefs.getAll().toString();
            if(stored.contains("Owner private conversation")||stored.contains("Fixture message body"))throw new AssertionError("plaintext screen material in rule store");
            press("Switch to B");waitFixture("Public conversation");assertNoGate("distinct unprotected header same Activity");
            press("Switch to A");authenticate();waitFixture("Owner private conversation");waitGrant(headerRule);
            press("Switch to B");waitFixture("Public conversation");press("Switch to A");authenticate();waitFixture("Owner private conversation");waitGrant(headerRule);
            if("header".equals(mode)){done(result,"shared Activity exact header and distinct unprotected screen, no plaintext");return;}
            }
            phase="backup export auth";
            home();startEdge("AppLockBackupActivity");waitText("Export protection rules");press("Export protection rules");waitCredential();
            shell("input keyevent KEYCODE_BACK");waitText("Export protection rules");
            done(result,"all groups");
        }catch(Throwable e){
            result.putString("stream","\nFAIL "+phase+": "+android.util.Log.getStackTraceString(e)+"\ncurrent UI "+currentText()+"\n");
            finish(Activity.RESULT_CANCELED,result);
        }
    }
    private void checkpoint(String message){
        Bundle out=new Bundle();out.putString("stream","\nCHECKPOINT: "+message+"\n");sendStatus(1,out);
    }
    private void done(Bundle result,String summary){
        result.putString("stream","\nPASS: "+summary+"\n");finish(Activity.RESULT_OK,result);
    }
    private long historyCount(String outcome){
        try{
            org.json.JSONArray rows=new org.json.JSONArray(c.getSharedPreferences("private_app_lock_history",0).getString("events","[]"));
            long count=0;for(int i=0;i<rows.length();i++){org.json.JSONObject e=rows.getJSONObject(i);if(FIX.equals(e.optString("package"))&&outcome.equals(e.optString("outcome")))count++;}return count;
        }catch(Exception e){throw new AssertionError(e);}
    }
    private void waitGrant(String key){waitUntil(()->hasGrant(key),10000,"exact native grant");}
    private void unlockSettings(){
        home();startEdge("AppLockSettingsActivity");waitSettings("Unlock App Lock settings");press("Unlock App Lock settings");authenticate();waitSettings("Enable App Lock");
    }
    private Object invoke(String type,String method,Class<?>[] sig,Object... args)throws Exception{
        Class<?> k=Class.forName(EDGE+"."+type,true,c.getClassLoader());Method m=k.getDeclaredMethod(method,sig);m.setAccessible(true);return m.invoke(null,args);
    }
    private int eventTypes(String service){
        AccessibilityManager manager=c.getSystemService(AccessibilityManager.class);
        for(android.accessibilityservice.AccessibilityServiceInfo info:manager.getEnabledAccessibilityServiceList(
                android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)){
            if(info.getResolveInfo()!=null&&info.getResolveInfo().serviceInfo!=null
                    &&(EDGE+"."+service).equals(info.getResolveInfo().serviceInfo.name))return info.eventTypes;
        }
        return -1;
    }
    private boolean ready(String service){try{return Boolean.TRUE.equals(invoke(service,"ready",new Class<?>[]{Context.class},c));}catch(Exception e){return false;}}
    private void startEdge(String activity){c.startActivity(new Intent().setClassName(EDGE,EDGE+"."+activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
    private void startFixture(){shell("am start -W -n "+FIX+"/.MainActivity");}
    private void freshFixture(){shell("am force-stop "+FIX);startFixture();}
    private boolean homeIsTop(){
        android.content.pm.ResolveInfo r=c.getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
        if(r!=null&&r.activityInfo!=null)return focused(r.activityInfo.packageName);
        return focused("com.google.android.apps.nexuslauncher")||focused("com.android.launcher3");
    }
    private boolean hasGrant(String key){
        try{return Boolean.TRUE.equals(invoke("AppLockService","hasActiveGrant",new Class<?>[]{String.class},key));}catch(Exception e){throw new AssertionError(e);}
    }
    private void home(){
        shell("input keyevent KEYCODE_HOME");
        waitUntil(()->homeIsTop()&&!nativeFocused(),15000,"actual launcher foreground");
        SystemClock.sleep(500);
    }
    private void back(){shell("input keyevent KEYCODE_BACK");SystemClock.sleep(400);}
    private boolean isTop(String pkg){try{for(String line:shell("dumpsys activity activities").split("\n"))if((line.contains("topResumedActivity")||line.contains("mResumedActivity"))&&line.contains(pkg+"/"))return true;return false;}catch(Exception x){return false;}}
    private boolean nativeFocused(){
        String t=shell("dumpsys window");for(String line:t.split("\n"))if(line.contains("mCurrentFocus=")
                &&(line.contains("BiometricPrompt")||line.contains("ConfirmDeviceCredentialActivity")||line.contains("ConfirmLockPassword")||line.contains("ConfirmLockPattern")))return true;
        return false;
    }
    private boolean focused(String pkg){for(String line:shell("dumpsys window").split("\n"))if(line.contains("mCurrentFocus=")&&line.contains(pkg+"/"))return true;return false;}
    private boolean isCredential(){return nativeFocused();}
    private void cancelNative(){
        waitCredential();SystemClock.sleep(650);shell("input keyevent KEYCODE_BACK");SystemClock.sleep(650);
        if(nativeFocused()){shell("input keyevent KEYCODE_BACK");SystemClock.sleep(450);}
    }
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
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"Lock Fixt");
        if(!n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b)){click(n);shell("input text Lock%sFixt");shell("input keyevent KEYCODE_BACK");}
        SystemClock.sleep(300);
    }
    private void waitText(String text){waitUntil(()->node(text,false)!=null,12000,"visible "+text);}
    private void waitSettings(String text){
        waitUntil(()->focused(EDGE)&&!nativeFocused()&&node(text,false)!=null,18000,"resumed App Lock settings with "+text);
        SystemClock.sleep(650);
    }
    private void waitFixture(String text){
        // AOSP 36 dumpsys may take several seconds per invocation on a loaded
        // emulator. Observe the actual focused active application window directly,
        // and require the exact expected route within that same window.
        waitUntil(()->activeFixture(text),30000,"active focused fixture with "+text);
    }
    private boolean activeFixture(String text){
        AccessibilityNodeInfo root=ui.getRootInActiveWindow();
        if(root==null||root.getPackageName()==null||!FIX.contentEquals(root.getPackageName()))return false;
        if(findRaw(root,text)==null)return false;
        for(AccessibilityWindowInfo window:ui.getWindows()){
            if(window.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION||!window.isActive()||!window.isFocused())continue;
            AccessibilityNodeInfo active=window.getRoot();
            if(active!=null&&active.getPackageName()!=null&&FIX.contentEquals(active.getPackageName())&&findRaw(active,text)!=null)return true;
        }
        return focused(FIX)&&!nativeFocused();
    }
    private AccessibilityNodeInfo findRaw(AccessibilityNodeInfo n,String value){
        if(n==null)return null;
        CharSequence got=n.getText();
        if(got!=null&&got.toString().equalsIgnoreCase(value)){
            Rect r=new Rect();n.getBoundsInScreen(r);if(!r.isEmpty())return n;
        }
        for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo match=findRaw(n.getChild(i),value);if(match!=null)return match;}return null;
    }
    private void switchPreference(String text,String key,boolean value){
        waitSettings(text);
        if(prefs.getBoolean(key,false)!=value){
            click(node(text,false));
            long end=SystemClock.elapsedRealtime()+1800;
            while(SystemClock.elapsedRealtime()<end&&prefs.getBoolean(key,false)!=value)SystemClock.sleep(100);
            // Android 11 can expose the title text before the compound Switch gets focus.
            // Retry only if still on the same settings page and still in the old state.
            if(prefs.getBoolean(key,false)!=value&&focused(EDGE)&&!nativeFocused()){
                AccessibilityNodeInfo n=node(text,false);
                if(n!=null){Rect r=new Rect();n.getBoundsInScreen(r);shell("input tap "+(r.right-Math.min(32,Math.max(8,r.width()/5)))+" "+r.centerY());}
            }
        }
        waitUntil(()->prefs.getBoolean(key,false)==value,6000,"real setting changed: "+key);
    }
    private void press(String text){waitText(text);click(node(text,false));SystemClock.sleep(250);}
    private void pressDescription(String text){waitUntil(()->node(text,true)!=null,10000,"description "+text);click(node(text,true));SystemClock.sleep(200);}
    private void click(AccessibilityNodeInfo n){
        if(n==null)throw new AssertionError("target not visible");
        if(n.isClickable()&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK))return;
        Rect r=new Rect();n.getBoundsInScreen(r);shell("input tap "+r.centerX()+" "+r.centerY());
    }
    private AccessibilityNodeInfo node(String value,boolean desc){
        AccessibilityNodeInfo root=ui.getRootInActiveWindow();AccessibilityNodeInfo match=find(root,value,desc);
        if(match!=null)return match;
        // The fixture route itself is confirmed active before interactions.
        if(!desc&&root!=null&&root.getPackageName()!=null&&FIX.contentEquals(root.getPackageName())){
            match=findRaw(root,value);if(match!=null)return match;
        }
        for(AccessibilityWindowInfo window:ui.getWindows()){
            match=find(window.getRoot(),value,desc);if(match!=null)return match;
        }
        return null;
    }
    private AccessibilityNodeInfo find(AccessibilityNodeInfo n,String value,boolean desc){
        if(n==null)return null;CharSequence got=desc?n.getContentDescription():n.getText();
        if(!desc&&got==null&&Build.VERSION.SDK_INT>=26)got=n.getHintText();
        if(got!=null&&got.toString().equalsIgnoreCase(value)&&n.isVisibleToUser())return n;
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
        String rootPkg="";
        try{AccessibilityNodeInfo root=ui.getRootInActiveWindow();if(root!=null)rootPkg=String.valueOf(root.getPackageName());}catch(Exception ignored){}
        StringBuilder focus=new StringBuilder();
        try{for(String line:shell("dumpsys window windows").split("\n"))if(line.contains("mCurrentFocus="))focus.append(line.trim());}catch(Exception ignored){}
        throw new AssertionError("Timed out: "+why+"; active root="+rootPkg+"; "+focus);
    }
}
