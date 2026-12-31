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
import rikka.shizuku.Shizuku;

public final class AutoFreezeActivity extends Activity {
    private static final String LOCK="lock_freezer_entry", GRANT="freezer_entry_grant";
    private static String temporaryEntry;
    private static final int REQUEST_SHIZUKU=684;
    private boolean busy,unlocked,requestingShizuku;
    private FreezerBulkAction shortcut;
    private final Shizuku.OnRequestPermissionResultListener permission=(request,result)->{
        if(request!=REQUEST_SHIZUKU)return;
        runOnUiThread(()->{
            if(!requestingShizuku||isFinishing()||isDestroyed())return;
            requestingShizuku=false;
            if(result==PackageManager.PERMISSION_GRANTED)draw();
            else toast("Shizuku access wasn’t granted.");
        });
    };
    private final FreezerDeviceAuth auth=new FreezerDeviceAuth(this);
    static boolean entryLocked(Context c){return AutoFreeze.prefs(c).getBoolean(LOCK,false);}
    static boolean consumeEntry(Context c,Intent intent){
        if(!entryLocked(c))return true;
        String offered=intent==null?null:intent.getStringExtra(GRANT);
        if(offered==null||!offered.equals(temporaryEntry))return false;
        temporaryEntry=null;
        return true;
    }
    static Intent bulkIntent(Context c,FreezerBulkAction action){
        return new Intent(c,AutoFreezeActivity.class).setAction(action.action());
    }
    private void openApps(){
        Intent intent=new Intent(this,FreezeAppsActivity.class);
        if(shortcut!=null)intent.setAction(shortcut.action());
        if(entryLocked(this)){
            if(!unlocked)return;
            temporaryEntry=UUID.randomUUID().toString();
            intent.putExtra(GRANT,temporaryEntry);
        }
        startActivity(intent);
        if(shortcut!=null)finish();
    }
    private void unlock(){
        auth.start("Unlock Freezer",ok->{if(ok){unlocked=true;if(shortcut!=null)openApps();else draw();}});
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        auth.result(request,result);
    }
    @Override protected void onDestroy(){Shizuku.removeRequestPermissionResultListener(permission);auth.destroy();AutoFreeze.prefs(this).unregisterOnSharedPreferenceChangeListener(selectionListener);super.onDestroy();}
    private TextView delayText,appsCount;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener selectionListener=(p,key)->{
        if(AutoFreeze.APPS.equals(key)&&appsCount!=null&&!isFinishing()&&!isDestroyed())
            appsCount.setText("Choose user apps to freeze ("+AutoFreeze.selected(this).size()+")");
    };
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        AccessibilityKeepAlive.verify(this); // cold Quick Freezer entry, before review or confirmation
        NewAppEnrollment.sync(this);
        AutoFreeze.prefs(this).registerOnSharedPreferenceChangeListener(selectionListener);
        shortcut=FreezerBulkAction.fromAction(getIntent().getAction());
        Shizuku.addRequestPermissionResultListener(permission);
        if(shortcut!=null&&!entryLocked(this)){openApps();return;}
        draw();
    }
    @Override protected void onResume(){super.onResume();if(!busy&&!isFinishing())draw();}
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
        TextView controls=Ui.action(this,"Freeze controls",false,colors);
        controls.setOnClickListener(v->FreezeControls.show(this));
        Ui.place(this,body,controls,8);
        Ui.place(this,body,Ui.label(this,
                "Freeze checked user and eligible system apps after the screen has been off for the selected delay. Uses the selected provider and requires the EdgeSwitch sidebar. It stops when the screen wakes. Android may delay the run to save battery.",14,colors.sub),8);
        Ui.place(this,body,Ui.label(this,
                "Frozen apps won’t receive notifications or run background work until enabled. Keep messaging, banking and sign-in apps out of this list if you rely on them.",14,colors.sub),8);
        TextView access=Ui.action(this,AutoFreeze.usageGranted(this)?"Usage Access granted":"Allow Usage Access",false,colors);
        access.setOnClickListener(v->{try{startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));}catch(RuntimeException ignored){toast("Open Usage Access in Android Settings.");}});
        Ui.place(this,body,access,8);
        TextView shizuku=Ui.action(this,ShizukuEnable.allowed()?"Shizuku access granted":"Set up Shizuku for Freezer",false,colors);
        shizuku.setOnClickListener(v->requestShizuku());
        Ui.place(this,body,shizuku,8);
        if(EmbeddedEngineEntry.included()){
            TextView recovery=Ui.action(this,"Built-in engine recovery",false,colors);
            recovery.setOnClickListener(v->EmbeddedEngineEntry.recovery(this));
            Ui.place(this,body,recovery,8);
            Ui.place(this,body,Ui.label(this,"Enable watchdog and resume after reboot for the built-in engine. Wireless debugging may still need Android network authorization. Freezer will not disable Shizuku or its Wi-Fi connection.",13,colors.sub),6);
        }
        TextView provider=Ui.action(this,"Freeze provider: "+providerLabel(AutoFreeze.provider(this)),false,colors);
        provider.setOnClickListener(v->chooseProvider());
        Ui.place(this,body,provider,8);
        TextView dhizuku=Ui.action(this,"Dhizuku freezer",false,colors);
        dhizuku.setOnClickListener(v->startActivity(new Intent(this,DhizukuFreezerActivity.class)));
        Ui.place(this,body,dhizuku,8);
        boolean rootAllowed=AutoFreeze.rootFallback(this);
        TextView root=Ui.action(this,rootAllowed?"Optional root fallback: On":"Optional root fallback: Off",false,colors);
        root.setOnClickListener(v->{
            if(busy)return;
            if(rootAllowed){
                AutoFreeze.prefs(this).edit().putBoolean(AutoFreeze.ROOT_FALLBACK,false).apply();
                draw();
            }else new AlertDialog.Builder(this).setTitle("Allow optional root fallback?")
                    .setMessage("Freezer tries Shizuku first. Use root only if Shizuku can’t complete the operation.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Allow root",(d,w)->verifyRoot()).show();
        });
        Ui.place(this,body,root,8);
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
        TextView apps=Ui.action(this,"Choose user apps to freeze ("+AutoFreeze.selected(this).size()+")",false,colors);
        apps.setOnClickListener(v->chooseApps());
        Ui.place(this,body,apps,8);
        appsCount=apps;
        newAppEnrollment(body,colors);
        TextView keepAlive=Ui.action(this,"Accessibility Keep Alive",false,colors);
        keepAlive.setOnClickListener(v->startActivity(new android.content.Intent(this,AccessibilityKeepAliveActivity.class)));
        Ui.place(this,body,keepAlive,8);
        int selected=AutoFreeze.prefs(this).getInt(AutoFreeze.DELAY,0);
        delayText=Ui.action(this,"Screen-off delay: "+label(selected),true,colors);
        delayText.setOnClickListener(v->delay());
        Ui.place(this,body,delayText,8);
        googleMaintenance(body,colors);
        TextView exceptions=Ui.label(this,"Except for",16,colors.text);
        Ui.emphasize(exceptions);Ui.place(this,body,exceptions,12);
        exception(body,colors,"Charging",AutoFreeze.CHARGE,true);
        exception(body,colors,"Apps with notifications",AutoFreeze.KEEP_NOTIFICATIONS,false);
        exception(body,colors,"Apps on foreground",AutoFreeze.KEEP_FOREGROUND,true);
        exception(body,colors,"Apps enabled by Bluetooth rules",AutoFreeze.KEEP_BLUETOOTH,true);
        Ui.place(this,body,Ui.label(this,"Protects only the apps selected to enable on a configured Bluetooth connection, until the device disconnects. Does not change your disconnect actions or other Auto Freeze selections.",13,colors.sub),4);
        TextView bluetooth=Ui.action(this,"Manage Bluetooth rules",false,colors);
        bluetooth.setOnClickListener(v->startActivity(new Intent(this,EnableRulesActivity.class)));
        Ui.place(this,body,bluetooth,4);
        Ui.place(this,body,Ui.label(this,
                "Exceptions apply to user and system apps. Notification exceptions check once at freeze time with Shizuku or connected Notification Access. Foreground exceptions need Usage Access. If Live Recents is on, they also keep live apps in Recents.",
                13,colors.sub),4);
        Ui.place(this,body,Ui.label(this,AutoFreeze.prefs(this).getString(AutoFreeze.LAST,"No Auto Freeze run yet."),14,colors.sub),8);
        TextView diagnostics=Ui.action(this,"Auto Freeze diagnostics",false,colors);
        diagnostics.setOnClickListener(v->showDiagnostics());
        Ui.place(this,body,diagnostics,8);
        Ui.place(this,body,Ui.label(this,"To thaw a frozen app, tap it in EdgeSwitch’s Disabled tab. Turning Auto Freeze off cancels future runs but does not thaw apps already frozen.",14,colors.sub),10);
        TextView back=Ui.action(this,"Back",false,colors);back.setOnClickListener(v->finish());Ui.place(this,body,back,8);
        SettingsFinder.reveal(this,body);
    }
    /** A one-shot, read-only readiness report. Configuration is never mistaken
     * for verified root, or for proof of a successful future freeze operation. */
    private void showDiagnostics(){
        if(busy)return;
        busy=true;
        new Thread(()->{
            String report;
            try{report=diagnosticText();}
            catch(RuntimeException unavailable){report="Could not read current freezer readiness. No changes were made.";}
            final String message=report;
            runOnUiThread(()->{
                busy=false;
                if(isFinishing()||isDestroyed()||entryLocked(this)&&!unlocked)return;
                new AlertDialog.Builder(this).setTitle("Auto Freeze diagnostics").setMessage(message)
                        .setPositiveButton("Done",null).show();
            });
        },"EdgeSwitch freezer diagnostics").start();
    }
    private String diagnosticText(){
        android.content.SharedPreferences p=AutoFreeze.prefs(this);
        StringBuilder message=new StringBuilder();
        message.append("Auto Freeze: ").append(p.getInt(AutoFreeze.DELAY,0)==0?"Off":"On")
                .append("\nSidebar: ").append(SidebarService.running?"Running":"Not running")
                .append("\nSelected provider: ").append(providerLabel(AutoFreeze.provider(this)))
                .append("\nSelected apps: ").append(AutoFreeze.scheduled(this).size());
        boolean shizuku=ShizukuEnable.available(),granted=shizuku&&ShizukuEnable.allowed();
        message.append("\nShizuku: ").append(granted?(EmbeddedPackageAccess.ready()?"Built-in connected and authorized":"External connected and authorized"):
                shizuku?"Connected; permission not granted":"Not connected or incompatible");
        if(AutoFreeze.provider(this)==AutoFreeze.Provider.DHIZUKU)
            message.append("\nDhizuku: ").append(DhizukuFreezer.ready(this)?"Package access available":"Package access not ready");
        message.append("\nRoot fallback: ").append(AutoFreeze.rootFallback(this)?"Allowed in settings; actual root not tested here":"Off");
        message.append("\nForeground exceptions: ").append(!p.getBoolean(AutoFreeze.KEEP_FOREGROUND,true)?"Off":
                AutoFreeze.usageGranted(this)?"Usage Access granted":"Usage Access missing; freeze may be skipped");
        message.append("\nNotification exceptions: ").append(!p.getBoolean(AutoFreeze.KEEP_NOTIFICATIONS,false)?"Off":
                granted||LiveNotificationArchive.granted(this)?"Access configured; checked during freeze":
                AutoFreeze.rootFallback(this)?"Root configured; checked during freeze":"No accessible notification provider detected");
        FreezeRunReport.Decision blocked=AutoFreeze.safetyBlock(this);
        message.append("\nCurrent safety checks: ").append(blocked==null?"No current charging, media, call or window block detected":blocked.text);
        message.append("\n\n").append(FreezeRunReport.summary(this))
                .append("\n\nRead-only snapshot; conditions may change before the next screen-off run. No apps were frozen, enabled or force-stopped.");
        return message.toString();
    }

    private void newAppEnrollment(LinearLayout body,Ui.Palette colors){
        Switch option=new Switch(this);
        option.setText(NewAppEnrollment.LABEL);
        option.setTextColor(colors.text);
        option.setMinHeight(Ui.dp(this,48));
        option.setChecked(NewAppEnrollment.enabled(this));
        option.setEnabled(!busy);
        option.setOnCheckedChangeListener((v,on)->{
            if(busy)return;
            busy=true;option.setEnabled(false);
            new Thread(()->{
                boolean ok=NewAppEnrollment.configure(getApplicationContext(),on);
                runOnUiThread(()->{
                    busy=false;
                    if(isFinishing()||isDestroyed())return;
                    if(!ok)toast("Could not update new app enrollment. Please try again.");
                    draw();
                });
            },"EdgeSwitch new app preference").start();
        });
        Ui.place(this,body,option,4);
        Ui.place(this,body,Ui.label(this,
                "Adds newly installed eligible user apps to the checked list, not existing apps or app updates. Does not freeze them immediately. Your normal delay, provider and exceptions still apply; you can uncheck any app. Turning this off keeps your existing selections.",
                13,colors.sub),4);
    }
    private void googleMaintenance(LinearLayout body,Ui.Palette colors){
        boolean enabled=GoogleCacheMaintenance.enabled(this);
        TextView option=Ui.action(this,"Google apps cache maintenance (root): "+(enabled?"On":"Off"),false,colors);
        option.setOnClickListener(v->{
            if(busy)return;
            if(enabled){
                AutoFreeze.prefs(this).edit().putBoolean(GoogleCacheMaintenance.ENABLED,false).apply();
                draw();return;
            }
            new AlertDialog.Builder(this).setTitle("Enable root Google apps maintenance?")
                    .setMessage("After the selected screen-off Auto Freeze delay and freeze pass, force-stop Play Store, Wallet and Play Services and clear their caches only. If any has a live task or a configured exception, defer everything to a later Auto Freeze run. Requires root and ROM support for cache-only clearing. Does not change app data, integrity settings or accounts. Force-stopping Google services may interrupt notifications, payments or sign-in until they restart.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Enable",(d,w)->{
                        busy=true;option.setEnabled(false);
                        new Thread(()->{
                            boolean ok=GoogleCacheMaintenance.availableForOptIn();
                            runOnUiThread(()->{
                                busy=false;
                                if(isFinishing()||isDestroyed())return;
                                if(ok)AutoFreeze.prefs(this).edit().putBoolean(GoogleCacheMaintenance.ENABLED,true).apply();
                                else toast("Root permission or safe cache-only clearing unavailable. Maintenance stays off.");
                                draw();
                            });
                        },"Google cache maintenance permission").start();
                    }).show();
        });
        Ui.place(this,body,option,8);
        Ui.place(this,body,Ui.label(this,"After Auto Freeze only. No green dots for Play Store or Wallet; no background polling. Cache only, never app data. Google services may temporarily stop working.",13,colors.sub),4);
        if(enabled)Ui.place(this,body,Ui.label(this,AutoFreeze.prefs(this).getString(GoogleCacheMaintenance.LAST,"No maintenance run yet."),13,colors.sub),4);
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
            for(String pkg:DhizukuFreezer.owned(this)){
                if(!checkedIds.contains(pkg)||ids.contains(pkg))continue;
                labels.add(DhizukuFreezer.label(this,pkg)+" · Frozen\n"+pkg);
                ids.add(pkg);
            }
            runOnUiThread(()->{
                busy=false;
                if(isFinishing()||isDestroyed())return;
                if(ids.isEmpty()){toast("No eligible apps found.");return;}
                boolean[] checked=new boolean[ids.size()];
                for(int i=0;i<checked.length;i++)checked[i]=checkedIds.contains(ids.get(i));
                new AlertDialog.Builder(this).setTitle("Apps to freeze")
                        .setMultiChoiceItems(labels.toArray(new String[0]),checked,(d,i,on)->checked[i]=on)
                        .setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
                            Set<String> chosen=new HashSet<>();
                            for(int i=0;i<checked.length;i++)if(checked[i])chosen.add(ids.get(i));
                            AutoFreeze.selectRows(this,ids,chosen,false);
                            draw();
                        }).show();
            });
        },"EdgeSwitch freeze app picker").start();
    }
    private static String providerLabel(AutoFreeze.Provider provider){
        switch(provider){
            case ROOT:return "Root";
            case DHIZUKU:return "Dhizuku";
            default:return "Shizuku";
        }
    }
    private void chooseProvider(){
        if(busy)return;
        AutoFreeze.Provider[] providers=AutoFreeze.Provider.values();
        String[] labels={"Shizuku (with optional root fallback)","Root","Dhizuku (user apps)"};
        new AlertDialog.Builder(this).setTitle("Freeze provider")
                .setSingleChoiceItems(labels,AutoFreeze.provider(this).ordinal(),(dialog,which)->{
                    dialog.dismiss();
                    AutoFreeze.Provider selected=providers[which];
                    if(selected==AutoFreeze.Provider.ROOT&&!AutoFreeze.rootFallback(this)){
                        new AlertDialog.Builder(this).setTitle("Allow root?")
                                .setMessage("Use the phone’s root manager for freeze and defrost.")
                                .setNegativeButton("Cancel",null)
                                .setPositiveButton("Allow",(d,w)->verifyRoot(selected)).show();
                        return;
                    }
                    selectProvider(selected);
                }).setNegativeButton("Cancel",null).show();
    }
    private void selectProvider(AutoFreeze.Provider provider){
        AutoFreeze.setProvider(this,provider);
        draw();
        if(provider==AutoFreeze.Provider.DHIZUKU&&!DhizukuFreezer.ready(this))
            startActivity(new Intent(this,DhizukuFreezerActivity.class));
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
            if(AutoFreeze.scheduled(this).isEmpty()&&!NewAppEnrollment.enabled(this)){
                toast("Choose apps or automatically add new apps before enabling Auto Freeze.");return;
            }
            if(AutoFreeze.prefs(this).getBoolean(AutoFreeze.KEEP_FOREGROUND,true)&&!AutoFreeze.usageGranted(this)){toast("Allow Usage Access to protect foreground apps.");return;}
            int minutes=AutoFreezePolicy.MINUTES[which-1];
            new AlertDialog.Builder(this).setTitle("Enable Auto Freeze?")
                    .setMessage("Freeze your chosen apps after "+label(minutes)+" with the screen off. Provider: "+providerLabel(AutoFreeze.provider(this))+".")
                    .setNegativeButton("Cancel",null).setPositiveButton("Allow",(confirm,w)->{
                        if(AutoFreeze.available(this))commitDelay(minutes);
                        else if(AutoFreeze.provider(this)==AutoFreeze.Provider.DHIZUKU)
                            startActivity(new Intent(this,DhizukuFreezerActivity.class));
                        else if(AutoFreeze.provider(this)==AutoFreeze.Provider.ROOT)verifyRoot(AutoFreeze.Provider.ROOT);
                        else requestShizuku();
                    }).show();
        }).setNegativeButton("Cancel",null).show();
    }
    private void requestShizuku(){
        if(requestingShizuku)return;
        try{
            if(!ShizukuEnable.available()){
                toast("Start Shizuku with Wireless debugging, then try again.");
            }else if(ShizukuEnable.allowed()){
                toast("Shizuku access is already granted.");
            }else if(Shizuku.shouldShowRequestPermissionRationale()){
                toast("Allow EdgeSwitch in Shizuku’s authorized apps, then try again.");
            }else{
                requestingShizuku=true;
                Shizuku.requestPermission(REQUEST_SHIZUKU);
                getWindow().getDecorView().postDelayed(()->{
                    if(requestingShizuku&&!isFinishing()&&!isDestroyed())requestingShizuku=false;
                },30000);
            }
        }catch(RuntimeException disconnected){requestingShizuku=false;toast("Shizuku disconnected.");}
    }
    private void verifyRoot(){verifyRoot(null);}
    private void verifyRoot(AutoFreeze.Provider provider){
        busy=true;
        delayText.setEnabled(false);
        new Thread(()->{
            boolean ok=AutoFreeze.probeRoot();
            runOnUiThread(()->{
                busy=false;
                if(isFinishing()||isDestroyed())return;
                if(ok){
                    AutoFreeze.prefs(this).edit().putBoolean(AutoFreeze.ROOT_FALLBACK,true).apply();
                    if(provider!=null){selectProvider(provider);return;}
                }else toast("Root not granted. You can still use Shizuku or Dhizuku.");
                draw();
            });
        },"EdgeSwitch freeze root check").start();
    }
    private void commitDelay(int value){
        AutoFreeze.cancel(this);
        AutoFreeze.prefs(this).edit().putBoolean(AutoFreeze.ROOT_FALLBACK,AutoFreeze.rootFallback(this))
                .putInt(AutoFreeze.DELAY,value).apply();
        draw();
    }
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
}
