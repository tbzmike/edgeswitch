package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.Manifest;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import java.util.ArrayList;
import org.json.JSONObject;
import android.widget.ScrollView;
import android.widget.TextView;

public final class AppDescriptionsActivity extends Activity {
    private static final int NOTIFICATION_PERMISSION=41;
    private TextView status,current,counts,download,pause,stop,clear,report;
    private ProgressBar progress;
    private static boolean clearing;
    static boolean clearingDescriptions(){return clearing;}
    private DescriptionScope pendingScope;
    private final Runnable renderDownload=this::renderDownload;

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
                "Only app identifiers are sent to the stores, one app at a time. Uptodown uses the app name to find a listing. Your files, links and searches are never sent. Downloads continue in the background with a progress notification. Some apps have no public listing. Wi-Fi is recommended.",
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
        pause=Ui.action(this,"Pause download",false,colors);
        stop=Ui.action(this,"Stop download",false,colors);
        clear=Ui.action(this,"Clear downloaded descriptions",false,colors);
        report=Ui.action(this,"View last download report",false,colors);
        report.setEnabled(!AppDescriptionDownloadService.reportText(this).isEmpty());
        report.setOnClickListener(v->showReport());
        download.setOnClickListener(v->chooseScope());
        pause.setOnClickListener(v->AppDescriptionDownloadService.toggle(this));
        stop.setOnClickListener(v->AppDescriptionDownloadService.stop(this));
        clear.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Clear downloaded descriptions?")
                .setMessage("Only EdgeSwitch’s saved description copies will be removed.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Clear",(d,w)->clearDescriptions()).show());
        TextView semantic=Ui.action(this,"Smart semantic search",false,colors);
        semantic.setOnClickListener(v->startActivity(new Intent(this,SemanticSetupActivity.class)));
        Ui.place(this,screen,semantic,6);
        Ui.place(this,screen,download,6);
        Ui.place(this,screen,pause,6);
        Ui.place(this,screen,stop,6);
        Ui.place(this,screen,report,6);
        SettingsFinder.reveal(this,screen);
        Ui.place(this,screen,clear,6);
        if(state!=null&&state.containsKey("scope"))
            pendingScope=DescriptionScope.selected(state.getInt("scope"));
    }

    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        if(pendingScope!=null)state.putInt("scope",pendingScope.ordinal());
    }
    @Override protected void onStart(){
        super.onStart();
        AppDescriptionDownloadService.observe(renderDownload);
        renderDownload();
        if(AppDescriptionDownloadService.snapshot()==null)loadSavedCount();
    }
    @Override protected void onStop(){
        AppDescriptionDownloadService.unobserve(renderDownload);
        super.onStop();
    }

    private void loadSavedCount(){
        new Thread(()->{
            String text;
            try{text=AppDescriptions.get(this).count()+" descriptions saved on this phone.";}
            catch(RuntimeException failure){text="Couldn’t read saved descriptions.";}
            String result=text;
            runOnUiThread(()->{
                if(!isDestroyed()&&!isFinishing()&&!clearing&&AppDescriptionDownloadService.snapshot()==null)
                    status.setText(result);
            });
        },"EdgeSwitch description count").start();
    }

    private void renderDownload(){
        AppDescriptionDownloadService.Snapshot state=AppDescriptionDownloadService.snapshot();
        boolean busy=AppDescriptionDownloadService.busy();
        download.setEnabled(!busy&&!clearing);
        clear.setEnabled(!busy&&!clearing);
        report.setEnabled(!busy&&!clearing&&!AppDescriptionDownloadService.reportText(this).isEmpty());
        pause.setVisibility(busy?View.VISIBLE:View.GONE);
        stop.setVisibility(busy?View.VISIBLE:View.GONE);
        boolean stopping=state!=null&&state.phase==AppDescriptionDownloadService.Phase.STOPPING;
        pause.setEnabled(busy&&!stopping);
        stop.setEnabled(busy&&!stopping);
        pause.setText(state!=null&&state.phase==AppDescriptionDownloadService.Phase.PAUSED
                ?"Resume download":"Pause download");
        progress.setVisibility(state==null?View.GONE:View.VISIBLE);
        current.setVisibility(state==null?View.GONE:View.VISIBLE);
        counts.setVisibility(state==null?View.GONE:View.VISIBLE);
        if(state==null)return;
        progress.setIndeterminate(state.total<0);
        progress.setMax(Math.max(1,state.total));
        progress.setProgress(state.done);
        status.setText(state.progress());
        current.setText(state.scope.label+"\n"+state.step);
        counts.setText(state.counts);
    }

    private void chooseScope(){
        if(clearing||AppDescriptionDownloadService.busy()||SemanticRefreshService.busy())return;
        String[] labels=new String[DescriptionScope.values().length];
        for(DescriptionScope scope:DescriptionScope.values())labels[scope.ordinal()]=scope.label;
        int[] choice={DescriptionScope.BOTH.ordinal()};
        new AlertDialog.Builder(this).setTitle("Download descriptions for")
                .setSingleChoiceItems(labels,choice[0],(dialog,which)->choice[0]=which)
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Download",(dialog,which)->requestDownload(DescriptionScope.selected(choice[0])))
                .show();
    }

    private void requestDownload(DescriptionScope scope){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            pendingScope=scope;
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFICATION_PERMISSION);
            return;
        }
        startDownload(scope);
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code!=NOTIFICATION_PERMISSION||pendingScope==null)return;
        DescriptionScope scope=pendingScope;
        pendingScope=null;
        startDownload(scope);
    }
    private void startDownload(DescriptionScope scope){
        if(clearing||AppDescriptionDownloadService.busy()||SemanticRefreshService.busy())return;
        if(!AppDescriptionDownloadService.notificationsAllowed(this)){
            new AlertDialog.Builder(this).setTitle("Allow download notifications")
                    .setMessage("EdgeSwitch uses the download notification to show progress and let you pause or stop from outside the app.")
                    .setNegativeButton("Cancel",null)
                    .setPositiveButton("Notification settings",(dialog,which)->startActivity(
                            new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())))
                    .show();
            return;
        }
        try{AppDescriptionDownloadService.begin(this,scope);}
        catch(RuntimeException unavailable){status.setText("Android couldn’t start the download. Try again from Settings.");}
    }

    private void showReport(){
        DescriptionDownloadReport r=DescriptionDownloadReport.decode(AppDescriptionDownloadService.reportText(this));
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

    private void clearDescriptions(){
        if(clearing||AppDescriptionDownloadService.busy()||SemanticRefreshService.busy())return;
        clearing=true;
        renderDownload();
        new Thread(()->{
            boolean cleared;
            try{AppDescriptions.get(this).clear();
                new SemanticModels(this).index().delete();
                Ui.prefs(this).edit().putBoolean(SemanticModels.ENABLE,false)
                        .putLong(SemanticModels.CHANGED,System.currentTimeMillis()).apply();
                cleared=true;}
            catch(RuntimeException failure){cleared=false;}
            boolean success=cleared;
            runOnUiThread(()->{
                clearing=false;
                if(success)AppDescriptionDownloadService.resetSummary();
                if(isDestroyed()||isFinishing())return;
                renderDownload();
                status.setText(success?"Downloaded descriptions cleared.":"Could not clear saved descriptions.");
            });
        },"EdgeSwitch clear descriptions").start();
    }
}
