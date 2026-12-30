package za.co.edgeswitch.sidebar;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.widget.*;
import android.view.View;

/** A self-contained release screen; no browser, external updater or Shizuku required. */
public final class UpdateActivity extends Activity {
    private Ui.Palette colors;
    private LinearLayout body;
    private TextView status,transfer;
    private ProgressBar progress;
    private TextView check,download,pause,stop,install,close,allowAlerts;
    private Switch automatic;
    private ReleaseUpdater.Result release;
    private boolean checking,visible;
    private final Runnable observer=this::refresh;

    @Override protected void attachBaseContext(Context c){super.attachBaseContext(Ui.themedContext(c));}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);colors=new Ui.Palette(this);
        ScrollView scroll=new ScrollView(this);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Ui.dp(this,20),Ui.dp(this,24),Ui.dp(this,20),Ui.dp(this,24));body.setBackgroundColor(colors.bg);
        scroll.addView(body);setContentView(scroll);
        Ui.place(this,body,Ui.label(this,"EdgeSwitch updates",26,colors.text),8);
        status=Ui.label(this,"Checking installed version…",16,colors.text);Ui.place(this,body,status,10);
        transfer=Ui.label(this,"",15,colors.sub);Ui.place(this,body,transfer,8);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);Ui.place(this,body,progress,8);
        check=action("Check for updates",false,v->fetch());
        Switch alerts=new Switch(this);
        alerts.setText("Automatic update notifications");
        alerts.setTextColor(colors.text);alerts.setMinHeight(Ui.dp(this,48));
        alerts.setChecked(UpdateAlerts.enabled(this));
        Ui.place(this,body,alerts,8);
        Ui.place(this,body,Ui.label(this,"About once a day Android checks the official release metadata when connected. Downloaded updates are verified, and installation always requires your confirmation.",13,colors.sub),6);
        allowAlerts=action("Allow update notifications",false,v->allowAvailabilityNotifications());
        alerts.setOnCheckedChangeListener((v,on)->{
            if(!UpdateAlerts.setEnabled(this,on))Toast.makeText(this,"Android could not schedule the check yet. Reopen EdgeSwitch to retry.",Toast.LENGTH_LONG).show();
            if(on&&!UpdateAlerts.canNotify(this))allowAvailabilityNotifications();
            refresh();
        });
        automatic=new Switch(this);
        automatic.setText("Automatically download updates on Wi-Fi");
        automatic.setTextColor(colors.text);automatic.setMinHeight(Ui.dp(this,48));
        automatic.setChecked(UpdateAutoDownloadJob.enabled(this));Ui.place(this,body,automatic,8);
        automatic.setOnCheckedChangeListener((v,on)->{UpdateAutoDownloadJob.setEnabled(this,on);if(on)fetch();refresh();});
        Ui.place(this,body,Ui.label(this,"Downloads wait for an unmetered connection, sufficient battery and storage, and enabled notifications. You can pause or stop them at any time. Mobile data is only used if you explicitly tap Download or Resume.",13,colors.sub),6);
        UpdateAlerts.sync(this);
        download=action("Download update",true,v->{
            if(release==null||!release.downloadable())return;
            askNotifications();
            try{UpdateDownloadService.begin(this,release);}catch(RuntimeException e){status.setText("Android could not start the download. Please try again.");}
            refresh();
        });
        pause=action("Pause",false,v->{
            String phase=UpdateDownloadService.prefs(this).getString("phase","");
            try{UpdateDownloadService.command(this,UpdateDownloadService.DOWNLOADING.equals(phase)?UpdateDownloadService.PAUSE:UpdateDownloadService.RESUME);}catch(RuntimeException e){transfer.setText("Open EdgeSwitch to resume the update.");}
        });
        stop=action("Stop download",false,v->new android.app.AlertDialog.Builder(this).setTitle("Stop update download?")
            .setMessage("The partial update file will be removed. Your installed app and settings stay unchanged.")
            .setPositiveButton("Stop",(d,w)->{try{UpdateDownloadService.command(this,UpdateDownloadService.STOP);}catch(RuntimeException e){transfer.setText("Could not stop the download. Try again.");}}).setNegativeButton("Keep",null).show());
        install=action("Install update",true,v->{
            if(!getPackageManager().canRequestPackageInstalls()){
                new android.app.AlertDialog.Builder(this).setTitle("Allow EdgeSwitch to install its update")
                        .setMessage("Android requires you to allow installation from EdgeSwitch once. Return here and tap Install update. Your update will still need Android confirmation.")
                        .setPositiveButton("Open permission",(d,w)->UpdateInstaller.install(this)).setNegativeButton("Cancel",null).show();
            }else UpdateInstaller.install(this);
        });
        close=action("Close",false,v->finish());
        Ui.place(this,body,Ui.label(this,"Updates use GitHub's published checksum and the original EdgeSwitch signing certificate. Installation stays under Android's control. Nothing is installed without your confirmation.",13,colors.sub),7);
        UpdateDownloadService.cleanupInstalled(this);
        SharedPreferences p=UpdateDownloadService.prefs(this);
        if(UpdateDownloadService.INSTALLING.equals(p.getString("phase",""))){
            int session=p.getInt("session",-1);
            if(session<0||getPackageManager().getPackageInstaller().getSessionInfo(session)==null){
                p.edit().remove("session").putString("phase",UpdateDownloadService.READY)
                        .putString("message","Installation was interrupted. Tap Install update to try again.").commit();
            }
        }
        refresh();fetch();
    }
    private TextView action(String label,boolean primary,View.OnClickListener listener){
        TextView v=Ui.action(this,label,primary,colors);v.setOnClickListener(listener);Ui.place(this,body,v,8);return v;
    }
    private void allowAvailabilityNotifications(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            if(!UpdateAlerts.prefs(this).getBoolean("permission_asked",false)
                    ||shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)){
                UpdateAlerts.prefs(this).edit().putBoolean("permission_asked",true).apply();
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},125);return;
            }
            try{startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()));}
            catch(RuntimeException ignored){}
            return;
        }
        if(!UpdateAlerts.canNotify(this)){
            try{startActivity(new Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName())
                    .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID,UpdateAlerts.CHANNEL));}
            catch(RuntimeException ignored){}
        }
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request==125){UpdateAlerts.sync(this);refresh();}
    }
    private void askNotifications(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},124);
    }
    private void fetch(){
        if(checking)return;checking=true;status.setText("Checking GitHub for the latest public release…");refresh();
        new Thread(()->{
            ReleaseUpdater.Result r=null;String message;
            try{r=ReleaseUpdater.fetch(ReleaseUpdater.installed(this));message=r.message;}
            catch(Exception e){message="Couldn't check GitHub. Check your connection and retry.";}
            final ReleaseUpdater.Result result=r;final String msg=message;
            runOnUiThread(()->{if(isDestroyed())return;checking=false;release=result;
                status.setText(msg+(result!=null&&result.page!=null&&!result.downloadable()?"\nA verified checksum is required before downloading.":""));
                if(result!=null)UpdateAutoDownloadJob.offer(this,result);refresh();});
        },"EdgeSwitch release check").start();
    }
    @Override protected void onStart(){super.onStart();visible=true;UpdateDownloadService.observe(observer);refresh();}
    @Override protected void onResume(){super.onResume();visible=true;refresh();}
    @Override protected void onStop(){visible=false;UpdateDownloadService.unobserve(observer);super.onStop();}
    private static void display(View v,boolean show){v.setVisibility(show?View.VISIBLE:View.GONE);}
    private void refresh(){
        if(body==null||isDestroyed())return;
        SharedPreferences p=UpdateDownloadService.prefs(this);
        String phase=p.getString("phase",""),tag=p.getString("tag","");
        if(!UpdateDownloadService.active()&&!p.getBoolean("automatic",false)&&(UpdateDownloadService.DOWNLOADING.equals(phase)||UpdateDownloadService.VERIFYING.equals(phase))){
            phase=UpdateDownloadService.PAUSED;p.edit().putString("phase",phase).putString("message","Interrupted. Tap Resume to continue.").apply();
        }
        boolean exists=!tag.isEmpty(),running=UpdateDownloadService.DOWNLOADING.equals(phase),
                verifying=UpdateDownloadService.VERIFYING.equals(phase),ready=UpdateDownloadService.READY.equals(phase),
                installing=UpdateDownloadService.INSTALLING.equals(phase),stopping=UpdateDownloadService.STOPPING.equals(phase);
        long total=p.getLong("size",0),done=ready||installing?total:UpdateDownloadService.partial(this).length();
        int percent=total>0?(int)Math.min(100,done*100/total):0;
        progress.setIndeterminate(verifying||installing);if(!verifying&&!installing)progress.setProgress(percent);
        transfer.setText(exists?"Version "+ReleasePolicy.displayVersion(tag)+" · "+phase+"\n"+percent+"% · "+
                String.format(java.util.Locale.getDefault(),"%.1f / %.1f MB",done/1048576.0,total/1048576.0)+"\n"+p.getString("message",""):"");
        if(allowAlerts!=null)display(allowAlerts,UpdateAlerts.enabled(this)&&!UpdateAlerts.canNotify(this));
        if(automatic!=null){automatic.setEnabled(UpdateAlerts.enabled(this));}
        display(progress,exists);display(transfer,exists);display(check,!checking&&!running&&!verifying&&!installing);
        display(download,!exists&&release!=null&&release.downloadable());
        display(pause,exists&&!ready&&!verifying&&!installing&&!stopping);
        pause.setText(running?"Pause":"Resume");
        display(stop,exists&&!installing&&!stopping);display(install,ready);
        if(visible&&installing){
            Intent next=UpdateInstallReceiver.takeConfirmation();
            if(next!=null)try{startActivity(next);}catch(RuntimeException unavailable){transfer.setText("Tap the confirmation notification to install.");}
        }
    }
}
