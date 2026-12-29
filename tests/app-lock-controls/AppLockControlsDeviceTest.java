package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/** Emulator only. The fixture models an available detector; core service auth/gating tests run separately. */
public final class AppLockControlsDeviceTest extends Instrumentation {
    private static final String PIN="4826";
    private static final String PKG="za.co.edgeswitch.sidebar";
    private UiAutomation ui;
    private Context context;
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            context=getTargetContext();ui=getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
            check("1".equals(shell("getprop ro.kernel.qemu").trim())||"1".equals(shell("getprop ro.boot.qemu").trim()),"Emulator only");
            // Setup is confined to the disposable emulator, never a physical device.
            shell("svc power stayon true");
            shell("input keyevent KEYCODE_WAKEUP");
            shell("wm dismiss-keyguard");
            shell("locksettings set-pin "+PIN);
            verifyComponents();
            AtomicInteger changes=new AtomicInteger();
            runOnMainSync(()->{
                AppLockControls.clearHistory(context);
                AppLockControls.setProtectionAvailable(true);
                AppLockControls.setStateListener(changes::incrementAndGet);
            });
            Intent intent=AppLockControlsActivity.intent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Activity activity=startActivitySync(intent);
            waitVisible("Authenticate");
            check(find("Security history")==null,"history visible before owner authentication");
            tap("Authenticate");awaitCredential();shell("input keyevent KEYCODE_BACK");
            waitVisible("Authenticate");
            check(find("Protection diagnostics")==null,"cancelled auth disclosed protection status");
            tap("Authenticate");authenticate();
            waitVisible("Protection");waitVisible("Suspend for 5 minutes");
            check((activity.getWindow().getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_SECURE)!=0,"sensitive controls did not set FLAG_SECURE");
            tap("Suspend for 5 minutes");authenticate();
            waitVisible("Resume protection now");
            check(AppLockControls.suspended(context),"successful native auth did not suspend");
            check(changes.get()>0,"detector did not receive state-change callback");
            int prior=changes.get();
            shell("input keyevent KEYCODE_SLEEP");
            await(()->changes.get()>prior,"screen-off receiver did not trigger resume callback");
            check(!AppLockControls.suspended(context),"screen-off did not clear suspension");
            shell("input keyevent KEYCODE_WAKEUP");unlockDevice();
            check(!AppLockControls.suspended(context),"suspension restored after unlock");
            runOnMainSync(()->{
                for(int i=0;i<105;i++)AppLockControls.record(context,"com.example.fixture_"+i,"success");
                AppLockControls.record(context,"com.example.fixture/PrivateChat","success");
                AppLockControls.record(context,"com.example.fixture","private message");
            });
            java.util.List<AppLockControls.Event> rows=AppLockControls.history(context);
            check(rows.size()==100&&"com.example.fixture_104".equals(rows.get(0).pkg),"history cap, order, or validation");
            check(rows.stream().allMatch(r->"success".equals(r.outcome)),"history includes free-form content");
            verifyTile();
            verifyWidget(activity);
            runOnMainSync(()->{
                AppLockControls.setProtectionAvailable(false);
                AppLockControls.setStateListener(null);
                AppLockControls.clearHistory(context);
            });
            check(AppLockControls.history(context).isEmpty(),"history clear");
            result.putString("stream","\nPASS: actual native PIN, auth cancellation, temporary screen-off suspension, bounded local history, protected tile and launcher widget.\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){
            result.putString("stream","\nERROR: "+failure+"\n"+android.util.Log.getStackTraceString(failure)+"\n");
            finish(Activity.RESULT_CANCELED,result);
        }finally{
            try{shell("locksettings clear --old "+PIN);}catch(Throwable ignored){}
        }
    }
    private void verifyComponents() throws Exception{
        PackageManager pm=context.getPackageManager();
        check(!pm.getActivityInfo(new ComponentName(context,AppLockControlsActivity.class),0).exported,"controls activity exported");
        android.content.pm.ServiceInfo tile=pm.getServiceInfo(new ComponentName(context,AppLockTileService.class),0);
        check(tile.exported&&"android.permission.BIND_QUICK_SETTINGS_TILE".equals(tile.permission),"tile lacks system bind protection");
        check(!pm.getReceiverInfo(new ComponentName(context,AppLockWidget.class),0).exported,"widget provider exported");
        boolean widget=false;
        for(AppWidgetProviderInfo info:AppWidgetManager.getInstance(context).getInstalledProviders()){
            if(info.provider.equals(new ComponentName(context,AppLockWidget.class))){
                check(info.updatePeriodMillis==0,"widget polls in background");widget=true;
            }
        }
        check(widget,"non-exported AppWidget provider not discovered by Android");
    }
    private void verifyTile() throws Exception{
        shell("input keyevent KEYCODE_HOME");
        String name=PKG+"/.AppLockTileService";
        shell("cmd statusbar add-tile "+name);
        SystemClock.sleep(800);shell("cmd statusbar expand-settings");SystemClock.sleep(600);
        shell("cmd statusbar click-tile "+name);
        waitVisible("Authenticate");
        check(find("Security history")==null,"tile bypassed authentication");
        shell("cmd statusbar remove-tile "+name);
    }
    private void verifyWidget(Activity origin) throws Exception{
        if(!AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported())
            throw new AssertionError("Test launcher lacks widget pinning; cannot claim widget flow passed");
        waitVisible("Authenticate");tap("Authenticate");authenticate();
        waitVisible("Protection");
        scrollTo("Add secure home screen widget");tap("Add secure home screen widget");authenticate();
        String[] labels={"Add automatically","Add to Home screen","Add to home screen","Add"};
        String chosen=awaitOne(labels);
        tap(chosen);shell("input keyevent KEYCODE_HOME");
        for(int i=0;i<8&&find("Open secure App Lock controls")==null;i++){
            shell("input swipe 900 1200 160 1200 350");SystemClock.sleep(300);
        }
        waitVisible("Open secure App Lock controls");tap("Open secure App Lock controls");
        waitVisible("Authenticate");
        check(find("Security history")==null,"widget bypassed authentication");
    }
    private void awaitCredential() throws Exception{
        await(()->find("PIN area")!=null||find("Use PIN")!=null||find("Confirm your PIN")!=null||find("Enter PIN")!=null,
            "native credential prompt missing");
    }
    private void authenticate() throws Exception{
        awaitCredential();
        if(find("Use PIN")!=null){tap("Use PIN");SystemClock.sleep(400);}
        AccessibilityNodeInfo area=find("PIN area");
        if(area!=null){Rect b=new Rect();area.getBoundsInScreen(b);shell("input tap "+b.centerX()+" "+b.centerY());area.recycle();}
        shell("input text "+PIN);shell("input keyevent KEYCODE_ENTER");
        SystemClock.sleep(650);
    }
    private void unlockDevice() throws Exception{
        shell("input swipe 540 1800 540 400 400");
        SystemClock.sleep(500);shell("input text "+PIN);shell("input keyevent KEYCODE_ENTER");SystemClock.sleep(500);
    }
    private interface Condition{boolean ready();}
    private void await(Condition condition,String message){
        for(int i=0;i<35;i++){if(condition.ready())return;SystemClock.sleep(300);}
        throw new AssertionError(message);
    }
    private void waitVisible(String label){await(()->find(label)!=null,"Missing element "+label);}
    private String awaitOne(String[] labels){
        for(int i=0;i<35;i++){
            for(String label:labels)if(find(label)!=null)return label;
            SystemClock.sleep(300);
        }throw new AssertionError("Missing widget pin confirmation");
    }
    private void scrollTo(String label) throws Exception{
        for(int i=0;i<8&&find(label)==null;i++){
            android.util.DisplayMetrics dm=context.getResources().getDisplayMetrics();
            shell("input swipe "+(dm.widthPixels/2)+" "+(dm.heightPixels*4/5)+" "+(dm.widthPixels/2)+" "+(dm.heightPixels/3)+" 450");SystemClock.sleep(250);
        }
        waitVisible(label);
    }
    private AccessibilityNodeInfo find(String label){
        AccessibilityNodeInfo root=ui.getRootInActiveWindow();
        if(root==null)return null;
        return find(root,label);
    }
    private AccessibilityNodeInfo find(AccessibilityNodeInfo n,String label){
        if(n==null)return null;
        String text=n.getText()==null?"":n.getText().toString();
        String desc=n.getContentDescription()==null?"":n.getContentDescription().toString();
        if(n.isVisibleToUser()&&(label.equalsIgnoreCase(text)||label.equalsIgnoreCase(desc)))return n;
        for(int i=0;i<n.getChildCount();i++){
            AccessibilityNodeInfo child=find(n.getChild(i),label);
            if(child!=null){n.recycle();return child;}
        }
        n.recycle();return null;
    }
    private void tap(String label) throws Exception{
        waitVisible(label);AccessibilityNodeInfo n=find(label);
        check(n!=null,"missing tap target "+label);Rect b=new Rect();n.getBoundsInScreen(b);
        shell("input tap "+b.centerX()+" "+b.centerY());n.recycle();SystemClock.sleep(450);
    }
    private String shell(String command) throws Exception{
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command));
               ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] bytes=new byte[4096];int count;while((count=in.read(bytes))>=0)out.write(bytes,0,count);
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}