package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;

public final class PickerDescriptionInstrumentation extends Instrumentation {
    private boolean enableMain;
    @Override public void onCreate(Bundle arguments){
        super.onCreate(arguments);
        enableMain=arguments!=null&&"yes".equals(arguments.getString("enableMain"));
        start();
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            String example="<meta property='og:description' content='Archiveproof tools &amp; offline documents.'>";
            String body=PickerStoreInfo.extract(example);
            if(!"Archiveproof tools & offline documents.".equals(body))
                throw new AssertionError("Failed to extract a store description");
            if(enableMain)Ui.prefs(getTargetContext()).edit().putBoolean(AppDescriptions.MAIN_SEARCH,true).commit();
            else if(Ui.prefs(getTargetContext()).getBoolean(AppDescriptions.MAIN_SEARCH,false))
                throw new AssertionError("Main-panel description matching is not off by default");
            String mock="<meta name='description' content='Video player research fixture'>"
                    +"<div>Package Name</div><div>org.videolan.vlc</div>";
            if(PickerStoreInfo.descriptionForPage(mock,"org.wrong.vlc",DescriptionStores.UPTODOWN)!=null
                    ||!"Video player research fixture".equals(PickerStoreInfo.descriptionForPage(
                    mock,"org.videolan.vlc",DescriptionStores.UPTODOWN)))
                throw new AssertionError("Uptodown exact package verification failed");
            String json="{\"nodes\":{\"meta\":{\"data\":{\"package\":\"org.videolan.vlc\","
                    +"\"media\":{\"description\":\"Play videos from your device.\"}}}}}";
            if(PickerStoreInfo.aptoideDescription(json,"org.wrong.vlc")!=null
                    ||!"Play videos from your device.".equals(PickerStoreInfo.aptoideDescription(json,"org.videolan.vlc")))
                throw new AssertionError("Aptoide exact package verification failed");
            String play="<div class='bARER' data-g-id='description'>Full player description.<br>Still part of the description.</div>"
                    +"<section><header><div><h2>What’s new</h2></div></header>"
                    +"<div class='SfzRHd'><div itemprop='description'>Fixed a playback issue.</div></div></section>";
            StoreListingText google=PickerStoreInfo.fullPage(play,"org.videolan.vlc",DescriptionStores.PLAY);
            if(google.summaryOnly||!google.description.contains("Still part")||!google.notes.contains("Fixed a playback")
                    ||google.description.contains("Fixed a playback"))throw new AssertionError("Google Play full listing parsing failed");
            String fdroid="<div class='package-whats-new' id='whats_new'>Improved document previews.</div>"
                    +"<div class='package-description' dir='auto'>Longer app description.</div>";
            StoreListingText fd=PickerStoreInfo.fullPage(fdroid,"org.videolan.vlc",DescriptionStores.FDROID);
            if(fd.summaryOnly||!fd.notes.contains("Improved")||!fd.description.contains("Longer"))
                throw new AssertionError("F-Droid full listing parsing failed");
            StoreListingText summary=PickerStoreInfo.fullPage(example,"org.videolan.vlc",DescriptionStores.PLAY);
            if(!summary.summaryOnly||!summary.notes.isEmpty())
                throw new AssertionError("Short metadata must be reported as a summary, not a full listing");
            if(!enableMain) verifyReport();
            AppDescriptions db=AppDescriptions.get(getTargetContext());
            db.save("za.co.edgeswitch.filehandler",body,"F-Droid");
            if(!body.equals(db.find("za.co.edgeswitch.filehandler")))
                throw new AssertionError("Description not saved in local index");
            result.putString("stream","PASS: seeded verified offline store description\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){
            result.putString("stream",failure.toString());
            finish(Activity.RESULT_CANCELED,result);
        }
    }
    private void verifyReport() throws Exception {
        int system=android.content.pm.ApplicationInfo.FLAG_SYSTEM;
        int code=android.content.pm.ApplicationInfo.FLAG_HAS_CODE;
        if(AppDescriptionsActivity.orderGroup(code)!=0||AppDescriptionsActivity.orderGroup(system|code)!=1
                ||AppDescriptionsActivity.orderGroup(system)!=2||AppDescriptionsActivity.orderGroup(0)!=0)
            throw new AssertionError("System resource/filter order is wrong");
        if(!DescriptionDownloadReport.onlyMissing(5,5)||DescriptionDownloadReport.onlyMissing(4,5)
                ||DescriptionDownloadReport.onlyMissing(4,4))
            throw new AssertionError("Missing listings must not mask unverified stores");
        DescriptionDownloadReport report=new DescriptionDownloadReport();
        report.total=397;
        report.add("Fixture Reader","za.co.edgeswitch.filehandler",DescriptionDownloadReport.FULL,"Google Play","Full description found");
        report.add("Fixture Overlay","za.co.edgeswitch.overlay",DescriptionDownloadReport.SKIPPED,"System package without app code","Not looked up");
        report.add("Fixture Timeout","za.co.edgeswitch.timeout",DescriptionDownloadReport.FAILED,"Could not check","Google Play: Store request timed out");
        report.message="Download stopped. Earlier results are kept.";
        String json=report.encode();
        DescriptionDownloadReport round=DescriptionDownloadReport.decode(json);
        if(round==null||round.done()!=3||round.counts[3]!=1||!round.message.equals(report.message))
            throw new AssertionError("Structured report did not survive save/load");
        android.content.SharedPreferences p=getTargetContext().getSharedPreferences("description_download",0);
        p.edit().putString("last_download",json).commit();
        android.content.Intent intent=new android.content.Intent(getTargetContext(),AppDescriptionsActivity.class)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity activity=startActivitySync(intent);
        try{
            java.lang.reflect.Field job=AppDescriptionsActivity.class.getDeclaredField("job");
            java.lang.reflect.Field bar=AppDescriptionsActivity.class.getDeclaredField("progress");
            java.lang.reflect.Field button=AppDescriptionsActivity.class.getDeclaredField("report");
            java.lang.reflect.Method progress=AppDescriptionsActivity.class.getDeclaredMethod("updateProgress",
                    Thread.class,DescriptionDownloadReport.class,String.class);
            job.setAccessible(true);bar.setAccessible(true);button.setAccessible(true);progress.setAccessible(true);
            Thread fixture=new Thread();
            runOnMainSync(()->{
                try{
                    job.set(activity,fixture);
                    progress.invoke(activity,fixture,round,"Checking Google Play");
                    android.widget.ProgressBar widget=(android.widget.ProgressBar)bar.get(activity);
                    if(widget.getMax()!=397||widget.getProgress()!=3||widget.isIndeterminate())
                        throw new AssertionError("Progress bar does not use the actual processed count");
                    job.set(activity,null);
                    ((android.view.View)button.get(activity)).performClick();
                }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
            });
            waitForIdleSync();
            requireText("Couldn’t check (1)",true);
            requireText("Google Play: Store request timed out",false);
        }finally{
            runOnMainSync(activity::finish);
            p.edit().remove("last_download").commit();
        }
    }
    private void requireText(String value,boolean expected) throws InterruptedException {
        for(int attempt=0;attempt<8;attempt++){
            android.view.accessibility.AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root!=null){
                boolean found=!root.findAccessibilityNodeInfosByText(value).isEmpty();
                root.recycle();
                if(found==expected)return;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("Wrong report visibility for: "+value);
    }
}
