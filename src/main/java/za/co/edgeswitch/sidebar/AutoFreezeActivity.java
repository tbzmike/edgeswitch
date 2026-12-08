package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;
import java.util.*;

public final class AutoFreezeActivity extends Activity {
    private static final String LOCK="lock_freezer_entry", GRANT="freezer_entry_grant";
    private static String temporaryEntry;
    private boolean busy,unlocked;
    private final FreezerDeviceAuth auth=new FreezerDeviceAuth(this);
    static boolean entryLocked(Context c){return AutoFreeze.prefs(c).getBoolean(LOCK,false);}
    static boolean consumeEntry(Context c,Intent intent){
        if(!entryLocked(c))return true;
        String offered=intent==null?null:intent.getStringExtra(GRANT);
        if(offered==null||!offered.equals(temporaryEntry))return false;
        temporaryEntry=null;
        return true;
    }
    private void openApps(){
        Intent intent=new Intent(this,FreezeAppsActivity.class);
        if(entryLocked(this)){
            if(!unlocked)return;
            temporaryEntry=UUID.randomUUID().toString();
            intent.putExtra(GRANT,temporaryEntry);
        }
        startActivity(intent);
    }
    private void unlock(){
        auth.start("Unlock Freezer",ok->{if(ok){unlocked=true;draw();}});
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        auth.result(request,result);
    }
    @Override protected void onDestroy(){auth.destroy();super.onDestroy();}
    private TextView delayText;
    @Override protected void onCreate(Bundle state){super.onCreate(state);draw();}
    @Override protected void onResume(){super.onResume();if(!busy)draw();}
    private void draw(){
        Ui.Palette colors=new Ui.Palette(this);
        ScrollView scrolling=new ScrollView(this);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,18);
        body.setPadding(pad,pad,pad,pad);
        body.setBackgroundColor(colors.surface);
        if(android.os.Build.VERSION.SDK_INT>=30) scrolling.setOnApplyWindowInsetsListener((view,insets)->{
            android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars()
                    |android.view.WindowInsets.Type.displayCutout());
            body.setPadding(pad+bars.left,pad+bars.top,pad+bars.right,pad+bars.bottom);
            return insets;
        });
        scrolling.addView(body);
        setContentView(scrolling);
        if(entryLocked(this)&&!unlocked){
            Ui.place(this,body,Ui.label(this,"Freezer locked",26,colors.text),4);
            Ui.place(this,body,Ui.label(this,"Use your phone’s screen lock to open Freezer.",14,colors.sub),8);
            TextView unlock=Ui.action(this,"Unlock Freezer",true,colors);
            unlock.setOnClickListener(v->unlock());Ui.place(this,body,unlock,8);
            return;
        }
        Ui.place(this,body,Ui.label(this,"Auto Freeze",26,colors.text),4);
        Ui.place(this,body,Ui.label(this,
                "Freeze only the apps you choose, after the screen has been off for the selected delay. Requires root and the EdgeSwitch sidebar. It stops when the screen wakes. Android may delay the run to save battery.",14,colors.sub),8);
        Ui.place(this,body,Ui.label(this,
                "Frozen apps won’t receive notifications or run background work until enabled. Keep messaging, banking and sign-in apps out of this list if you rely on them.",14,colors.sub),8);
        TextView access=Ui.action(this,AutoFreeze.usageGranted(this)?"Usage Access granted":"Allow Usage Access",false,colors);
        access.setOnClickListener(v->{try{startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));}catch(RuntimeException ignored){toast("Open Usage Access in Android Settings.");}});
        Ui.place(this,body,access,8);
        TextView manager=Ui.action(this,"Manage user and system apps",false,colors);
        manager.setOnClickListener(v->openApps());
        Ui.place(this,body,manager,8);
        final boolean locked=entryLocked(this);
        TextView protect=Ui.action(this,locked?"Lock Freezer on entry: On":"Lock Freezer on entry: Off",false,colors);
        protect.setOnClickListener(v->auth.start(locked?"Turn off Freezer lock":"Turn on Freezer lock",ok->{
            if(ok){
                AutoFreeze.prefs(this).edit().putBoolean(LOCK,!locked).apply();
                unlocked=true;draw();
            }
        }));
        Ui.place(this,body,protect,8);
        TextView apps=Ui.action(this,"Choose apps to freeze ("+AutoFreeze.selected(this).size()+")",false,colors);
        apps.setOnClickListener(v->chooseApps());
        Ui.place(this,body,apps,8);
        int selected=AutoFreeze.prefs(this).getInt(AutoFreeze.DELAY,0);
        delayText=Ui.action(this,"Screen-off delay: "+label(selected),true,colors);
        delayText.setOnClickListener(v->delay());
        Ui.place(this,body,delayText,8);
        TextView exceptions=Ui.label(this,"Except for",16,colors.text);
        Ui.emphasize(exceptions);Ui.place(this,body,exceptions,12);
        exception(body,colors,"Charging",AutoFreeze.CHARGE,true);
        exception(body,colors,"Apps with notifications",AutoFreeze.KEEP_NOTIFICATIONS,false);
        exception(body,colors,"Apps on foreground",AutoFreeze.KEEP_FOREGROUND,true);
        Ui.place(this,body,Ui.label(this,
                "Notification exceptions use one active-notification check at freeze time. Foreground exceptions need Usage Access. If Live Recents is on, they also keep live apps in Recents.",
                13,colors.sub),4);
        Ui.place(this,body,Ui.label(this,AutoFreeze.prefs(this).getString(AutoFreeze.LAST,"No Auto Freeze run yet."),14,colors.sub),8);
        Ui.place(this,body,Ui.label(this,"To thaw a frozen app, tap it in EdgeSwitch’s Disabled tab. Turning Auto Freeze off cancels future runs but does not thaw apps already frozen.",14,colors.sub),10);
        TextView back=Ui.action(this,"Back",false,colors);back.setOnClickListener(v->finish());Ui.place(this,body,back,8);
    }
    private void exception(LinearLayout body,Ui.Palette colors,String title,String key,boolean fallback){
        Switch option=new Switch(this);
        option.setText(title);
        option.setTextColor(colors.text);
        option.setMinHeight(Ui.dp(this,48));
        option.setChecked(AutoFreeze.prefs(this).getBoolean(key,fallback));
        option.setOnCheckedChangeListener((v,on)->{
            AutoFreeze.prefs(this).edit().putBoolean(key,on).apply();
            if(on&&AutoFreeze.KEEP_FOREGROUND.equals(key)&&!AutoFreeze.usageGranted(this))
                toast("Allow Usage Access to keep foreground apps unfrozen.");
        });
        Ui.place(this,body,option,4);
    }
    private static String label(int delay){
        for(int i=0;i<AutoFreezePolicy.MINUTES.length;i++)if(AutoFreezePolicy.MINUTES[i]==delay)return AutoFreezePolicy.LABELS[i];
        return "Off";
    }
    private void chooseApps(){
        if(busy)return;
        busy=true;
        new Thread(()->{
            PackageManager pm=getPackageManager();
            List<ApplicationInfo> apps=new ArrayList<>();
            try {
                for(ApplicationInfo app:pm.getInstalledApplications(AppLaunch.MATCH_INACTIVE))
                    if(!isDestroyed()&&AutoFreeze.eligible(this,app))apps.add(app);
                apps.sort(Comparator.comparing(a->a.loadLabel(pm).toString(),String.CASE_INSENSITIVE_ORDER));
            } catch(RuntimeException ignored){}
            List<String> labels=new ArrayList<>();
            List<String> ids=new ArrayList<>();
            Set<String> checkedIds=AutoFreeze.selected(this);
            for(ApplicationInfo app:apps){labels.add(app.loadLabel(pm)+"\n"+app.packageName);ids.add(app.packageName);}
            runOnUiThread(()->{
                busy=false;
                if(isFinishing()||isDestroyed())return;
                if(ids.isEmpty()){toast("No eligible apps found.");return;}
                boolean[] checked=new boolean[ids.size()];
                for(int i=0;i<checked.length;i++)checked[i]=checkedIds.contains(ids.get(i));
                new AlertDialog.Builder(this).setTitle("Apps to freeze (up to "+AutoFreeze.LIMIT+")")
                        .setMultiChoiceItems(labels.toArray(new String[0]),checked,(d,i,on)->checked[i]=on)
                        .setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
                            Set<String> chosen=new HashSet<>();
                            for(int i=0;i<checked.length;i++)if(checked[i])chosen.add(ids.get(i));
                            if(!AutoFreeze.save(this,chosen)){toast("Choose up to "+AutoFreeze.LIMIT+" apps.");return;}
                            draw();
                        }).show();
            });
        },"EdgeSwitch freeze app picker").start();
    }
    private void delay(){
        if(busy)return;
        String[] rows=new String[AutoFreezePolicy.LABELS.length+1];
        rows[0]="Off";
        System.arraycopy(AutoFreezePolicy.LABELS,0,rows,1,rows.length-1);
        int value=AutoFreeze.prefs(this).getInt(AutoFreeze.DELAY,0),selected=0;
        for(int i=0;i<AutoFreezePolicy.MINUTES.length;i++)if(AutoFreezePolicy.MINUTES[i]==value)selected=i+1;
        new AlertDialog.Builder(this).setTitle("Screen-off delay").setSingleChoiceItems(rows,selected,(d,which)->{
            d.dismiss();
            if(which==0){commitDelay(0);return;}
            if(AutoFreeze.selected(this).isEmpty()){toast("Choose apps before enabling Auto Freeze.");return;}
            if(AutoFreeze.prefs(this).getBoolean(AutoFreeze.KEEP_FOREGROUND,true)&&!AutoFreeze.usageGranted(this)){toast("Allow Usage Access to protect foreground apps.");return;}
            int minutes=AutoFreezePolicy.MINUTES[which-1];
            new AlertDialog.Builder(this).setTitle("Enable Auto Freeze?")
                    .setMessage("Allow EdgeSwitch to use root to disable only your chosen apps after "+label(minutes)+" with the screen off.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Allow",(confirm,w)->verifyRoot(minutes)).show();
        }).setNegativeButton("Cancel",null).show();
    }
    private void verifyRoot(int minutes){
        busy=true;
        delayText.setEnabled(false);
        new Thread(()->{
            boolean ok=AutoFreeze.probeRoot();
            runOnUiThread(()->{
                busy=false;
                if(isFinishing()||isDestroyed())return;
                if(ok)commitDelay(minutes);
                else {draw();toast("Root not granted. Check your root manager and try again.");}
            });
        },"EdgeSwitch freeze root check").start();
    }
    private void commitDelay(int value){
        AutoFreeze.cancel(this);
        AutoFreeze.prefs(this).edit().putInt(AutoFreeze.DELAY,value).apply();
        draw();
    }
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
}
