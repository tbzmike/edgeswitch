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
    private TextView status,download,stop,clear;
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
                "Download public Google Play and F-Droid descriptions for your installed apps, including frozen apps. Open with and Share with can then search those descriptions offline.",
                15,colors.text),10);
        Ui.place(this,screen,Ui.label(this,
                "Only package names are sent to the stores, one at a time. Your files, links and searches are never sent. Keep this screen open while downloading. Some apps have no public listing.",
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
        download.setOnClickListener(v->new AlertDialog.Builder(this)
                .setTitle("Download store descriptions?")
                .setMessage("Google Play and F-Droid will receive individual package names for the apps checked. Nothing you open or share is sent.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Download",(d,w)->startDownload()).show());
        stop.setOnClickListener(v->stopDownload());
        clear.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Clear downloaded descriptions?")
                .setMessage("Only EdgeSwitch’s saved description copies will be removed.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Clear",(d,w)->clearDescriptions()).show());
        Ui.place(this,screen,download,6);
        Ui.place(this,screen,stop,6);
        Ui.place(this,screen,clear,6);
        buttons(false);
        new Thread(()->{
            int n=AppDescriptions.get(this).count();
            runOnUiThread(()->{if(job==null&&!isDestroyed()&&!isFinishing())status.setText(n+" descriptions saved on this phone.");});
        },"EdgeSwitch description count").start();
    }

    private void buttons(boolean busy){
        download.setEnabled(!busy);
        clear.setEnabled(!busy);
        stop.setEnabled(busy);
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
        int found=0,unavailable=0,index=0,total=0;
        try{
            List<ApplicationInfo> apps=pm.getInstalledApplications(AppLaunch.MATCH_INACTIVE);
            total=apps.size();
            boolean play=true,fdroid=true;
            for(ApplicationInfo app:apps){
                if(thisJob.isInterrupted()||(!play&&!fdroid))break;
                index++;
                String pkg=app.packageName;
                boolean fFirst=false;
                try{
                    String installer=pm.getInstallerPackageName(pkg);
                    fFirst="org.fdroid.fdroid".equals(installer)||"org.fdroid.basic".equals(installer);
                }catch(RuntimeException unavailableInstaller){}
                String name=null;
                for(int i=0;i<2;i++){
                    if(thisJob.isInterrupted())break;
                    boolean f=i==0?fFirst:!fFirst;
                    if(f?!fdroid:!play)continue;
                    String store=f?"F-Droid":"Google Play";
                    PickerStoreInfo.Result result=PickerStoreInfo.download(pkg,store);
                    if(result.throttled){if(f)fdroid=false;else play=false;}
                    if(thisJob.isInterrupted())break;
                    if(result.text!=null){cache.save(pkg,result.text,store);name=result.text;}
                    // Keep a single polite request stream and stop when cancelled.
                    Thread.sleep(250);
                    if(name!=null)break;
                }
                if(thisJob.isInterrupted())break;
                if(name==null)unavailable++;else found++;
                final String note="Checked "+index+" / "+total+" apps · "+found+" descriptions downloaded";
                runOnUiThread(()->{if(job==thisJob)status.setText(note);});
            }
            String note="Downloaded "+found+" descriptions. "+unavailable+" checked apps returned no description."
                    +(index<total?" Stopped after "+index+" of "+total+" apps because the stores denied or limited requests.":"")
                    +" "+cache.count()+" saved in total.";
            finishJob(thisJob,note);
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
        catch(RuntimeException failure){finishJob(thisJob,"Could not finish. Descriptions already saved are kept.");}
        finally{
            if(thisJob.isInterrupted())finishJob(thisJob,"Download stopped. Descriptions already saved are kept.");
        }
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
