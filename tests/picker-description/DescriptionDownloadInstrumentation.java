package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.PowerManager;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

public final class DescriptionDownloadInstrumentation extends Instrumentation {
    private Context app;
    private PowerManager power;
    private Activity activity;

    @Override public void onCreate(Bundle arguments){super.onCreate(arguments);start();}

    @Override public void onStart(){
        Bundle result=new Bundle();
        app=getTargetContext();
        power=app.getSystemService(PowerManager.class);
        try{
            check(DescriptionScope.USER.includes(0)&&!DescriptionScope.USER.includes(1),"User scope flags");
            check(DescriptionScope.SYSTEM.includes(android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP),
                    "Updated system apps must count as system apps");
            activity=startActivitySync(new Intent(app,AppDescriptionsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            choose("User apps only");
            waitFor("user progress",()->state().total==18&&state().done>=1);
            assertProgressNotification();
            shell("input keyevent KEYCODE_HOME");
            waitFor("activity minimized",()->!activity.hasWindowFocus());
            int home=state().done;
            waitFor("continued after Home",()->state().done>home);
            shell("input keyevent KEYCODE_SLEEP");
            waitFor("screen is off",()->!power.isInteractive());
            int off=state().done;
            waitFor("continued with the screen off",()->state().done>off&&!power.isInteractive());
            command("Pause");
            waitFor("paused",()->state().phase==AppDescriptionDownloadService.Phase.PAUSED);
            int paused=state().done;
            SystemClock.sleep(1950);
            check(state().done==paused,"Progress changed while paused");
            command("Resume");
            waitFor("continued after Resume with screen off",()->state().done>paused&&!power.isInteractive());
            command("Stop");
            waitFor("stopped",()->state().phase==AppDescriptionDownloadService.Phase.FINISHED&&notification()==null);
            assertReport("user",18,false);
            check(state().step.contains("stopped"),"Stop message missing");
            check(AppDescriptions.get(app).count()>0,"Stop removed saved descriptions");
            shell("input keyevent KEYCODE_WAKEUP");
            shell("wm dismiss-keyguard");
            bringActivityBack();
            choose("System apps only");
            waitFor("system run",()->state().scope==DescriptionScope.SYSTEM&&state().total==6);
            waitFor("system complete",()->state().phase==AppDescriptionDownloadService.Phase.FINISHED);
            assertReport("system",6,true);
            choose("Both user and system apps");
            waitFor("both scopes",()->state().scope==DescriptionScope.BOTH&&state().total==24);
            waitFor("both complete",()->state().phase==AppDescriptionDownloadService.Phase.FINISHED);
            assertReport(null,24,true);
            waitFor("Android removes the completed notification",()->notification()==null);
            result.putString("stream","PASS: all three scopes, minimized and screen-off progress, notification Pause/Resume/Stop, retained results.\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){
            result.putString("stream",android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED,result);
        }finally{
            try{shell("input keyevent KEYCODE_WAKEUP");shell("wm dismiss-keyguard");}catch(Exception ignored){}
            if(activity!=null)runOnMainSync(activity::finish);
        }
    }

    private void bringActivityBack() throws Exception {
        activity=startActivitySync(new Intent(app,AppDescriptionsActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        waitForIdleSync();
    }
    private void choose(String label) throws Exception {
        click("Download or refresh descriptions");
        click(label);
        click("Download");
    }
    private void click(String label) throws Exception {
        waitFor("button "+label,()->{
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root==null)return false;
            for(AccessibilityNodeInfo node:root.findAccessibilityNodeInfosByText(label)){
                if(!label.equalsIgnoreCase(node.getText()==null?"":node.getText().toString())||!node.isEnabled())continue;
                AccessibilityNodeInfo target=node;
                while(target!=null&&!target.isClickable())target=target.getParent();
                if(target!=null&&target.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;
                android.graphics.Rect bounds=new android.graphics.Rect();
                node.getBoundsInScreen(bounds);
                if(!bounds.isEmpty()){
                    try{shell("input tap "+bounds.centerX()+" "+bounds.centerY());return true;}
                    catch(Exception ignored){}
                }
            }
            return false;
        });
    }
    private void assertReport(String kind,int total,boolean complete){
        DescriptionDownloadReport report=DescriptionDownloadReport.decode(AppDescriptionDownloadService.reportText(app));
        check(report!=null&&report.total==total&&report.done()>0,"Wrong report totals");
        check(!complete||report.done()==total,"Incomplete report");
        for(int i=0;i<report.rows.length();i++){
            String pkg=report.rows.optJSONObject(i).optString("pkg");
            if(kind!=null)check(pkg.contains("."+kind),"Wrong package scope: "+pkg);
        }
        if(complete)check(report.counts[DescriptionDownloadReport.SKIPPED]==1,"Resource-only package should be skipped");
    }
    private AppDescriptionDownloadService.Snapshot state(){
        AtomicReference<AppDescriptionDownloadService.Snapshot> r=new AtomicReference<>();
        runOnMainSync(()->r.set(AppDescriptionDownloadService.snapshot()));
        AppDescriptionDownloadService.Snapshot state=r.get();
        if(state==null)throw new IllegalStateException("No download state yet");
        return state;
    }
    private Notification notification(){
        NotificationManager manager=app.getSystemService(NotificationManager.class);
        for(StatusBarNotification n:manager.getActiveNotifications())
            if(n.getId()==AppDescriptionDownloadService.NOTIFICATION_ID)return n.getNotification();
        return null;
    }
    private void assertProgressNotification() throws Exception {
        waitFor("numeric notification progress",()->{
            Notification n=notification();
            return n!=null&&n.extras.getInt(Notification.EXTRA_PROGRESS_MAX)==18
                    &&n.extras.getInt(Notification.EXTRA_PROGRESS)>0;
        });
    }
    private void command(String title) throws Exception {
        AtomicReference<Notification.Action> action=new AtomicReference<>();
        waitFor("notification action "+title,()->{
            Notification n=notification();
            if(n==null||n.actions==null)return false;
            for(Notification.Action candidate:n.actions)if(title.contentEquals(candidate.title)){
                action.set(candidate);return true;
            }
            return false;
        });
        action.get().actionIntent.send();
    }
    private void waitFor(String label,BooleanSupplier condition) throws InterruptedException {
        long deadline=SystemClock.elapsedRealtime()+30000;
        while(SystemClock.elapsedRealtime()<deadline){
            try{if(condition.getAsBoolean())return;}catch(IllegalStateException waiting){}
            Thread.sleep(120);
        }
        throw new AssertionError("Timed out waiting for "+label);
    }
    private String shell(String cmd) throws Exception {
        try(ParcelFileDescriptor fd=getUiAutomation().executeShellCommand(cmd);
                java.io.InputStream input=new java.io.FileInputStream(fd.getFileDescriptor())){
            return new String(input.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
        }
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
