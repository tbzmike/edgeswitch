package za.co.edgeswitch.sidebar;
import android.Manifest;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.service.notification.StatusBarNotification;
import android.view.accessibility.AccessibilityNodeInfo;
import org.json.*;

public class UpdateAlertDeviceTest extends Instrumentation {
    private String phase="normal";
    private Context c;
    @Override public void onCreate(Bundle arguments){super.onCreate(arguments);if(arguments!=null)phase=arguments.getString("phase","normal");start();}
    private static void check(boolean yes,String why){if(!yes)throw new AssertionError(why);}
    private void report(String s){Bundle result=new Bundle();result.putString("stream","\nCHECK: "+s+"\n");sendStatus(1,result);}
    private NotificationManager manager(){return c.getSystemService(NotificationManager.class);}
    private StatusBarNotification active(){
        for(StatusBarNotification n:manager().getActiveNotifications())if(n.getId()==UpdateAlerts.NOTICE)return n;
        return null;
    }
    private boolean awaitNotice(boolean present){
        for(int i=0;i<50;i++){if((active()!=null)==present)return true;SystemClock.sleep(100);}
        return false;
    }
    private void schedule(){
        JobInfo pending=c.getSystemService(JobScheduler.class).getPendingJob(UpdateAlerts.JOB);
        check(pending!=null&&pending.isPeriodic()&&pending.isPersisted(),"Missing persisted daily scheduler");
        check(pending.getIntervalMillis()==UpdateAlertPolicy.DAY&&pending.getFlexMillis()==UpdateAlertPolicy.FLEX,"Daily cadence changed");
        check(pending.getNetworkType()==JobInfo.NETWORK_TYPE_ANY&&pending.isRequireBatteryNotLow(),"Network and battery constraints missing");
    }
    private JSONObject metadata(String tag,boolean verified)throws Exception{
        JSONObject asset=new JSONObject().put("name","EdgeSwitch-"+ReleasePolicy.displayVersion(tag)+".apk")
                .put("state","uploaded").put("size",88881106)
                .put("digest",verified?"sha256:b0b540abc1009835970a4f158ec18b868ab6d59d2f9b19dc4d8559592ca5b83c":"");
        return new JSONObject().put("draft",false).put("prerelease",false).put("tag_name",tag)
                .put("assets",new JSONArray().put(asset));
    }
    private ReleaseUpdater.Result result(String tag,boolean verified)throws Exception{
        return ReleaseUpdater.review(ReleaseUpdater.installed(c),metadata(tag,verified));
    }
    private static boolean contains(AccessibilityNodeInfo node,String text){
        if(node==null)return false;
        if(String.valueOf(node.getText()).contains(text))return true;
        for(int i=0;i<node.getChildCount();i++)if(contains(node.getChild(i),text))return true;
        return false;
    }
    private static AccessibilityNodeInfo find(AccessibilityNodeInfo n,String text){
        if(n==null)return null;
        if(text.equals(String.valueOf(n.getText())))return n;
        for(int i=0;i<n.getChildCount();i++){
            AccessibilityNodeInfo match=find(n.getChild(i),text);
            if(match!=null)return match;
        }
        return null;
    }
    private void toggleFromUpdater(boolean on){
        long end=SystemClock.elapsedRealtime()+10000;
        while(SystemClock.elapsedRealtime()<end){
            AccessibilityNodeInfo n=find(getUiAutomation().getRootInActiveWindow(),"Automatic update notifications");
            if(n!=null){
                if(UpdateAlerts.enabled(c)==on)return;
                if(n.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
                    for(int i=0;i<40;i++){if(UpdateAlerts.enabled(c)==on)return;SystemClock.sleep(100);}
                }
            }
            SystemClock.sleep(250);
        }
        throw new AssertionError("Could not toggle automatic update notifications in actual updater");
    }
    @Override public void onStart(){
        Bundle out=new Bundle();c=getTargetContext();int code=Activity.RESULT_CANCELED;
        try{
            if("reboot".equals(phase)){
                // Shell asserts the actual persisted OS job before instrumentation. On API 30, instrumentation force-stops and cancels it.
                if(Build.VERSION.SDK_INT>30)schedule();
                check(UpdateAlerts.enabled(c),"User preference lost across reboot");
                check("99.0.1".equals(UpdateAlerts.prefs(c).getString(UpdateAlerts.LAST,"")),"Dedup state lost across reboot");
                check(!UpdateAlerts.deliver(c,result("v99.0.1",true)),"Repeated alert after reboot");
                report("Persisted native daily schedule and last-notified version survived real reboot");
            }else if("blocked".equals(phase)){
                check(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED,"Permission was not revoked");
                UpdateAlerts.clear(c);UpdateAlerts.prefs(c).edit().remove(UpdateAlerts.LAST).commit();
                check(!UpdateAlerts.canNotify(c)&&!UpdateAlerts.deliver(c,result("v99.0.1",true)),"Denied permission produced notification");
                check(!UpdateAlerts.prefs(c).contains(UpdateAlerts.LAST)&&awaitNotice(false),"Denied permission consumed notification eligibility");
                check(UpdateAlerts.sync(c),"Could not retain schedule after denial");schedule();
                report("Runtime notification denial prevented notification and left it eligible after grant");
            }else if("offline".equals(phase)){
                check(!UpdateAlerts.online(c),"Emulator still has internet-capable active network");
                if(Build.VERSION.SDK_INT>30)schedule();
                String last=UpdateAlerts.prefs(c).getString(UpdateAlerts.LAST,"");
                check("99.0.1".equals(last)&&active()==null,"Offline forced job posted or consumed new notification");
                report("Disconnected emulator: persisted native job requires network and forced start did not notify");
            }else{
                check(UpdateAlerts.canNotify(c),"Notification permission missing in positive test");
                UpdateAlerts.clear(c);UpdateAlerts.prefs(c).edit().clear().commit();
                check(UpdateAlerts.enabled(c)&&UpdateAlerts.sync(c),"Default enabled schedule failed");schedule();
                check(UpdateAlerts.sync(c),"Idempotent reschedule failed");schedule();
                String installed=ReleaseUpdater.installed(c);
                check(!UpdateAlerts.deliver(c,result("v"+installed,true)),"Current release alerted");
                check(!UpdateAlerts.deliver(c,result("v99.0.1",false)),"Unchecked release alerted");
                for(String invalid:new String[]{"draft","prerelease"}){
                    try{ReleaseUpdater.review(installed,metadata("v99.0.1",true).put(invalid,true));
                        throw new AssertionError("Invalid release accepted: "+invalid);}
                    catch(java.io.IOException expected){}
                }
                check(awaitNotice(false),"Unexpected initial notification");
                check(UpdateAlerts.deliver(c,result("v99.0.1",true))&&awaitNotice(true),"New valid update did not notify");
                StatusBarNotification n=active();check(n!=null&&String.valueOf(n.getNotification().extras.get(Notification.EXTRA_TITLE)).contains("99.0.1"),"Incorrect notification title");
                check(!UpdateAlerts.deliver(c,result("99.0.1",true)),"Duplicate update notification");
                check(n.getNotification().contentIntent!=null,"Notifier has no updater action");
                report("Actual Android notification created once for newer stable verified release only");
                // Tap the exact notification action. It must only open the existing updater.
                // Android 14+ requires foreground context for direct PendingIntent.send.
                // Notification action itself still uses only the production updater intent.
                GettingStarted.store(c).edit().putBoolean(GettingStarted.SEEN,true).commit();
                WhatsNew.seen(c);
                startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                n.getNotification().contentIntent.send();
                long end=SystemClock.elapsedRealtime()+15000;
                boolean visible=false;
                while(SystemClock.elapsedRealtime()<end){
                    if(contains(getUiAutomation().getRootInActiveWindow(),"EdgeSwitch updates")){visible=true;break;}
                    SystemClock.sleep(250);
                }
                check(visible,"Notification did not open the built-in updater");
                check(UpdateDownloadService.prefs(c).getString("tag","").isEmpty()&&!UpdateDownloadService.active(),"Opened alert started downloading");
                report("Notification action opened the updater; no download or install started");
                UpdateAlerts.clear(c);
                UpdateDownloadService.prefs(c).edit().putString("tag","v99.0.2").commit();
                check(!UpdateAlerts.deliver(c,result("v99.0.2",true)),"Already pending download re-notified");
                UpdateDownloadService.prefs(c).edit().remove("tag").commit();
                toggleFromUpdater(false);
                check(!UpdateAlerts.enabled(c),"Could not disable background checks");
                check(c.getSystemService(JobScheduler.class).getPendingJob(UpdateAlerts.JOB)==null,"Opt-out didn't cancel scheduled job");
                check(!UpdateAlerts.deliver(c,result("v99.0.2",true))&&awaitNotice(false),"Opt-out did not suppress update");
                toggleFromUpdater(true);
                check(UpdateAlerts.enabled(c),"Could not reenable background checks");
                schedule();
                check(!UpdateAlerts.deliver(c,result("v99.0.1",true)),"Reenable duplicated last notification");
                check("99.0.1".equals(UpdateAlerts.prefs(c).getString(UpdateAlerts.LAST,"")),"Dedup metadata changed unexpectedly");
                report("Opt-out cancels job and alert, reenable schedules once without duplicate notification");
            }
            out.putString("stream","\nPASS: EdgeSwitch native update alerts "+phase+"\n");code=Activity.RESULT_OK;
        }catch(Throwable ex){out.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(ex));}
        finally{finish(code,out);}
    }
}
