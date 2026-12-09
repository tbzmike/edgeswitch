package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

public final class AppDescriptionsActivity extends Activity {
    private static final String REPORT="last_download";
    private TextView status,download,stop,clear,report;
    private volatile Thread job;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        Ui.Palette colors=new Ui.Palette(this);
        ScrollView scroll=new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        LinearLayout screen=new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,20);
        screen.setPadding(pad,pad,pad,pad);
        screen.setBackgroundColor(colors.bg);
        scroll.addView(screen,new ScrollView.LayoutParams(-1,-2));
        setContentView(scroll);
        Ui.place(this,screen,Ui.label(this,"App descriptions",24,colors.text),8);
        Ui.place(this,screen,Ui.label(this,
                "Download public Google Play, F-Droid, Aptoide, Uptodown and APKPure descriptions for your installed apps, including frozen apps. Open with and Share with can then search those descriptions offline.",
                15,colors.text),10);
        Ui.place(this,screen,Ui.label(this,
                "Only app identifiers are sent to the stores, one app at a time. Uptodown uses the app name to find a listing. Your files, links and searches are never sent. Keep this screen open while downloading. Some apps have no public listing. Wi-Fi is recommended.",
                14,colors.sub),8);
        android.widget.Switch search=new android.widget.Switch(this);
        search.setText("Search app descriptions in the main panel");
        search.setTextColor(colors.text);
        search.setMinHeight(Ui.dp(this,48));
        search.setChecked(Ui.prefs(this).getBoolean(AppDescriptions.MAIN_SEARCH,false));
        search.setOnCheckedChangeListener((button,checked)->Ui.prefs(this).edit()
                .putBoolean(AppDescriptions.MAIN_SEARCH,checked).apply());
        Ui.place(this,screen,search,8);
        Ui.place(this,screen,Ui.label(this,"Optional. Saved descriptions rank below normal matches. Open with and Share with always search descriptions.",13,colors.sub),5);
        status=Ui.label(this,"Loading saved count…",15,colors.sub);
        status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Ui.place(this,screen,status,8);
        download=Ui.action(this,"Download or refresh descriptions",true,colors);
        stop=Ui.action(this,"Stop download",false,colors);
        clear=Ui.action(this,"Clear downloaded descriptions",false,colors);
        report=Ui.action(this,"View last download report",false,colors);
        report.setEnabled(!reportText().isEmpty());
        report.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("App description download report")
                .setMessage(reportText()).setPositiveButton("Close",null).show());
        download.setOnClickListener(v->new AlertDialog.Builder(this)
                .setTitle("Download store descriptions?")
                .setMessage("Store lookups use package names or, for Uptodown, app names. Nothing you open or share is sent.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Download",(d,w)->startDownload()).show());
        stop.setOnClickListener(v->stopDownload());
        clear.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Clear downloaded descriptions?")
                .setMessage("Only EdgeSwitch’s saved description copies will be removed.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Clear",(d,w)->clearDescriptions()).show());
        Ui.place(this,screen,download,6);
        Ui.place(this,screen,stop,6);
        Ui.place(this,screen,report,6);
        Ui.place(this,screen,clear,6);
        buttons(false);
        new Thread(()->{
            int n=AppDescriptions.get(this).count();
            runOnUiThread(()->{if(job==null&&!isDestroyed()&&!isFinishing())status.setText(n+" descriptions saved on this phone.");});
        },"EdgeSwitch description count").start();
    }

    private String reportText(){
        return getSharedPreferences("description_download",MODE_PRIVATE).getString(REPORT,"");
    }
    private void saveReport(String value){
        getSharedPreferences("description_download",MODE_PRIVATE).edit().putString(REPORT,value).apply();
    }
    private void buttons(boolean busy){
        download.setEnabled(!busy);
        clear.setEnabled(!busy);
        stop.setEnabled(busy);
        report.setEnabled(!busy&&!reportText().isEmpty());
    }

    private void startDownload(){
        if(job!=null)return;
        buttons(true);
        status.setText("Finding installed apps…");
        Thread worker=new Thread(this::sync,"EdgeSwitch manual description download");
        job=worker;
        worker.start();
    }

    private void sync(){
        Thread thisJob=Thread.currentThread();
        AppDescriptions cache=AppDescriptions.get(this);
        PackageManager pm=getPackageManager();
        int full=0,partial=0,failed=0,withNotes=0,checked=0,total=0;
        boolean interrupted=false;
        String error="";
        StringBuilder lines=new StringBuilder();
        java.util.EnumMap<DescriptionStores,PickerStoreInfo.Failure> blocked=
                new java.util.EnumMap<>(DescriptionStores.class);
        try{
            List<ApplicationInfo> apps=pm.getInstalledApplications(AppLaunch.MATCH_INACTIVE);
            total=apps.size();
            for(ApplicationInfo app:apps){
                if(thisJob.isInterrupted()||blocked.size()==DescriptionStores.values().length)break;
                String pkg=app.packageName;
                PickerStoreInfo.Result best=null;
                DescriptionStores winner=null;
                StringBuilder reasons=new StringBuilder();
                for(DescriptionStores store:DescriptionStores.values()){
                    if(thisJob.isInterrupted())break;
                    PickerStoreInfo.Failure skip=blocked.get(store);
                    if(skip!=null){
                        reason(reasons,store,skip.label+" earlier in this download");
                        continue;
                    }
                    CharSequence label=store==DescriptionStores.UPTODOWN?app.loadLabel(pm):null;
                    PickerStoreInfo.Result result=PickerStoreInfo.download(pkg,label==null?null:label.toString(),store);
                    if(result.throttled)blocked.put(store,result.failure);
                    if(thisJob.isInterrupted())break;
                    if(result.listing!=null){
                        if(best==null||(!result.listing.summaryOnly&&best.listing.summaryOnly)){
                            best=result;
                            winner=store;
                        }
                        if(!result.listing.summaryOnly)break;
                        reason(reasons,store,"Only a short store summary was readable");
                    }else reason(reasons,store,result.failure.label);
                    Thread.sleep(250);
                }
                if(thisJob.isInterrupted())break;
                checked++;
                lines.append(pkg).append(" · ");
                if(best==null){
                    failed++;
                    lines.append("Failed: ").append(reasons);
                }else{
                    try{cache.save(pkg,best.text,winner.title);}
                    catch(RuntimeException storage){
                        failed++;
                        lines.append("Failed: could not save text on this phone.\n");
                        error="Local storage could not save a result. Earlier results are kept.";
                        break;
                    }
                    boolean incomplete=best.listing.summaryOnly||best.listing.limited;
                    if(incomplete)partial++;else full++;
                    if(!best.listing.notes.isEmpty())withNotes++;
                    lines.append(incomplete?"Partial description":"Description saved").append(" (")
                            .append(winner.title).append(")");
                    if(best.listing.limited)lines.append("; text exceeded the safety size limit");
                    if(best.listing.summaryOnly)lines.append("; full text unavailable");
                    lines.append(best.listing.notes.isEmpty()?"; What’s New unavailable":"; What’s New saved");
                    if(incomplete&&reasons.length()>0)lines.append(". ").append(reasons);
                }
                lines.append('\n');
                final String note="Checked "+checked+" / "+total+" · "+full+" full · "+partial+" partial · "+failed+" failed";
                runOnUiThread(()->{if(job==thisJob)status.setText(note);});
            }
            if(checked<total&&blocked.size()==DescriptionStores.values().length)
                error="Remaining apps weren’t checked because every store denied or limited requests.";
        }catch(InterruptedException stopped){interrupted=true;}
        catch(RuntimeException failure){error="The lookup or local save couldn’t continue. Earlier results are kept.";}
        interrupted|=thisJob.isInterrupted();
        String note=full+" full · "+partial+" partial · "+failed+" failed · "+withNotes+" with What’s New.";
        if(interrupted)error="Download stopped. Earlier results are kept.";
        String header=note+"\n"+checked+" of "+total+" installed apps checked; "+Math.max(0,total-checked)
                +" not checked.\n"+cache.count()+" descriptions saved on this phone in total."
                +(error.isEmpty()?"":"\n"+error);
        saveReport(header+"\n\n"+lines);
        finishJob(thisJob,note+(error.isEmpty()?"":" "+error));
    }

    private static void reason(StringBuilder builder,DescriptionStores store,String message){
        if(builder.length()!=0)builder.append("; ");
        builder.append(store.title).append(": ").append(message);
    }

    private void finishJob(Thread completed,String note){
        runOnUiThread(()->{
            if(job!=completed||isDestroyed())return;
            job=null;
            status.setText(note);
            buttons(false);
        });
    }

    private void stopDownload(){
        Thread running=job;
        if(running==null)return;
        running.interrupt();
        // Don't start another writer while a cancelled HTTPS read is unwinding.
        status.setText("Stopping… Descriptions already saved will be kept.");
    }

    private void clearDescriptions(){
        if(job!=null)return;
        buttons(true);
        Thread worker=new Thread(()->{
            Thread current=Thread.currentThread();
            try{
                AppDescriptions.get(this).clear();
                finishJob(current,"Downloaded descriptions cleared.");
            }catch(RuntimeException failure){finishJob(current,"Could not clear saved descriptions.");}
        },"EdgeSwitch clear descriptions");
        job=worker;
        worker.start();
    }
    @Override protected void onStop(){stopDownload();super.onStop();}
}
