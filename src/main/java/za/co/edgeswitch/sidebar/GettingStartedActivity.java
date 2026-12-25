package za.co.edgeswitch.sidebar;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** First-run help and a reusable, permission-by-permission settings page. */
public final class GettingStartedActivity extends Activity {
    private static final int POST=772;
    private Ui.Palette colors;
    private LinearLayout body;
    private TextView overlay,usage,notification,summary,finish;
    private CheckBox skipTips;
    private boolean first;
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        first=getIntent().getBooleanExtra("first",false);
        colors=new Ui.Palette(this);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(colors.bg);
        body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int gutter=Ui.dp(this,20);
        body.setPadding(gutter,gutter,gutter,gutter);
        if(Build.VERSION.SDK_INT>=30)scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            body.setPadding(gutter+safe.left,gutter+safe.top,gutter+safe.right,gutter+safe.bottom);
            return insets;
        });else scroll.setFitsSystemWindows(true);
        scroll.addView(body);
        heading(first?"Welcome to EdgeSwitch":"Getting started",29);
        info("One small handle to open your apps and search your phone.");
        heading("Start with the sidebar",20);
        info("Display over other apps lets EdgeSwitch show the handle. You can use Settings without it.");
        overlay=button("",true,()->openAndroid(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,true));
        skipTips=new CheckBox(this);
        skipTips.setText("Skip all tutorials");
        skipTips.setTextColor(colors.text);
        skipTips.setMinHeight(Ui.dp(this,48));
        skipTips.setChecked(state!=null?state.getBoolean("skipTips"):
                !GettingStarted.store(this).getBoolean(GettingStarted.TIPS,first));
        skipTips.setOnCheckedChangeListener((v,checked)->saveTips());
        Ui.place(this,body,skipTips,8);
        info("Tutorials are short inline tips. No pop-ups or reminders.");
        summary=info("");
        finish=button("",true,this::complete);
        if(first)button("Skip setup for now",false,this::exitWithoutStarting);

        button("Help & tutorials",false,()->startActivity(new Intent(this,FeatureHelpActivity.class)));

        heading("Optional: unlock more features",20);
        info("Set up only what you want. You can come back here anytime.");
        info("Usage Access adds Android app activity and session durations to Recents.");
        usage=button("",false,()->openAndroid(Settings.ACTION_USAGE_ACCESS_SETTINGS,false));
        if(Build.VERSION.SDK_INT>=33){
            info("Sidebar notifications let Android show that EdgeSwitch is running. This does not let EdgeSwitch read notifications.");
            notification=button("",false,this::askNotification);
        }
        info("To capture new notifications, open Live notification capture and choose whether to grant Notification Access. It can include message previews.");
        button("Live notification capture settings",false,()->startActivity(new Intent(this,LiveArchiveSettingsActivity.class)));
        info("The built-in EdgeSwitch Engine, external Shizuku and root are optional. Use Device setup for frozen apps and Live Recents. Semantic search needs none of these.");
        button("Shizuku and device features",false,()->startActivity(new Intent(this,DeviceSetupActivity.class)));
        setContentView(scroll);
        scroll.requestApplyInsets();
    }
    private void heading(String value,int size){
        TextView t=Ui.label(this,value,size,colors.text);
        t.setAccessibilityHeading(true);Ui.emphasize(t);Ui.place(this,body,t,size>20?0:18);
    }
    private TextView info(String value){
        TextView t=Ui.label(this,value,14,colors.sub);Ui.place(this,body,t,6);return t;
    }
    private TextView button(String value,boolean primary,Runnable action){
        TextView t=Ui.action(this,value,primary,colors);
        t.setOnClickListener(v->action.run());Ui.place(this,body,t,7);return t;
    }
    @Override protected void onResume(){super.onResume();refresh();}
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putBoolean("skipTips",skipTips.isChecked());
    }
    private void refresh(){
        boolean allowed=Settings.canDrawOverlays(this);
        overlay.setText(allowed?"Display over apps: allowed":"Allow display over other apps");
        overlay.setEnabled(!allowed);
        boolean recent=AndroidUsageSnapshot.allowed(this);
        usage.setText(recent?"Usage Access: allowed":"Allow Usage Access");
        usage.setEnabled(!recent);
        if(notification!=null){
            boolean granted=checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;
            notification.setText(granted?"Sidebar notifications: allowed":"Allow sidebar notifications");
            notification.setEnabled(!granted);
        }
        summary.setText(!allowed?"Without display over other apps, the handle and floating panel won’t appear. You can enable it later in Settings."
                :"You’re ready to start. Optional permissions below can wait.");
        finish.setVisibility(first&&!allowed?View.GONE:View.VISIBLE);
        finish.setText(!allowed?"Continue without sidebar":SidebarService.running?"Done":"Start sidebar");
    }
    private void openAndroid(String action,boolean targetPackage){
        try{
            Intent destination=new Intent(action);
            if(targetPackage)destination.setData(Uri.fromParts("package",getPackageName(),null));
            if(destination.resolveActivity(getPackageManager())==null)destination.setData(null);
            startActivity(destination);
        }catch(RuntimeException unavailable){note("Open Android Settings to change this permission.");}
    }
    private void askNotification(){
        if(Build.VERSION.SDK_INT<33)return;
        if(!shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
                &&GettingStarted.store(this).getBoolean("post_requested",false)){
            try{startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}
            catch(RuntimeException unavailable){note("Open Android Settings to change notifications.");}
        }else{
            GettingStarted.store(this).edit().putBoolean("post_requested",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},POST);
        }
    }
    @Override public void onRequestPermissionsResult(int request,String[] names,int[] results){
        super.onRequestPermissionsResult(request,names,results);if(request==POST)refresh();
    }
    private void saveTips(){GettingStarted.store(this).edit().putBoolean(GettingStarted.TIPS,!skipTips.isChecked()).apply();}
    private void leave(){
        saveTips();
        GettingStarted.store(this).edit().putBoolean(GettingStarted.SEEN,true).apply();
        finish();
    }
    private void complete(){
        if(!Settings.canDrawOverlays(this)){exitWithoutStarting();return;}
        if(!SidebarService.running){
            try{startForegroundService(new Intent(this,SidebarService.class));}
            catch(RuntimeException unavailable){note("Android couldn’t start the sidebar. Try again from Settings.");return;}
        }
        leave();
    }
    private void exitWithoutStarting(){
        if(!first||Settings.canDrawOverlays(this)){leave();return;}
        new AlertDialog.Builder(this).setTitle("Continue without the sidebar?")
                .setMessage("The handle and floating panel won’t appear without display over other apps. Open Getting started in EdgeSwitch Settings whenever you’re ready.")
                .setNegativeButton("Keep setting up",null)
                .setPositiveButton("Continue without sidebar",(d,w)->leave()).show();
    }
    @Override public void onBackPressed(){exitWithoutStarting();}
    private void note(String text){Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
}
