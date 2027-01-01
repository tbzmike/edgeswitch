package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Tile and widget only open this screen. Native authentication protects every private action. */
public final class AppLockControlsActivity extends Activity {
    private final FreezerDeviceAuth auth=new FreezerDeviceAuth(this,true);
    private LinearLayout body;
    private Ui.Palette colors;
    private boolean authenticated;
    static Intent intent(Context c){return new Intent(c,AppLockControlsActivity.class);}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        draw();
    }
    @Override protected void onResume(){
        super.onResume();
        if(authenticated&&!auth.ready())authenticated=false;
        draw();
    }
    @Override protected void onStop(){
        if(auth!=null)auth.cancelCustom();
        // No authorization survives leaving the controls screen or a screen-off cycle.
        if(authenticated){authenticated=false;draw();}
        super.onStop();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);auth.result(request,result);
    }
    @Override protected void onDestroy(){authenticated=false;auth.destroy();super.onDestroy();}
    private void draw(){
        if(isFinishing()||isDestroyed())return;
        colors=new Ui.Palette(this);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(colors.bg);
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,20);body.setPadding(pad,pad,pad,pad);body.setBackgroundColor(colors.bg);
        if(Build.VERSION.SDK_INT>=30)scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets safe=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());
            body.setPadding(pad+safe.left,pad+safe.top,pad+safe.right,pad+safe.bottom);return insets;
        });else scroll.setFitsSystemWindows(true);
        scroll.addView(body);setContentView(scroll);
        title("App Lock controls");
        if(!authenticated){
            info(AppLockPassword.configured(this)?"Enter your separate App Lock password to manage protection.":"Confirm your phone’s fingerprint, supported face recognition, PIN, pattern or password to manage protection.");
            button("Authenticate",true,()->verify("Open App Lock controls",()->{authenticated=true;draw();}));
            button("Close",false,this::finish);return;
        }
        boolean suspended=AppLockControls.suspended(this);
        int group=AppLockControls.groupCount(this);
        String status=group>0?group+" selected apps unlocked · up to "+AppLockControls.remainingMinutes(this)+" min remaining":suspended?"Temporarily suspended · up to "+AppLockControls.remainingMinutes(this)+" min remaining":AppLockControls.protectionAvailable()?"Protection detector available":"Protection detector unavailable or no active rules";
        section("Protection");info(status);
        info("Suspension ends when the timer expires, screen turns off, process stops or protection is turned off. It does not switch App Lock off.");
        if(suspended||group>0)button("Resume protection now",true,()->verify("Resume App Lock",()->{AppLockControls.clearSuspension();authenticated=true;draw();}));
        if(!suspended&&group==0&&AppLockControls.protectionAvailable()){
            button("Unlock selected apps together",true,this::chooseGroup);
            button("Suspend for 5 minutes",true,()->suspend(5));
            button("Suspend for 15 minutes",false,()->suspend(15));
            button("Suspend for 30 minutes",false,()->suspend(30));
        }
        button("Refresh status",false,this::draw);
        section("Quick controls");
        button("Add secure home screen widget",false,()->verify("Add App Lock widget",this::pinWidget));
        info("Add the App Lock tile using Android’s Quick Settings editor. The widget and tile only open this authenticated screen.");
        section("Protection diagnostics");
        KeyguardManager kg=getSystemService(KeyguardManager.class);
        info(kg!=null&&kg.isDeviceSecure()?"Device credential available":"No device credential detected");
        info("Detector connections and feature support depend on Android permissions and ROM. Revoked accessibility, force-stop, uninstall, or unavailable biometric methods can invalidate protection. This screen does not prove other apps’ internal previews are protected.");
        button("Open Accessibility settings",false,()->{
            try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}catch(RuntimeException e){toast("Open Android Accessibility settings manually.");}
        });
        section("Security history");
        info("Only the package ID, time and auth outcome are stored locally (latest 100). No screen names, chat content or credentials. History is not a full forensic audit.");
        java.util.List<AppLockControls.Event> rows=AppLockControls.history(this);
        if(rows.isEmpty())info("No recorded outcomes");
        for(AppLockControls.Event e:rows){
            String action=e.outcome.equals("success")?"Authentication accepted":e.outcome.equals("cancel")?"Authentication cancelled":e.outcome.equals("unavailable")?"Authentication unavailable":e.outcome.equals("failed")?"Authentication unsuccessful":e.outcome.equals("suspended")?"Temporary suspension started":"Protection resumed";
            info(DateFormat.getDateFormat(this).format(new java.util.Date(e.time))+" "+DateFormat.getTimeFormat(this).format(new java.util.Date(e.time))+" · "+action+"\n"+e.pkg);
        }
        button("Clear security history",false,()->new AlertDialog.Builder(this).setTitle("Clear all recorded outcomes?")
            .setMessage("This does not modify protection rules.").setNegativeButton("Cancel",null)
            .setPositiveButton("Clear",(d,w)->verify("Clear App Lock security history",()->{
                AppLockControls.clearHistory(this);authenticated=true;draw();
            })).show());
        button("Close",false,this::finish);
    }
    private void verify(String title,Runnable action){
        if(!auth.pending())auth.start(title,ok->{if(ok&&auth.ready()&&!isFinishing()&&!isDestroyed())action.run();});
    }
    private void chooseGroup(){
        java.util.Set<String> valid=AppLockConfig.validApps(this,AppLockConfig.excluded(this));
        java.util.ArrayList<String> packages=new java.util.ArrayList<>(valid);java.util.Collections.sort(packages);
        if(packages.isEmpty()){toast("Choose whole-app protection rules first.");return;}
        String[] names=new String[packages.size()];for(int i=0;i<names.length;i++){
            String pkg=packages.get(i);String title=pkg;
            try{title=getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg,0)).toString();}catch(Exception ignored){}
            names[i]=title+" · "+pkg;
        }
        boolean[] checked=new boolean[names.length];
        new AlertDialog.Builder(this).setTitle("Unlock selected protected apps")
            .setMultiChoiceItems(names,checked,(d,which,value)->checked[which]=value)
            .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->{
                java.util.Set<String> chosen=new java.util.HashSet<>();for(int i=0;i<checked.length;i++)if(checked[i])chosen.add(packages.get(i));
                if(chosen.isEmpty()){toast("No apps selected.");return;}
                new AlertDialog.Builder(this).setTitle("Re-lock selected apps after")
                    .setMessage("Only the selected whole-app rules are temporarily unlocked. All other protection stays active. Screen off always re-locks.")
                    .setItems(new String[]{"5 minutes","15 minutes","30 minutes"},(a,which)->{
                        int minutes=new int[]{5,15,30}[which];
                        verify("Unlock "+chosen.size()+" selected apps",()->{
                            boolean ok=AppLockControls.unlockGroup(this,minutes,chosen);
                            if(!ok)toast("Selected apps no longer eligible; nothing unlocked.");
                            authenticated=true;draw();
                        });
                    }).setNegativeButton("Cancel",null).show();
            }).show();
    }
    private void suspend(int minutes){
        verify("Suspend App Lock for "+minutes+" minutes",()->{
            if(!AppLockControls.suspend(this,minutes))toast("Suspension unavailable. Protection was not disabled.");
            authenticated=true;draw();
        });
    }
    private void pinWidget(){
        AppWidgetManager manager=AppWidgetManager.getInstance(this);
        try{
            if(manager!=null&&manager.isRequestPinAppWidgetSupported()){
                manager.requestPinAppWidget(new ComponentName(this,AppLockWidget.class),null,null);
            }else toast("Add App Lock controls from your home screen widget picker.");
        }catch(RuntimeException e){toast("Add App Lock controls from your home screen widget picker.");}
    }
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_SHORT).show();}
    private void title(String value){TextView t=Ui.label(this,value,26,colors.text);Ui.emphasize(t);Ui.place(this,body,t,8);}
    private void section(String value){TextView t=Ui.label(this,value,18,colors.text);Ui.emphasize(t);Ui.place(this,body,t,14);}
    private void info(String value){Ui.place(this,body,Ui.label(this,value,14,colors.sub),6);}
    private void button(String value,boolean primary,Runnable action){TextView b=Ui.action(this,value,primary,colors);b.setOnClickListener(v->action.run());Ui.place(this,body,b,8);}
}