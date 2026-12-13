package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import java.util.ArrayList;
import java.util.Comparator;
import org.json.JSONObject;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

public final class AppDescriptionsActivity extends Activity {
    private static final String REPORT="last_download";
    private TextView status,current,counts,download,stop,clear,report;
    private ProgressBar progress;
    private volatile boolean stopping;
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
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setVisibility(View.GONE);
        Ui.place(this,screen,progress,8);
        current=Ui.label(this,"",14,colors.text);
        counts=Ui.label(this,"",14,colors.sub);
        current.setVisibility(View.GONE);
        counts.setVisibility(View.GONE);
        Ui.place(this,screen,current,5);
        Ui.place(this,screen,counts,8);
        download=Ui.action(this,"Download or refresh descriptions",true,colors);
        stop=Ui.action(this,"Stop download",false,colors);
        clear=Ui.action(this,"Clear downloaded descriptions",false,colors);
        report=Ui.action(this,"View last download report",false,colors);
        report.setEnabled(!reportText().isEmpty());
        report.setOnClickListener(v->showReport());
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
        SettingsFinder.reveal(this,screen);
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
        stopping=false;
        status.setText("Finding installed apps…");
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(true);
        current.setVisibility(View.GONE);
        counts.setVisibility(View.GONE);
        Thread worker=new Thread(this::sync,"EdgeSwitch manual description download");
        job=worker;
        worker.start();
    }

    static int orderGroup(int flags){
        if(DescriptionDownloadReport.resourceOnly(flags))return 2;
        return (flags&ApplicationInfo.FLAG_SYSTEM)==0?0:1;
    }

    private String label(PackageManager pm,ApplicationInfo app){
        try{return app.loadLabel(pm).toString();}catch(RuntimeException ignored){return app.packageName;}
    }

    private void updateProgress(Thread worker,DescriptionDownloadReport r,String step){
        final int processed=r.done(),total=r.total;
        final String summary=r.counts[0]+" full  ·  "+r.counts[1]+" partial  ·  "+r.notes+" with What’s New"
                +"\n"+r.counts[2]+" no listing  ·  "+r.counts[3]+" couldn’t check  ·  "+r.counts[4]+" skipped";
        runOnUiThread(()->{
            if(job!=worker||stopping||isDestroyed()||isFinishing())return;
            progress.setIndeterminate(false);
            progress.setMax(Math.max(1,total));
            progress.setProgress(processed);
            int percent=total==0?100:(int)(processed*100L/total);
            status.setText(processed+" / "+total+" packages processed ("+percent+"%)");
            current.setText(step);
            current.setVisibility(View.VISIBLE);
            counts.setText(summary);
            counts.setVisibility(View.VISIBLE);
        });
    }

    private void sync(){
        Thread worker=Thread.currentThread();
        AppDescriptions cache=AppDescriptions.get(this);
        PackageManager pm=getPackageManager();
        DescriptionDownloadReport r=new DescriptionDownloadReport();
        java.util.EnumMap<DescriptionStores,PickerStoreInfo.Failure> blocked=
                new java.util.EnumMap<>(DescriptionStores.class);
        try{
            List<ApplicationInfo> apps=new ArrayList<>(pm.getInstalledApplications(AppLaunch.MATCH_INACTIVE));
            apps.sort(Comparator.comparingInt((ApplicationInfo app)->orderGroup(app.flags))
                    .thenComparing(app->app.packageName));
            r.total=apps.size();
            updateProgress(worker,r,"Starting with user-installed apps…");
            for(ApplicationInfo app:apps){
                if(worker.isInterrupted())break;
                String pkg=app.packageName, label=label(pm,app);
                int group=orderGroup(app.flags);
                if(group==2){
                    r.add(label,pkg,DescriptionDownloadReport.SKIPPED,"System package without app code",
                            "Resource-only system packages are not looked up in app stores.");
                    continue;
                }
                if(blocked.size()==DescriptionStores.values().length){
                    r.message="Stopped early: no remaining store could be queried after access denials or rate limits.";
                    break;
                }
                String appStage=group==0?"User-installed apps":"System apps";
                PickerStoreInfo.Result best=null;
                DescriptionStores winner=null;
                StringBuilder reasons=new StringBuilder();
                int missing=0,attempted=0;
                for(DescriptionStores store:DescriptionStores.values()){
                    if(worker.isInterrupted())break;
                    PickerStoreInfo.Failure skip=blocked.get(store);
                    if(skip!=null){
                        reason(reasons,store,"Skipped ("+skip.label.toLowerCase(java.util.Locale.ROOT)+" earlier)");
                        continue;
                    }
                    updateProgress(worker,r,appStage+"\n"+label+" · "+store.title);
                    PickerStoreInfo.Result result=PickerStoreInfo.download(pkg,label,store);
                    if(result.throttled)blocked.put(store,result.failure);
                    if(worker.isInterrupted())break;
                    attempted++;
                    if(result.failure==PickerStoreInfo.Failure.NOT_LISTED)missing++;
                    if(result.listing!=null){
                        if(best==null||(!result.listing.summaryOnly&&best.listing.summaryOnly)
                                ||(result.listing.summaryOnly==best.listing.summaryOnly&&best.listing.limited&&!result.listing.limited)){
                            best=result;
                            winner=store;
                        }
                        if(!result.listing.summaryOnly&&!result.listing.limited){
                            reason(reasons,store,"Full description found");
                            break;
                        }
                        reason(reasons,store,result.listing.limited?"Text exceeded the size limit":"Only a short summary was readable");
                    }else reason(reasons,store,result.failure.label);
                    Thread.sleep(250);
                }
                if(worker.isInterrupted())break;
                if(best==null){
                    boolean unlisted=DescriptionDownloadReport.onlyMissing(missing,attempted);
                    r.add(label,pkg,unlisted?DescriptionDownloadReport.UNLISTED:DescriptionDownloadReport.FAILED,
                            unlisted?"No match at any store lookup address":"Full lookup could not be completed",reasons.toString());
                }else{
                    try{cache.save(pkg,best.text,winner.title);}
                    catch(RuntimeException storage){
                        r.add(label,pkg,DescriptionDownloadReport.FAILED,"Couldn’t save on this phone",reasons.toString());
                        r.message="Stopped because local storage could not save a result. Earlier results are kept.";
                        break;
                    }
                    boolean partial=best.listing.summaryOnly||best.listing.limited;
                    boolean notes=!best.listing.notes.isEmpty();
                    if(notes)r.notes++;
                    r.add(label,pkg,partial?DescriptionDownloadReport.PARTIAL:DescriptionDownloadReport.FULL,
                            winner.title+(notes?" · What’s New saved":" · No What’s New saved"),reasons.toString());
                }
                updateProgress(worker,r,appStage+"\nFinished checking "+label);
            }
        }catch(InterruptedException stopped){worker.interrupt();}
        catch(RuntimeException failure){r.message="Couldn’t continue the lookup. Earlier results are kept.";}
        if(worker.isInterrupted())r.message="Download stopped. Earlier results are kept.";
        r.saved=cache.count();
        saveReport(r.encode());
        final String message=r.message.isEmpty()?"Download complete.":r.message;
        runOnUiThread(()->{if(job==worker)stopping=false;});
        updateProgress(worker,r,message);
        finishJob(worker,r.coverage());
    }

    private void showReport(){
        DescriptionDownloadReport r=DescriptionDownloadReport.decode(reportText());
        if(r==null){
            new AlertDialog.Builder(this).setTitle("Previous download report")
                    .setMessage("Run a new download to see the separate totals and app-by-app details.")
                    .setPositiveButton("Close",null).show();
            return;
        }
        Ui.Palette colors=new Ui.Palette(this);
        ScrollView scroll=new ScrollView(this);
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,20);
        panel.setPadding(pad,0,pad,pad);
        scroll.addView(panel);
        Ui.place(this,panel,Ui.label(this,r.coverage()+"\n"+Math.max(0,r.total-r.done())+" not processed"
                +"  ·  "+r.saved+" saved at end of download"
                +(r.message.isEmpty()?"":"\n"+r.message),15,colors.text),12);
        for(int i=0;i<DescriptionDownloadReport.LABELS.length;i++){
            final int group=i;
            TextView row=Ui.action(this,DescriptionDownloadReport.LABELS[i]+" ("+r.counts[i]+")",false,colors);
            row.setEnabled(r.counts[i]>0);
            row.setOnClickListener(v->showGroup(r,group));
            Ui.place(this,panel,row,6);
        }
        Ui.place(this,panel,Ui.label(this,r.notes+" descriptions with What’s New saved",14,colors.sub),10);
        new AlertDialog.Builder(this).setTitle("Description download report").setView(scroll)
                .setPositiveButton("Close",null).show();
    }

    private void showGroup(DescriptionDownloadReport r,int group){
        ArrayList<JSONObject> rows=new ArrayList<>();
        for(int i=0;i<r.rows.length();i++){
            JSONObject row=r.rows.optJSONObject(i);
            if(row!=null&&row.optInt("group",-1)==group)rows.add(row);
        }
        String[] titles=new String[rows.size()];
        for(int i=0;i<rows.size();i++){
            JSONObject row=rows.get(i);
            titles[i]=row.optString("app")+"\n"+row.optString("info");
        }
        AlertDialog list=new AlertDialog.Builder(this).setTitle(DescriptionDownloadReport.LABELS[group])
                .setItems(titles,null).setPositiveButton("Close",null).create();
        list.show();
        list.getListView().setOnItemClickListener((parent,view,index,id)->{
            JSONObject row=rows.get(index);
            new AlertDialog.Builder(this).setTitle(row.optString("app"))
                    .setMessage(row.optString("pkg")+"\n\n"+row.optString("info")+"\n\n"+row.optString("detail"))
                    .setPositiveButton("Close",null).show();
        });
    }

    private static void reason(StringBuilder builder,DescriptionStores store,String message){
        if(builder.length()!=0)builder.append('\n');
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
        stopping=true;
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
                runOnUiThread(()->{progress.setVisibility(View.GONE);AppDescriptionsActivity.this.current.setVisibility(View.GONE);counts.setVisibility(View.GONE);});
                finishJob(current,"Downloaded descriptions cleared.");
            }catch(RuntimeException failure){finishJob(current,"Could not clear saved descriptions.");}
        },"EdgeSwitch clear descriptions");
        job=worker;
        worker.start();
    }
    @Override protected void onStop(){stopDownload();super.onStop();}
}
