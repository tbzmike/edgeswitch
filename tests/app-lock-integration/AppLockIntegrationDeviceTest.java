package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;

/** Actual same-signed Android runtime test, only on a disposable emulator. */
public final class AppLockIntegrationDeviceTest extends Instrumentation {
    private static final String PIN="4826", EDGE="za.co.edgeswitch.sidebar", FIXTURE="za.co.edgeswitch.testfixture";
    private static final String MAIN=FIXTURE+".FixtureActivity", VAULT=FIXTURE+".ExactShortcutActivity";
    private UiAutomation ui;
    private Context c;
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            ui=getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);c=getTargetContext();
            check("1".equals(shell("getprop ro.kernel.qemu").trim())||
                    "1".equals(shell("getprop ro.boot.qemu").trim()),"Emulator only");
            shell("svc power stayon true");shell("input keyevent KEYCODE_WAKEUP");shell("wm dismiss-keyguard");
            goHome();shell("am force-stop "+FIXTURE);
            shell("locksettings set-pin "+PIN);
            check(AppLockConfig.secure(c),"Emulator PIN setup failed");
            runOnMainSync(()->{
                AppLockControls.clearHistory(c);
                AppLockConfig.prefs(c).edit().putBoolean("enabled",true).putBoolean("advanced",false)
                    .putBoolean("use_biometrics",false).putBoolean("hide_notifications",true)
                    .putStringSet("whole_apps",new HashSet<>(Collections.singleton(FIXTURE)))
                    .putStringSet("activity_features",new HashSet<>()).commit();
            });
            // Emulator-only permission grant; production requires explicit Settings consent.
            shell("settings put secure enabled_accessibility_services "+EDGE+"/.AppLockService");
            shell("settings put secure accessibility_enabled 1");
            await(()->AppLockService.ready(c)&&AppLockControls.protectionAvailable(),"Core detector not bound");
            check(AppLockController.suppressPreview(c,FIXTURE)&&!AppLockController.suppressPreview(c,EDGE),
                    "protected and unprotected preview identities not distinct");
            ComponentName launch=new ComponentName(FIXTURE,MAIN);
            // Actual private pinned-laucher route. Before auth, app must not have reached target.
            open(FreezerShortcutActivity.intent(c,launch,null));
            awaitCredential();assertPreflight();check(!targetResumed(),"Protected target appeared before authentication");
            checkpoint("whole-app first preflight visible");
            cancelNative();
            await(()->find("App Lock")==null&&!credentialVisible(),"Cancelled credential dialog stayed active");
            check(!targetResumed(),"Cancelled preflight opened protected target");
            await(()->history("cancel"),"Cancel outcome not recorded");
            checkpoint("whole-app cancellation recorded");
            open(FreezerShortcutActivity.intent(c,launch,null));
            awaitCredential();assertPreflight();check(!targetResumed(),"Protected target appeared during second preflight");
            authenticate();
            await(()->find("Edge Test App opened")!=null&&targetResumed(),"Successful native preflight did not open exact launcher");
            SystemClock.sleep(1200);
            check(find("Edge Test App opened")!=null&&targetResumed()&&!credentialVisible(),"Unexpected duplicate auth prompt");
            check(history("success"),"Preflight success outcome missing");
            check(AppLockService.hasActiveGrant(FIXTURE),"Whole-app grant not consumed by target");
            checkpoint("whole-app exact preflight success");

            // Real static publisher shortcut loads from saved metadata and protects only its exact Activity.
            goHome();
            final String exactKey=AppLockPolicy.feature(FIXTURE,VAULT);
            runOnMainSync(()->{
                AppLockConfig.prefs(c).edit().putBoolean("advanced",true)
                    .putStringSet("whole_apps",new HashSet<>())
                    .putStringSet("activity_features",new HashSet<>(Collections.singleton(exactKey))).commit();
            });
            check(exactKey!=null,"Invalid fixture activity class");
            await(()->AppLockControls.protectionAvailable()&&AppLockConfig.match(c,FIXTURE,MAIN)==null,
                    "Advanced mode not active");
            open(FreezerShortcutActivity.intent(c,launch,null));
            await(()->find("Edge Test App opened")!=null&&targetResumed(),"Unprotected launcher in advanced mode failed");
            check(!credentialVisible(),"Advanced rule unexpectedly locked entire app");
            checkpoint("advanced unrelated launcher opened without lock");
            goHome();
            SearchAction route=ShortcutSearch.staticAction(c,FIXTURE,"fixture-vault",false);
            check(route!=null,"Fixture static shortcut missing");
            runOnMainSync(()->SavedShortcuts.rememberDurable(c,Collections.singletonMap(route.key,route)));
            SearchAction saved=SavedShortcuts.find(c,route.key);
            check(saved!=null&&VAULT.equals(AppLockController.componentClass(c,saved)),"Saved exact component cannot be preflighted");
            open(SavedShortcutLaunchActivity.intent(c,route.key));
            awaitCredential();assertPreflight();check(find("EXACT SHORTCUT: static-exact")==null,"Protected shortcut shown before auth");
            checkpoint("advanced exact shortcut preflight visible");
            authenticate();
            checkpoint("advanced exact shortcut native auth callback accepted");
            await(()->find("EXACT SHORTCUT: static-exact")!=null,"Exact publisher shortcut didn't open");
            SystemClock.sleep(1200);
            check(!credentialVisible()&&AppLockService.hasActiveGrant(exactKey)&&!AppLockService.hasActiveGrant(FIXTURE),
                    "Exact feature authentication leaked whole-app grant or repeated");
            // Actual active notification model: keep Android notification alive, mask EdgeSwitch content.
            goHome();
            runOnMainSync(()->check(PanelNotifications.set(c,true),"Could not opt into fixture notification preview"));
            shell("pm grant "+FIXTURE+" android.permission.POST_NOTIFICATIONS");
            shell("cmd notification allow_listener "+EDGE+"/.PanelNotifications 0");
            await(()->PanelNotifications.granted(c),"Notification listener access missing");
            shell("am broadcast --include-stopped-packages -a post -n "+FIXTURE+"/.NotificationFixture");
            await(()->PanelNotifications.counts(c).getOrDefault(FIXTURE,0)==1,"Real fixture notification missing");
            check(PanelNotifications.previews(c,FIXTURE).isEmpty(),"Protected title/body leaked to EdgeSwitch model");
            runOnMainSync(()->AppLockConfig.prefs(c).edit().putBoolean("hide_notifications",false).commit());
            await(()->PanelNotifications.previews(c,FIXTURE).stream().anyMatch(p->"Preview sample body".equals(p.body)),
                    "Optional notification masking unexpectedly removed data");
            runOnMainSync(()->AppLockConfig.prefs(c).edit().putBoolean("hide_notifications",true).commit());
            check(PanelNotifications.previews(c,FIXTURE).isEmpty()&&PanelNotifications.counts(c).getOrDefault(FIXTURE,0)==1,
                    "Masking deleted or exposed real notification");
            // On platforms with supported native window controls, protected virtual miniatures
            // take the explicit fullscreen fallback. Do not claim compositor tests elsewhere.
            boolean window=false;
            if(Build.VERSION.SDK_INT>=35){
                String old=shell("settings get global enable_freeform_support").trim();
                try{
                    shell("settings put global enable_freeform_support 1");
                    if(FloatActivity.supported(c)){
                        runOnMainSync(()->AppLockConfig.prefs(c).edit().putBoolean("advanced",false)
                                .putStringSet("whole_apps",new HashSet<>(Collections.singleton(FIXTURE))).commit());
                        await(()->FIXTURE.equals(AppLockConfig.match(c,FIXTURE,MAIN)),"Standard rule unavailable");
                        goHome();
                        shell("am force-stop "+FIXTURE);
                        await(()->AppLockControls.protectionAvailable(),"Core protection not available after fixture force-stop");
                        open(FloatActivity.intent(c,launch,FloatActivity.MINIATURE));
                        awaitCredential();assertPreflight();authenticate();
                        await(()->find("Edge Test App opened")!=null&&targetResumed(),"Protected miniature fullscreen fallback failed");
                        check(!fr.neamar.kiss.freeform.FreeformOverlayService.manages(launch),"Protected app became a managed live preview");
                        window=true;
                    }
                }finally{
                    if("null".equals(old)||old.isEmpty())shell("settings delete global enable_freeform_support");
                    else shell("settings put global enable_freeform_support "+old);
                }
            }
            runOnMainSync(()->AppLockConfig.prefs(c).edit().putBoolean("enabled",false).commit());
            check(!AppLockController.suppressPreview(c,FIXTURE)&&!AppLockController.suppressNotification(c,FIXTURE),
                    "Turning App Lock off held stale display protection");
            result.putString("stream","\nPASS: Android native preflight cancellation/success, exact launcher and advanced static shortcut, unprotected route, notification masking without deletion.\n"
                    +(window?"PASS: protected miniature request routed to fullscreen without a managed live preview.\n":
                            "INFO: no tested native miniature capability; fullscreen launch and conservative preview policy verified only.\n"));
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){
            result.putString("stream","\nERROR: "+failure+"\n"+android.util.Log.getStackTraceString(failure)+"\n");
            finish(Activity.RESULT_CANCELED,result);
        }finally{
            if(c!=null)try{runOnMainSync(()->{AppLockConfig.prefs(c).edit().putBoolean("enabled",false).commit();PanelNotifications.set(c,false);});}catch(Throwable ignored){}
            try{shell("locksettings clear --old "+PIN);}catch(Throwable ignored){}
        }
    }
    private void goHome()throws Exception{
        Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        android.content.pm.ResolveInfo resolver=c.getPackageManager().resolveActivity(home,0);
        check(resolver!=null&&resolver.activityInfo!=null,"Cannot resolve emulator Home");
        final String launcher=resolver.activityInfo.packageName+"/";
        shell("input keyevent KEYCODE_HOME");
        // KEYCODE_HOME is asynchronous, especially on busy emulators. Do not launch
        // the next tested route until Android actually resumes and focuses Home.
        for(int i=0;i<60;i++){
            if(homeFocused(launcher)){
                SystemClock.sleep(350);
                if(homeFocused(launcher))return;
            }
            SystemClock.sleep(300);
        }
        throw new AssertionError("Emulator Home never became stable");
    }
    private boolean homeFocused(String launcher)throws Exception{
        boolean resumed=false;
        for(String line:shell("dumpsys activity activities").split("\n"))
            if((line.contains("mResumedActivity")||line.contains("topResumedActivity"))&&line.contains(launcher))resumed=true;
        if(!resumed)return false;
        for(String line:shell("dumpsys window").split("\n"))
            if(line.contains("mCurrentFocus=")&&line.contains(launcher))return true;
        return false;
    }
    private void open(Intent intent){startActivitySync(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
    private boolean targetResumed(){
        try{
            for(String line:shell("dumpsys activity activities").split("\n"))
                if((line.contains("mResumedActivity")||line.contains("topResumedActivity"))&&line.contains(FIXTURE+"/"))return true;
        }catch(Exception ignored){}
        return false;
    }
    private void assertPreflight()throws Exception{
        check(shell("dumpsys activity activities").contains("AppLockPreflightActivity"),"Auth was not EdgeSwitch preflight");
    }
    private long successCount(){
        return AppLockControls.history(c).stream().filter(e->FIXTURE.equals(e.pkg)&&"success".equals(e.outcome)).count();
    }
    private void checkpoint(String phase){
        Bundle out=new Bundle();out.putString("stream","\nCHECKPOINT: "+phase+"\n");sendStatus(1,out);
    }
    private boolean history(String value){
        return AppLockControls.history(c).stream().anyMatch(e->FIXTURE.equals(e.pkg)&&value.equals(e.outcome));
    }
    private boolean credentialVisible(){
        if(find("PIN area")!=null||find("Use PIN")!=null||find("Use screen lock")!=null
                ||find("Confirm your PIN")!=null||find("Enter PIN")!=null)return true;
        return nativeFocused();
    }
    private boolean nativeFocused(){
        // Credential-only sheets may prevent accessibility inspection. Check the real
        // focused native window, rather than matching a stale activity in the back stack.
        try{
            for(String line:shell("dumpsys window").split("\n"))
                if(line.contains("mCurrentFocus=")&&(line.contains("BiometricPrompt")
                        ||line.contains("ConfirmDeviceCredentialActivity")||line.contains("ConfirmLockPassword")
                        ||line.contains("ConfirmLockPattern")))return true;
        }catch(Exception unavailable){}
        return false;
    }
    private void cancelNative()throws Exception{
        SystemClock.sleep(650);
        shell("input keyevent KEYCODE_BACK");
        SystemClock.sleep(650);
        if(nativeFocused()){shell("input keyevent KEYCODE_BACK");SystemClock.sleep(450);}
    }
    private void awaitCredential(){await(this::credentialVisible,"Native credential prompt missing");}
    private void authenticate()throws Exception{
        long before=successCount();
        awaitCredential();
        // The native credential trampoline can take focus before the actual PIN input.
        // Use a stable input window before sending keys; never accept mere activity resume.
        SystemClock.sleep(1000);
        if(find("Use PIN")!=null){tap("Use PIN");SystemClock.sleep(600);}
        else if(find("Use screen lock")!=null){tap("Use screen lock");SystemClock.sleep(600);}
        AccessibilityNodeInfo area=find("PIN area");if(area!=null){Rect b=new Rect();area.getBoundsInScreen(b);
            shell("input tap "+b.centerX()+" "+b.centerY());area.recycle();}
        SystemClock.sleep(600);
        shell("input text "+PIN);shell("input keyevent KEYCODE_ENTER");
        await(()->successCount()>before,"Native auth did not produce a new successful preflight callback");
        SystemClock.sleep(650);
    }
    private AccessibilityNodeInfo find(String label){return find(ui.getRootInActiveWindow(),label);}
    private AccessibilityNodeInfo find(AccessibilityNodeInfo node,String label){
        if(node==null)return null;
        String text=node.getText()==null?"":node.getText().toString();
        String desc=node.getContentDescription()==null?"":node.getContentDescription().toString();
        if(node.isVisibleToUser()&&(label.equalsIgnoreCase(text)||label.equalsIgnoreCase(desc)))return node;
        for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo child=find(node.getChild(i),label);
            if(child!=null){node.recycle();return child;}}
        node.recycle();return null;
    }
    private void tap(String label)throws Exception{
        AccessibilityNodeInfo node=find(label);check(node!=null,"Tap target missing: "+label);
        Rect b=new Rect();node.getBoundsInScreen(b);shell("input tap "+b.centerX()+" "+b.centerY());node.recycle();
    }
    private interface Condition{boolean ready();}
    private void await(Condition condition,String failure){
        for(int i=0;i<60;i++){if(condition.ready())return;SystemClock.sleep(300);}
        throw new AssertionError(failure);
    }
    private String shell(String command)throws Exception{
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command));
            ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] bytes=new byte[4096];int n;while((n=in.read(bytes))>=0)out.write(bytes,0,n);
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    private static void check(boolean expected,String message){if(!expected)throw new AssertionError(message);}
}
