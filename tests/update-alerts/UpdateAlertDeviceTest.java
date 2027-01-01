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
            if("auto-offline".equals(phase)){
                check(!UpdateAlerts.online(c),"Offline fixture has an active network");
                UpdateDownloadService.prefs(c).edit().clear().commit();
                UpdateAlerts.prefs(c).edit().clear().commit();
                check(UpdateAlerts.sync(c)&&UpdateAutoDownloadJob.enabled(c),"Automatic download isn't default-enabled");
                check(!UpdateAutoDownloadJob.offer(c,result("v99.0.1",false)),"Offered unsigned/unchecked metadata");
                ReleaseUpdater.Result offered=result("v99.0.1",true);
                report("automatic preconditions: enabled="+UpdateAutoDownloadJob.enabled(c)
                    +" notify="+UpdateAlerts.canNotify(c)+" permission="+c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    +" notification manager="+manager().areNotificationsEnabled()+" active="+UpdateDownloadService.active()
                    +" tag="+UpdateDownloadService.prefs(c).getString("tag","")
                    +" downloadable="+offered.downloadable()+" eligible="+UpdateAutoDownloadJob.eligible(c,offered));
                boolean queued=UpdateAutoDownloadJob.offer(c,offered);
                if(!queued){
                    JobScheduler js=c.getSystemService(JobScheduler.class);
                    try{
                        JobInfo probe=new JobInfo.Builder(UpdateAutoDownloadJob.JOB,new ComponentName(c,UpdateAutoDownloadJob.class))
                            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).setRequiresBatteryNotLow(true)
                            .setRequiresStorageNotLow(true).setPersisted(true)
                            .setBackoffCriteria(30*60*1000L,JobInfo.BACKOFF_POLICY_EXPONENTIAL).build();
                        int scheduled=js.schedule(probe);
                        report("Direct identical scheduler result="+scheduled+" pending="+js.getPendingJob(UpdateAutoDownloadJob.JOB));
                        js.cancel(UpdateAutoDownloadJob.JOB);
                    }catch(Exception e){report("Direct scheduler exception "+android.util.Log.getStackTraceString(e));}
                }
                check(queued,"Valid stable release was not queued");
                JobInfo auto=c.getSystemService(JobScheduler.class).getPendingJob(UpdateAutoDownloadJob.JOB);
                check(auto!=null&&auto.isPersisted()&&auto.getNetworkType()==JobInfo.NETWORK_TYPE_UNMETERED
                    &&auto.isRequireBatteryNotLow()&&auto.isRequireStorageNotLow(),"Automatic job constraints missing");
                check(!UpdateAutoDownloadJob.active()&&UpdateDownloadService.partial(c).length()==0,"Downloaded while offline");
                check(UpdateAutoDownloadJob.WAITING.equals(UpdateDownloadService.prefs(c).getString("phase","")),"Wrong queued state");
                check(!UpdateAutoDownloadJob.offer(c,result("v99.0.2",true)),"Replaced queued download");
                report("Real persisted Android unmetered job queued; no network transfer or replacement while offline");
                UpdateAutoDownloadJob.setEnabled(c,false);
                check(c.getSystemService(JobScheduler.class).getPendingJob(UpdateAutoDownloadJob.JOB)==null
                    &&UpdateDownloadService.PAUSED.equals(UpdateDownloadService.prefs(c).getString("phase","")),"Opt-out did not cancel/pause automatic job");
                check(!UpdateAutoDownloadJob.offer(c,result("v99.0.2",true)),"Opt-out ignored");
                UpdateDownloadService.prefs(c).edit().clear().commit();
                UpdateAutoDownloadJob.setEnabled(c,true);
                check(UpdateAutoDownloadJob.offer(c,result("v99.0.2",true)),"Unable to requeue after explicit opt-in");
                UpdateDownloadService.command(c,UpdateDownloadService.STOP);
                check(c.getSystemService(JobScheduler.class).getPendingJob(UpdateAutoDownloadJob.JOB)==null
                    &&UpdateDownloadService.prefs(c).getString("tag","").isEmpty(),"Queued Stop did not delete metadata");
                check(!UpdateAutoDownloadJob.offer(c,result("v99.0.2",true)),"Stopped release restarted automatically");
                check(UpdateAutoDownloadJob.offer(c,result("v99.0.3",true)),"New stable release was not eligible");
                UpdateAlerts.setEnabled(c,false);
                check(!UpdateAutoDownloadJob.enabled(c)&&c.getSystemService(JobScheduler.class).getPendingJob(UpdateAutoDownloadJob.JOB)==null,
                    "Existing alert opt-out did not stop automatic job");
                check(!UpdateAutoDownloadJob.active()&&!UpdateDownloadService.verified(c).exists(),"Unexpected installable APK");
                report("Opt-out, Stop suppression, later versions, notification opt-out and no installation verified");
            }else if("auto-run".equals(phase)){
                // The dedicated test build sets its installed version to 1.0.78;
                // network download is a real official 1.0.79 asset. The re-signed
                // instrumentation APK cannot accept its original signer, so the
                // app must reject it after genuine download and SHA-256 success.
                check("1.0.78".equals(ReleaseUpdater.installed(c)),"Wrong disposable test baseline");
                UpdateAlerts.prefs(c).edit().clear().commit();
                UpdateDownloadService.prefs(c).edit().clear().commit();
                JSONObject m=metadata("v1.0.79",true);
                m.getJSONArray("assets").getJSONObject(0).put("size",88508045)
                    .put("digest","sha256:6152f4323a7018a7270c4361cbb1ca9461090d6e79e274d45179d90694431bdd");
                ReleaseUpdater.Result release=ReleaseUpdater.review(ReleaseUpdater.installed(c),m);
                check(UpdateAutoDownloadJob.offer(c,release),"Actual release not queued");
                // The OS chooses when a constrained job starts. Force the test
                // scheduler only in this emulator; the job itself enforces the
                // real active validated unmetered network again before any socket.
                android.os.ParcelFileDescriptor fd=getUiAutomation().executeShellCommand("cmd jobscheduler run -f "+c.getPackageName()+" "+UpdateAutoDownloadJob.JOB);
                try(java.io.InputStream in=new android.os.ParcelFileDescriptor.AutoCloseInputStream(fd)){while(in.read()!=-1){}}
                long end=SystemClock.elapsedRealtime()+240000;
                boolean downloading=false;
                while(SystemClock.elapsedRealtime()<end){
                    SharedPreferences prefs=UpdateDownloadService.prefs(c);
                    String state=prefs.getString("phase","");
                    if(UpdateDownloadService.DOWNLOADING.equals(state)||UpdateDownloadService.VERIFYING.equals(state))downloading=true;
                    if(UpdateDownloadService.FAILED.equals(state)){
                        check(prefs.getString("message","").contains("signing certificate differs"),"Real download failed before intended signer check: "+prefs.getString("message",""));
                        check(!UpdateDownloadService.verified(c).exists()&&!UpdateDownloadService.partial(c).exists(),"Rejected APK retained");
                        report("Real automatic official HTTPS APK bytes downloaded and checksum matched; mismatched test signer rejected, no installation");
                        break;
                    }
                    SystemClock.sleep(250);
                }
                check(downloading&&UpdateDownloadService.FAILED.equals(UpdateDownloadService.prefs(c).getString("phase","")),"Automatic worker did not complete");
            }else if("reboot".equals(phase)){
                // Do not call sync: prove Android persisted the original job.
                schedule();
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
                schedule();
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
