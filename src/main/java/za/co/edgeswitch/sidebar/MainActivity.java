package za.co.edgeswitch.sidebar;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import rikka.shizuku.Shizuku;

public final class MainActivity extends Activity {
    private static final int EXPORT_APP_LIST=6159;
    private TextView summary, enable, edge, notifications, enableMethod, windows;
    private boolean deviceAdminActive;
    private TextView motion, iconPacks, panelDock, panelOpening, panelSpeed, idleSleep, recentRoot, recentShizuku, recentLimit;
    private static final int REQUEST_RECENTS_SHIZUKU=671, REQUEST_SLEEP_BLUETOOTH=672, REQUEST_HONOR_WATCHDOG=673;
    private boolean requestingRecentShizuku;
    private Thread recentAccessWork;
    private Thread shortcutRefreshWork;
    private android.os.CancellationSignal shortcutRefreshSignal;
    private final Shizuku.OnRequestPermissionResultListener recentPermission=(request,grant)->{
        if(request==REQUEST_HONOR_WATCHDOG){
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                if(grant==PackageManager.PERMISSION_GRANTED)HonorWatchdog.sync(this);
                HonorSidebarRecovery.watchdogOptions(this);
            });return;
        }
        if(request!=REQUEST_RECENTS_SHIZUKU)return;
        runOnUiThread(()->{
            if(!requestingRecentShizuku||isFinishing()||isDestroyed())return;
            requestingRecentShizuku=false;
            if(grant==PackageManager.PERMISSION_GRANTED)checkRecentShizuku();
            else recentAccessResult("Shizuku access wasn’t granted. You can still use regular Recents.");
        });
    };
    private Switch keyboardOnLaunch, contactSearch, pixelSwipe, compactPanel, panelBack, showAppShortcuts;
    private TextView panelMode;
    private boolean updatingPanelMode;
    private boolean updatingContactSwitch;
    private final BroadcastReceiver state = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refresh(); }
    };

    private String renderedAppearance;
    private TextView handleGuide;
    private SettingsFinder finder;
    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(Ui.themedContext(base));
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        Intent initial=getIntent();
        if(b==null&&initial!=null&&Intent.ACTION_MAIN.equals(initial.getAction())&&initial.hasCategory(Intent.CATEGORY_LAUNCHER)
                &&!SidebarService.running&&HonorSidebarRecovery.canResumeExplicitOpen(this)){
            try{startForegroundService(new Intent(this,SidebarService.class));}
            catch(RuntimeException unavailable){android.util.Log.w("EdgeSwitch","Explicit reopen could not resume sidebar",unavailable);}
        }
        AccessibilityKeepAlive.verify(this);
        KeepLocationService.startIfEnabled(this);
        AppLockConfig.syncNewApps(this);
        Shizuku.addRequestPermissionResultListener(recentPermission);
        BackupActivity.recoverInterruptedRestore(this);
        UpdateAlerts.sync(this);
        NewAppEnrollment.sync(this);
        renderedAppearance=Ui.appearance(this).encode();
        Ui.Palette colors = new Ui.Palette(this);
        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);
        page.setBackgroundColor(colors.bg);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int inset = Ui.dp(this,24);
        content.setPadding(inset,inset,inset,inset);
        page.addView(content);
        page.setOnApplyWindowInsetsListener((v, wi) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = wi.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                content.setPadding(inset+bars.left,inset+bars.top,inset+bars.right,inset+bars.bottom);
            }
            return wi;
        });
        if (Build.VERSION.SDK_INT < 35) page.setFitsSystemWindows(true);

        boolean columns=SidebarGeometry.settingsColumns(getResources().getConfiguration().screenWidthDp,
                getResources().getConfiguration().screenHeightDp);
        LinearLayout controls=columns?new LinearLayout(this):content;
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(Ui.shape(this,colors.container,36));
        int pad = Ui.dp(this,16);
        hero.setPadding(pad,pad,pad,pad);
        TextView eyebrow = Ui.label(this,"SETTINGS",12,colors.onContainer);
        eyebrow.setLetterSpacing(.08f);
        Ui.emphasize(eyebrow);
        Ui.place(this,hero,eyebrow,0);
        TextView title = Ui.label(this,"EdgeSwitch",31,colors.onContainer);
        title.setAccessibilityHeading(true);
        Ui.emphasize(title);
        Ui.place(this,hero,title,8);
        if(columns) {
            LinearLayout row=new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.TOP);
            LinearLayout.LayoutParams heroLp=new LinearLayout.LayoutParams(0,-2,2f);
            heroLp.rightMargin=Ui.dp(this,16);
            row.addView(hero,heroLp);
            controls.setOrientation(LinearLayout.VERTICAL);
            row.addView(controls,new LinearLayout.LayoutParams(0,-2,3f));
            Ui.place(this,content,row,4);
        } else Ui.place(this,content,hero,4);
        summary = Ui.label(this,"",14,colors.accent);
        Ui.emphasize(summary);
        Ui.place(this,controls,summary,columns?0:22);
        enable = Ui.action(this,"",true,colors);
        enable.setOnClickListener(this::startSidebar);
        Ui.place(this,controls,enable,8);
        handleGuide=GettingStarted.tip(this,colors,"Tip: open the sidebar",
                "Tap or swipe inward on the handle. Hold and release to scan a QR code.");
        handleGuide.setVisibility(View.GONE);
        Ui.place(this,controls,handleGuide,4);
        finder=new SettingsFinder(this,controls,colors,b);
        finder.addWhen(summary,0,"Stop EdgeSwitch","stop sidebar turn off disable",
                target->requestStop(),()->SidebarService.running);
        deviceAdminActive=EdgeSwitchAdmin.active(this);
        finder.addWhen(summary,0,"Activate Device Admin","device administrator optional protection accidental stop uninstall",
                target->{if(!EdgeSwitchAdmin.active(this))EdgeSwitchAdmin.manage(this);},()->!deviceAdminActive);
        finder.addWhen(summary,0,"Device Admin: Active","device administrator manage status deactivate revoke",
                target->{if(EdgeSwitchAdmin.active(this))EdgeSwitchAdmin.manage(this);},()->deviceAdminActive);
        LinearLayout staging=new LinearLayout(this);
        java.util.IdentityHashMap<View,Integer> sectionByView=new java.util.IdentityHashMap<>();
        TextView appearance=Ui.action(this,"Appearance · themes, colors & styles",false,colors);
        appearance.setOnClickListener(v->startActivity(new Intent(this,AppearanceActivity.class)));
        Ui.place(this,staging,appearance,8);
        edge = Ui.action(this,"",false,colors);
        edge.setOnClickListener(v -> HandleSettings.show(this));
        Ui.place(this,staging,edge,8);
        if(HonorSidebarRecovery.supported()){
            TextView honorRecovery=Ui.action(this,HonorSidebarRecovery.LABEL,false,colors);
            honorRecovery.setOnClickListener(v->HonorSidebarRecovery.show(this));
            Ui.place(this,staging,honorRecovery,8);
            sectionByView.put(honorRecovery,0);
            finder.add(honorRecovery,0,HonorSidebarRecovery.LABEL,
                    "magic os magicos persistent sidebar recovery handle killed app launch battery",
                    target->honorRecovery.performClick());
        }
        TextView homeStart=Ui.action(this,StartHomeControls.LABEL,false,colors);
        homeStart.setOnClickListener(v->StartHomeControls.show(this));
        Ui.place(this,staging,homeStart,8);
        sectionByView.put(homeStart,0);
        finder.add(homeStart,0,StartHomeControls.LABEL,
                "start edgeswitch widget shortcut pin launcher home screen quick start",
                target->homeStart.performClick());
        TextView watchdog=Ui.action(this,"Shizuku watchdog",false,colors);
        watchdog.setOnClickListener(v->HonorSidebarRecovery.watchdogOptions(this));
        Ui.place(this,staging,watchdog,8);
        sectionByView.put(watchdog,0);
        finder.add(watchdog,0,"Shizuku watchdog",
                "optional sidebar background protection recovery handle killed android redmi honor",
                target->watchdog.performClick());
        panelDock=Ui.action(this,"",false,colors);
        panelDock.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
                .setTitle("Panel position")
                .setSingleChoiceItems(new String[]{"Left","Centre","Right"},readPanelDock(),(dialog,which)->{
                    SettingsRollback.set(this,SidebarPlacement.PREF,which);
                    dialog.dismiss();
                    refreshPanelSettings();
                }).setNegativeButton("Cancel",null).show());
        Ui.place(this,staging,panelDock,8);
        panelOpening=Ui.action(this,"",false,colors);
        panelOpening.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
                .setTitle("Panel entrance")
                .setSingleChoiceItems(PanelEntrance.OPTIONS,Ui.panelEntrance(this),(dialog,which)->{
                            SettingsRollback.set(this,PanelEntrance.PREF,which);
                            dialog.dismiss();
                            refreshPanelSettings();
                        }).setNegativeButton("Cancel",null).show());
        Ui.place(this,staging,panelOpening,8);
        panelSpeed=Ui.action(this,"",false,colors);
        panelSpeed.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
                .setTitle("Panel entrance speed")
                .setSingleChoiceItems(PanelEntrance.SPEEDS,Ui.panelEntranceSpeed(this)-1,(dialog,which)->{
                    SettingsRollback.set(this,PanelEntrance.SPEED_PREF,which+1);
                    dialog.dismiss();
                    refreshPanelSettings();
                }).setNegativeButton("Cancel",null).show());
        Ui.place(this,staging,panelSpeed,8);
        idleSleep=Ui.action(this,"",false,colors);
        idleSleep.setOnClickListener(v->new android.app.AlertDialog.Builder(this)
                .setTitle("Idle sleep")
                .setSingleChoiceItems(SidebarIdle.LABELS,idleSleepIndex(),(dialog,which)->{
                    SettingsRollback.set(this,SidebarIdle.PREF,SidebarIdle.MINUTES[which]);
                    refreshPanelSettings();
                    dialog.dismiss();
                }).setNegativeButton("Cancel",null).show());
        Ui.place(this,staging,idleSleep,8);
        TextView sleepConnectivity=Ui.action(this,"Connectivity during idle sleep",false,colors);
        sleepConnectivity.setOnClickListener(v->showSleepConnectivity());
        Ui.place(this,staging,sleepConnectivity,8);
        SleepRadios.get(this).recoverOnScreen();
        TextView windowSupport=Ui.action(this,"Window support",false,colors);
        windowSupport.setOnClickListener(v->showWindowSupport());
        Ui.place(this,staging,windowSupport,8);
        TextView gettingStarted=Ui.action(this,"Getting started · permissions & tutorials",false,colors);
        gettingStarted.setOnClickListener(v->startActivity(new Intent(this,GettingStartedActivity.class)));
        Ui.place(this,staging,gettingStarted,8);
        TextView whatsNew=Ui.action(this,"What's new",false,colors);
        whatsNew.setOnClickListener(v->startActivity(new Intent(this,WhatsNewActivity.class)));
        Ui.place(this,staging,whatsNew,8);
        TextView updateLog=Ui.action(this,"Update log",false,colors);
        updateLog.setOnClickListener(v->startActivity(new Intent(this,ReleaseLogActivity.class)));
        Ui.place(this,staging,updateLog,8);
        TextView moreApps=Ui.action(this,MoreAppsActivity.TITLE,false,colors);
        moreApps.setOnClickListener(v->startActivity(new Intent(this,MoreAppsActivity.class)));
        Ui.place(this,staging,moreApps,8);
        TextView featureHelp=Ui.action(this,"Help & tutorials",false,colors);
        featureHelp.setOnClickListener(v->startActivity(new Intent(this,FeatureHelpActivity.class)));
        Ui.place(this,staging,featureHelp,8);
        TextView widgets=Ui.action(this,"Sidebar widgets",false,colors);
        widgets.setOnClickListener(v->startActivity(new Intent(this,SidebarWidgetsActivity.class)));
        Ui.place(this,staging,widgets,8);
        TextView deviceSetup=Ui.action(this,"Device setup",false,colors);
        deviceSetup.setOnClickListener(v->startActivity(new Intent(this,DeviceSetupActivity.class)));
        Ui.place(this,staging,deviceSetup,8);
        TextView embeddedEngine=Ui.action(this,"Built-in privileged engine",false,colors);
        embeddedEngine.setOnClickListener(v->EmbeddedEngineEntry.open(this));
        TextView engineRecovery=Ui.action(this,"Built-in engine recovery",false,colors);
        engineRecovery.setOnClickListener(v->EmbeddedEngineEntry.recovery(this));
        TextView disableEngine=Ui.action(this,"Disable built-in engine",false,colors);
        disableEngine.setOnClickListener(v->EmbeddedEngineEntry.disable(this));
        if(EmbeddedEngineEntry.included()){
            Ui.place(this,staging,embeddedEngine,8);
            Ui.place(this,staging,engineRecovery,8);
            Ui.place(this,staging,disableEngine,8);
        }
        TextView rescanDevice=Ui.action(this,"Rescan device features",false,colors);
        rescanDevice.setOnClickListener(v->startActivity(DeviceSetupActivity.rescanIntent(this)));
        Ui.place(this,staging,rescanDevice,8);
        compactPanel = new Switch(this);
        compactPanel.setText("Compact panel");
        compactPanel.setTextColor(colors.text);
        compactPanel.setMinHeight(Ui.dp(this,48));
        compactPanel.setChecked(PanelModes.selected(Ui.prefs(this))==PanelModes.COMPACT);
        compactPanel.setOnCheckedChangeListener((button,checked) -> {
            if(updatingPanelMode)return;
            SettingsRollback.set(this,PanelModes.ROLLBACK,checked?PanelModes.COMPACT:PanelModes.FULL);
            refreshPanelMode();
        });
        Ui.place(this,staging,compactPanel,8);
        Ui.place(this,staging,Ui.label(this,
                "Open to Recents. Show the keyboard to search in the same panel.",13,colors.sub),0);
        panelMode=Ui.action(this,"Panel mode",false,colors);
        panelMode.setOnClickListener(v->new android.app.AlertDialog.Builder(this).setTitle("Panel mode")
                .setSingleChoiceItems(PanelModes.LABELS,PanelModes.selected(Ui.prefs(this)),(dialog,choice)->{
                    SettingsRollback.set(this,PanelModes.ROLLBACK,choice);
                    refreshPanelMode();dialog.dismiss();
                }).setNegativeButton("Cancel",null).show());
        Ui.place(this,staging,panelMode,8);
        refreshPanelMode();
        recentLimit=Ui.action(this,"",false,colors);
        recentLimit.setOnClickListener(v->showRecentLimit());
        Ui.place(this,staging,recentLimit,8);
        TextView webSearch=Ui.action(this,"Web search",false,colors);
        webSearch.setOnClickListener(v->showWebSearch());
        Ui.place(this,staging,webSearch,8);
        TextView searchHistory=Ui.action(this,"Search history",false,colors);
        searchHistory.setOnClickListener(v->showSearchHistory());
        Ui.place(this,staging,searchHistory,8);
        TextView linkRouting=Ui.action(this,"Web and email link routing",false,colors);
        linkRouting.setOnClickListener(v->RouteSettings.show(this));
        Ui.place(this,staging,linkRouting,8);
        TextView declaredLinks=Ui.action(this,"Supported links",false,colors);
        declaredLinks.setOnClickListener(v->startActivity(new Intent(this,LinkSupportActivity.class)));
        Ui.place(this,staging,declaredLinks,8);
        TextView clearFileChoices=Ui.action(this,"Clear Open and Share defaults",false,colors);
        clearFileChoices.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
                .setTitle("Clear remembered apps?")
                .setMessage("EdgeSwitch will forget its saved Open and Share app choices. Your files and Android’s own defaults are unchanged.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Clear", (dialog,which)->{
                    boolean changed=FilesOpener.clearDefaults(this);
                    changed=ShareRouting.clearDefaults(this)||changed;
                    Toast.makeText(this,changed?"Remembered apps cleared":"No remembered apps",
                            Toast.LENGTH_SHORT).show();
                }).show());
        Ui.place(this,staging,clearFileChoices,8);
        TextView descriptions=Ui.action(this,"App descriptions",false,colors);
        descriptions.setOnClickListener(v->startActivity(new Intent(this,AppDescriptionsActivity.class)));
        Ui.place(this,staging,descriptions,8);
        TextView screenAi=Ui.action(this,"Screen AI",false,colors);
        screenAi.setOnClickListener(v->startActivity(new Intent(this,ScreenAiSettingsActivity.class)));
        Ui.place(this,staging,screenAi,8);
        TextView enableRules=Ui.action(this,"Enable rules",false,colors);
        enableRules.setOnClickListener(v->startActivity(new Intent(this,EnableRulesActivity.class)));
        Ui.place(this,staging,enableRules,8);
        TextView autoFreeze=Ui.action(this,"Auto Freeze",false,colors);
        autoFreeze.setOnClickListener(v->startActivity(new Intent(this,AutoFreezeActivity.class)));
        Ui.place(this,staging,autoFreeze,8);
        TextView keepAlive=Ui.action(this,"Accessibility Keep Alive",false,colors);
        keepAlive.setOnClickListener(v->startActivity(new Intent(this,AccessibilityKeepAliveActivity.class)));
        Ui.place(this,staging,keepAlive,8);
        TextView gpsGuard=Ui.action(this,"Keep GPS on",false,colors);
        gpsGuard.setOnClickListener(v->startActivity(new Intent(this,KeepLocationActivity.class)));
        Ui.place(this,staging,gpsGuard,8);
        TextView dataGuard=Ui.action(this,"Keep mobile data on",false,colors);
        dataGuard.setOnClickListener(v->startActivity(new Intent(this,KeepLocationActivity.class).putExtra("show_mobile_data",true)));
        Ui.place(this,staging,dataGuard,8);
        TextView appLock=Ui.action(this,"App Lock",false,colors);
        appLock.setOnClickListener(v->startActivity(new Intent(this,AppLockSettingsActivity.class)));
        Ui.place(this,staging,appLock,8);
        TextView batteryOptimization=Ui.action(this,"Battery optimization",false,colors);
        batteryOptimization.setOnClickListener(v->startActivity(new Intent(this,BatteryOptimizationActivity.class)));
        Ui.place(this,staging,batteryOptimization,8);
        TextView dhizuku=Ui.action(this,"Dhizuku freezer",false,colors);
        dhizuku.setOnClickListener(v->startActivity(new Intent(this,DhizukuFreezerActivity.class)));
        Ui.place(this,staging,dhizuku,8);
        Ui.place(this,staging,Ui.label(this,
                "Shizuku and Shizuku Next use the same setup. Dhizuku is a separate option for freezing user apps.",13,colors.sub),0);
        Switch liveRecents=new Switch(this);
        liveRecents.setText("Live Recents");
        liveRecents.setTextColor(colors.text);
        liveRecents.setMinHeight(Ui.dp(this,48));
        liveRecents.setChecked(RecentTaskSnapshot.enabled(this));
        liveRecents.setOnCheckedChangeListener((button,checked)->{
            Ui.prefs(this).edit().putBoolean(RecentTaskSnapshot.ENABLED,checked).apply();
            updateRecentRoot();
        });
        Ui.place(this,staging,liveRecents,8);
        Ui.place(this,staging,Ui.label(this,
                "Show green dots and a running count with Shizuku. Root is optional. Off stops live checks and removes the extra Auto Freeze protection for live recents.",
                13,colors.sub),0);
        recentShizuku=Ui.action(this,"Set up Live Recents with Shizuku",true,colors);
        recentShizuku.setOnClickListener(v->askRecentShizuku());
        Ui.place(this,staging,recentShizuku,6);
        recentRoot=Ui.action(this,"Check Live Recents root access (optional)",false,colors);
        recentRoot.setOnClickListener(v->checkRecentRoot());
        Ui.place(this,staging,recentRoot,6);
        updateRecentRoot();

        keyboardOnLaunch = new Switch(this);
        keyboardOnLaunch.setText("Open keyboard on launch");
        keyboardOnLaunch.setTextColor(colors.text);
        keyboardOnLaunch.setMinHeight(Ui.dp(this,48));
        keyboardOnLaunch.setChecked(Ui.prefs(this).getBoolean(Ui.KEYBOARD_ON_LAUNCH,false));
        keyboardOnLaunch.setOnCheckedChangeListener((button,checked) ->
                SettingsRollback.set(this,Ui.KEYBOARD_ON_LAUNCH,checked));
        Ui.place(this,staging,keyboardOnLaunch,8);
        Ui.place(this,staging,Ui.label(this,
                "Focus search and show the keyboard when you open the sidebar.",13,colors.sub),0);
        panelBack = new Switch(this);
        panelBack.setText("Back returns to previous panel page");
        panelBack.setTextColor(colors.text);
        panelBack.setMinHeight(Ui.dp(this,48));
        panelBack.setChecked(Ui.prefs(this).getBoolean(PanelPreferences.BACK_NAVIGATION,true));
        panelBack.setOnCheckedChangeListener((button,checked) ->
                SettingsRollback.set(this,PanelPreferences.BACK_NAVIGATION,checked));
        Ui.place(this,staging,panelBack,8);
        Ui.place(this,staging,Ui.label(this,
                "Turn off to close EdgeSwitch with Android Back. On-screen Back buttons still work.",13,colors.sub),0);
        pixelSwipe = new Switch(this);
        pixelSwipe.setText("Swipe up to search in EdgeSwitch");
        pixelSwipe.setTextColor(colors.text);
        pixelSwipe.setMinHeight(Ui.dp(this,48));
        pixelSwipe.setChecked(Ui.prefs(this).getBoolean(PixelSwipePolicy.PREF, true));
        pixelSwipe.setOnCheckedChangeListener((button,checked) ->
                SettingsRollback.set(this,PixelSwipePolicy.PREF,checked));
        Ui.place(this,staging,pixelSwipe,8);
        Ui.place(this,staging,Ui.label(this,
                "Requires the Pixel Swipe Bridge. Turning this off keeps the search-bar tap working. No restart needed.",
                13,colors.sub),0);
        Switch startAtBoot = new Switch(this);
        startAtBoot.setText("Start sidebar after restart");
        startAtBoot.setTextColor(colors.text);
        startAtBoot.setMinHeight(Ui.dp(this,48));
        startAtBoot.setChecked(Ui.prefs(this).getBoolean(SidebarStartupReceiver.OPT_IN,false));
        startAtBoot.setOnCheckedChangeListener((button,checked) ->
                Ui.prefs(this).edit().putBoolean(SidebarStartupReceiver.OPT_IN,checked).apply());
        Ui.place(this,staging,startAtBoot,8);
        Ui.place(this,staging,Ui.label(this,
                "Show the sidebar handle after you unlock following a restart. Pixel Launcher search does not need this on.",
                13,colors.sub),0);
        Switch recoverSidebar=new Switch(this);
        recoverSidebar.setText("Recover sidebar after unexpected close");
        recoverSidebar.setTextColor(colors.text);
        recoverSidebar.setMinHeight(Ui.dp(this,48));
        recoverSidebar.setChecked(HonorSidebarRecovery.systemRecoveryEnabled(this));
        recoverSidebar.setOnCheckedChangeListener((button,checked)->{
            if(!Ui.prefs(this).edit().putBoolean(HonorSidebarRecovery.SYSTEM_RECOVERY,checked).commit()){
                Toast.makeText(this,"Could not save sidebar recovery preference.",Toast.LENGTH_SHORT).show();
                return;
            }
            HonorSidebarRecovery.refreshRestartPolicy(this);
        });
        Ui.place(this,staging,recoverSidebar,8);
        Ui.place(this,staging,Ui.label(this,"Keep a previously enabled sidebar running when Recents is dismissed or Android unexpectedly kills the process. Android controls recovery. Force stop remains effective until you explicitly reopen the app. Optional authorized Shizuku watchdog is separate; manual Stop always turns the sidebar off.",13,colors.sub),0);
        Switch startAfterUpdate=new Switch(this);
        startAfterUpdate.setText("Resume sidebar after updates");
        startAfterUpdate.setTextColor(colors.text);
        startAfterUpdate.setMinHeight(Ui.dp(this,48));
        startAfterUpdate.setChecked(Ui.prefs(this).getBoolean(SidebarStartupReceiver.UPDATE_OPT_IN,true));
        startAfterUpdate.setOnCheckedChangeListener((button,checked)->Ui.prefs(this).edit().putBoolean(SidebarStartupReceiver.UPDATE_OPT_IN,checked).apply());
        Ui.place(this,staging,startAfterUpdate,8);
        Ui.place(this,staging,Ui.label(this,"After an app update, restore the previously enabled sidebar without opening Settings. Manual Stop, revoked overlay permission and Android restrictions remain respected. This does not change restart/boot choices or enable the privileged engine.",13,colors.sub),0);
        contactSearch = new Switch(this);
        contactSearch.setText("Search contacts");
        contactSearch.setTextColor(colors.text);
        contactSearch.setMinHeight(Ui.dp(this,48));
        contactSearch.setOnCheckedChangeListener((button,checked) -> {
            if (updatingContactSwitch) return;
            if (checked && !ContactSearch.permitted(this)) {
                requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},102);
                return;
            }
            Ui.prefs(this).edit().putBoolean(ContactSearch.OPT_IN,checked).apply();
            if (!checked) { ManualData.clearContacts(); AppLaunch.forgetContactHistory(this); }
        });
        Ui.place(this,staging,contactSearch,8);
        Ui.place(this,staging,Ui.label(this,
                "After enabling, tap Refresh in the sidebar to load phone contacts and supported chat actions. No messages are read.",
                13,colors.sub),0);
        TextView manageTags=Ui.action(this,"Manage tags",false,colors);
        manageTags.setOnClickListener(v->startActivity(new Intent(this,TagSettingsActivity.class)));
        Ui.pressMotion(manageTags);
        Ui.place(this,staging,manageTags,8);
        TextView savedShortcuts=Ui.action(this,"Add or manage saved shortcuts",false,colors);
        savedShortcuts.setOnClickListener(v->startActivity(new Intent(this,ShortcutCaptureActivity.class)));
        Ui.pressMotion(savedShortcuts);
        Ui.place(this,staging,savedShortcuts,8);
        iconPacks=Ui.action(this,"Icon pack",false,colors);
        iconPacks.setOnClickListener(v->IconPacks.choose(this));
        Ui.pressMotion(iconPacks);
        Ui.place(this,staging,iconPacks,8);
        TextView appIconSize=Ui.action(this,"App icon size · "+AppIconSize.label(AppIconSize.step(this)),false,colors);
        appIconSize.setOnClickListener(v->{
            String[] sizes=new String[AppIconSize.STEPS];
            for(int i=0;i<sizes.length;i++) sizes[i]=AppIconSize.label(i);
            new android.app.AlertDialog.Builder(this)
                    .setTitle("App icon size")
                    .setSingleChoiceItems(sizes,AppIconSize.step(this),(dialog,step)->{
                        SettingsRollback.set(this,AppIconSize.PREF,step);
                        appIconSize.setText("App icon size · "+sizes[step]);
                        dialog.dismiss();
                    })
                    .setNegativeButton("Cancel",null)
                    .show();
        });
        Ui.pressMotion(appIconSize);
        Ui.place(this,staging,appIconSize,8);
        TextView panelButtonSize=Ui.action(this,"Panel button size · "+PanelButtonSize.LABELS[PanelButtonSize.selected(this)],false,colors);
        panelButtonSize.setOnClickListener(v->new android.app.AlertDialog.Builder(this)
                .setTitle("Panel button size")
                .setSingleChoiceItems(PanelButtonSize.LABELS,PanelButtonSize.selected(this),(dialog,choice)->{
                    SettingsRollback.set(this,PanelButtonSize.PREF,choice);
                    panelButtonSize.setText("Panel button size · "+PanelButtonSize.LABELS[choice]);
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel",null)
                .show());
        Ui.pressMotion(panelButtonSize);
        Ui.place(this,staging,panelButtonSize,8);
        TextView rowLayout=Ui.action(this,"Panel row layout · "+PanelRowLayout.selected(this).label,false,colors);
        rowLayout.setOnClickListener(v->{
            PanelRowLayout[] layouts=PanelRowLayout.values();
            String[] labels=new String[layouts.length];
            for(int i=0;i<layouts.length;i++) labels[i]=layouts[i].label;
            new android.app.AlertDialog.Builder(this)
                    .setTitle("Panel row layout")
                    .setSingleChoiceItems(labels,PanelRowLayout.selected(this).ordinal(),(dialog,choice)->{
                        SettingsRollback.set(this,PanelRowLayout.PREF,choice);
                        rowLayout.setText("Panel row layout · "+labels[choice]);
                        dialog.dismiss();
                    })
                    .setNegativeButton("Cancel",null)
                    .show();
        });
        Ui.pressMotion(rowLayout);
        Ui.place(this,staging,rowLayout,8);
        TextView arrangement=Ui.action(this,"Panel arrangement",false,colors);
        arrangement.setOnClickListener(v->showPanelArrangement());
        Ui.pressMotion(arrangement);
        Ui.place(this,staging,arrangement,8);
        showAppShortcuts=new Switch(this);
        showAppShortcuts.setText("Show app shortcuts on panel (search unchanged)");
        showAppShortcuts.setTextColor(colors.text);
        showAppShortcuts.setMinHeight(Ui.dp(this,48));
        showAppShortcuts.setChecked(PanelPreferences.showAppShortcuts(Ui.prefs(this)));
        showAppShortcuts.setOnCheckedChangeListener((button,checked)->
                SettingsRollback.set(this,PanelPreferences.SHOW_APP_SHORTCUTS,checked));
        Ui.place(this,staging,showAppShortcuts,8);
        TextView shortcutRefresh=Ui.action(this,"Refresh app shortcuts",false,colors);
        shortcutRefresh.setOnClickListener(v->refreshAppShortcuts(shortcutRefresh));
        Ui.pressMotion(shortcutRefresh);Ui.place(this,staging,shortcutRefresh,8);

        TextView archive=Ui.action(this,"Notification import & archive",false,colors);
        archive.setOnClickListener(v->openFloatingViewer(SidebarService.OPEN_FROM_ARCHIVE));
        Ui.pressMotion(archive);
        Ui.place(this,staging,archive,8);
        TextView liveNotifications=Ui.action(this,"Live notification capture",false,colors);
        liveNotifications.setOnClickListener(v->startActivity(new Intent(this,LiveArchiveSettingsActivity.class)));
        Ui.place(this,staging,liveNotifications,8);
        TextView previews=Ui.action(this,"Panel notification previews",false,colors);
        previews.setOnClickListener(v->showPanelNotificationSettings());
        Ui.place(this,staging,previews,8);
        TextView usage=Ui.action(this,getString(R.string.sidebar_usage),false,colors);
        usage.setOnClickListener(v->openFloatingViewer(SidebarService.OPEN_USAGE));
        Ui.pressMotion(usage);
        Ui.place(this,staging,usage,8);
        TextView backups=Ui.action(this,"Backup and restore",false,colors);
        backups.setOnClickListener(v->startActivity(new Intent(this,BackupActivity.class)));
        Ui.pressMotion(backups);
        Ui.place(this,staging,backups,8);
        TextView rollback=Ui.action(this,"Undo last settings change",false,colors);
        rollback.setOnClickListener(v->SettingsRollback.show(this,this::recreate));
        Ui.place(this,staging,rollback,8);
        TextView exportApps=Ui.action(this,"Export app list",false,colors);
        exportApps.setOnClickListener(v->exportAppList());
        Ui.place(this,staging,exportApps,8);
        Ui.place(this,staging,Ui.label(this,"Save app names, package IDs, versions and enabled or frozen status. Nothing is uploaded automatically.",13,colors.sub),2);

        TextView updates=Ui.action(this,"Check for updates",false,colors);
        updates.setOnClickListener(v->ReleaseUpdater.check(this));
        Ui.pressMotion(updates);
        Ui.place(this,staging,updates,8);
        notifications = Ui.action(this,"Allow sidebar notification (optional)",false,colors);
        notifications.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 33)
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},101);
        });
        Ui.place(this,staging,notifications,8);
        enableMethod=Ui.action(this,"",false,colors);
        enableMethod.setOnClickListener(v->new android.app.AlertDialog.Builder(this)
                .setTitle("Frozen app launch method")
                .setSingleChoiceItems(EnableActivity.METHODS,EnableActivity.method(this),(dialog,which)->{
                    EnableActivity.saveMethod(this,which);
                    dialog.dismiss();
                    refresh();
                }).setNegativeButton("Cancel",null).show());
        Ui.place(this,staging,enableMethod,8);
        motion = Ui.action(this,"",false,colors);
        motion.setOnClickListener(v -> {
            boolean reduce = !Ui.prefs(this).getBoolean(Ui.REDUCE_MOTION,false);
            SettingsRollback.set(this,Ui.REDUCE_MOTION,reduce);
            refreshMotion();
        });
        Ui.place(this,staging,motion,8);
        android.widget.Switch keepLive=new android.widget.Switch(this);
        keepLive.setText("Keep live windows running with screen off");
        keepLive.setTextColor(colors.text);
        keepLive.setMinHeight(Ui.dp(this,48));
        String liveKey=fr.neamar.kiss.freeform.FreeformOverlayService.KEEP_LIVE_SCREEN_OFF;
        keepLive.setChecked(fr.neamar.kiss.freeform.FreeformOverlayService.keepLiveScreenOff(this));
        keepLive.setOnCheckedChangeListener((view,checked)->Ui.prefs(this).edit().putBoolean(liveKey,checked).apply());
        Ui.place(this,staging,keepLive,6);
        Ui.place(this,staging,Ui.label(this,"Windows stay where you left them either way. Turning this on keeps live previews active while locked and may use more battery. Audio depends on the app and Android.",13,colors.sub),5);
        windows = Ui.action(this,"Recover floating windows",false,colors);
        windows.setOnClickListener(v -> FloatActivity.recoverWindows(this));
        Ui.place(this,staging,windows,8);
        refreshMotion();
        Ui.place(this,staging,Ui.label(this,"How to use it",19,colors.text),26);
        Ui.place(this,staging,Ui.label(this,
                "• Tap the handle over any app. Hold and drag it to move it.\n• Search for apps or settings. Press Enter to open the top match, or hold a result for options.\n• Tap Refresh in the sidebar header to update searchable data. Recent updates when you open an item.\n• Tap an app under Disabled to enable and open it.\n• To stop the sidebar, search these settings for Stop EdgeSwitch. If optional Device Admin is active, deactivate it first.",15,colors.sub),8);
        Ui.place(this,staging,Ui.label(this,
                "EdgeSwitch checks GitHub for new releases about daily when enabled, or on request. Turn automatic alerts off in Check for updates. App Usage is optional and requires Android Usage Access. Some secure screens hide overlays.",13,colors.sub),18);
        sectionByView.put(appearance,1); finder.add(appearance,1,"Appearance","theme colors palette styles dark light",target->appearance.performClick());
        sectionByView.put(widgets,0);
        finder.add(widgets,0,"Sidebar widgets","android widget calendar calculator floating add",target->widgets.performClick());
        finder.add(edge,0,HandleActionsActivity.LABEL,
                "gesture calculator swipe up quick actions wifi bluetooth settings media track volume notifications flashlight lock screenshot dialer alarms",
                target->HandleActionsActivity.configure(this));
        sectionByView.put(edge,0); finder.add(edge,0,"Sidebar handle","handle position look size color style",target->edge.performClick());
        sectionByView.put(panelDock,0); finder.add(panelDock,0,"Panel position","left right centre center dock");
        sectionByView.put(panelOpening,0); finder.add(panelOpening,0,"Panel entrance","animation slide from bottom top left right fade no animation");
        sectionByView.put(idleSleep,0); finder.add(idleSleep,0,"Idle sleep",
                "sidebar standby inactivity memory ram battery timeout");
        sectionByView.put(sleepConnectivity,0);
        finder.add(sleepConnectivity,0,"Connectivity during idle sleep",
                "auto data mobile internet wifi wi-fi bluetooth radios screen off on",
                target->sleepConnectivity.performClick());
        sectionByView.put(panelSpeed,0); finder.add(panelSpeed,0,"Panel entrance speed","animation speed duration slower faster",
                target->panelSpeed.performClick());
        sectionByView.put(windowSupport,0); finder.add(windowSupport,0,"Window support",
                "floating windows miniature split screen controls Shizuku permission compatibility",
                target->windowSupport.performClick());
        sectionByView.put(gettingStarted,0);
        finder.add(gettingStarted,0,"Getting started","first install permissions tutorials skip quick tips onboarding",
                target->gettingStarted.performClick());
        sectionByView.put(whatsNew,5);
        finder.add(whatsNew,5,"What's new","latest release update changes new features instructions",
                target->whatsNew.performClick());
        sectionByView.put(updateLog,5);
        finder.add(updateLog,5,"Update log","release notes history changelog version changes",
                target->updateLog.performClick());
        sectionByView.put(moreApps,5);
        finder.add(moreApps,5,MoreAppsActivity.TITLE,"other apps by developer tebza ir toolbox smart s launcher",
                target->moreApps.performClick());
        sectionByView.put(featureHelp,0);
        finder.add(featureHelp,0,"Help & tutorials","guide manual feature tutorials help learn instructions",
                target->featureHelp.performClick());
        sectionByView.put(deviceSetup,0); finder.add(deviceSetup,0,"Device setup",
                "first installation scan hardware feature support shizuku next download and setup",
                target->deviceSetup.performClick());
        if(EmbeddedEngineEntry.included()){
            sectionByView.put(embeddedEngine,0);
            finder.add(embeddedEngine,0,"Built-in privileged engine","embedded Shizuku pairing wireless debugging root authorized apps compatibility watchdog",
                    target->embeddedEngine.performClick());
            sectionByView.put(engineRecovery,0);
            finder.add(engineRecovery,0,"Built-in engine recovery","watchdog restart reboot wireless debugging recovery freeze shizuku reconnect",
                    target->engineRecovery.performClick());
            sectionByView.put(disableEngine,0);
            finder.add(disableEngine,0,"Disable built-in engine","stop internal engine free RAM external Shizuku direct root",target->disableEngine.performClick());
        }
        sectionByView.put(rescanDevice,0); finder.add(rescanDevice,0,"Rescan device features",
                "recheck available support unsupported hardware shizuku permissions scan again",
                target->rescanDevice.performClick());
        sectionByView.put(compactPanel,0); finder.add(compactPanel,0,"Compact panel","recent apps immersive small");
        sectionByView.put(panelMode,0); finder.add(panelMode,0,"Panel mode","full compact simple horizontal orientation carousel slim shortcut mode",target->panelMode.performClick());
        sectionByView.put(recentLimit,4); finder.add(recentLimit,4,"Recents limit","show up to 100 recent items count retain 1000 history");
        sectionByView.put(webSearch,2); finder.add(webSearch,2,"Web search","search engines google bing duckduckgo",target->webSearch.performClick());
        sectionByView.put(searchHistory,4); finder.add(searchHistory,4,"Search history","save phone web local searches",target->searchHistory.performClick());
        sectionByView.put(linkRouting,3); finder.add(linkRouting,3,"Web and email link routing","intent default browser mailto",target->linkRouting.performClick());
        sectionByView.put(declaredLinks,3); finder.add(declaredLinks,3,"Supported links","app links domains installed frozen",target->declaredLinks.performClick());
        sectionByView.put(clearFileChoices,3); finder.add(clearFileChoices,3,"Clear Open and Share defaults","remembered file viewer share targets");
        sectionByView.put(descriptions,2); finder.add(descriptions,2,"App descriptions","app stores metadata keywords summaries semantic search HNSW meaning embeddings phone features settings tags",target->descriptions.performClick());
        sectionByView.put(screenAi,2); finder.add(screenAi,2,"Screen AI","read current screen accessibility offline speech text extract manual paste selected text private saved library read later",target->screenAi.performClick());
        sectionByView.put(enableRules,3); finder.add(enableRules,3,"Enable rules","helper apps games automatically enable",target->enableRules.performClick());
        sectionByView.put(keepAlive,3); finder.add(keepAlive,3,"Accessibility Keep Alive","restore authorized accessibility services after freezer thaw app enable",target->keepAlive.performClick());
        sectionByView.put(gpsGuard,3); finder.add(gpsGuard,3,"Keep GPS on","location settings quick settings keep location enabled guard GPS",target->gpsGuard.performClick());
        sectionByView.put(dataGuard,3); finder.add(dataGuard,3,"Keep mobile data on","force enable mobile data internet cellular SIM quick settings guard",target->dataGuard.performClick());
        sectionByView.put(autoFreeze,3); finder.add(autoFreeze,3,"Auto Freeze","defrost freezer frozen exclude screen off",target->autoFreeze.performClick());
        sectionByView.put(appLock,3); finder.add(appLock,3,"App Lock","security biometrics face fingerprint pin password pattern standard advanced activity browser protected app feature",target->appLock.performClick());
        sectionByView.put(batteryOptimization,3); finder.add(batteryOptimization,3,"Battery optimization",
                "optimize all user apps exempt unrestricted doze battery optimisation",target->batteryOptimization.performClick());
        sectionByView.put(dhizuku,3); finder.add(dhizuku,3,"Dhizuku freezer",
                "dzizuku device owner non root freeze defrost hide apps alternative",target->dhizuku.performClick());
        sectionByView.put(liveRecents,4); finder.add(liveRecents,4,"Live Recents","green dots live apps memory running");
        sectionByView.put(recentShizuku,4); finder.add(recentShizuku,4,"Set up Live Recents with Shizuku","background tasks permissions shizuku next");
        sectionByView.put(recentRoot,4); finder.add(recentRoot,4,"Check Live Recents root access","magisk permissions optional");
        sectionByView.put(keyboardOnLaunch,0); finder.add(keyboardOnLaunch,0,"Open keyboard on launch","auto focus keyboard search");
        sectionByView.put(panelBack,0); finder.add(panelBack,0,"Back returns to previous panel page","navigation gesture back close");
        sectionByView.put(pixelSwipe,0); finder.add(pixelSwipe,0,"Swipe up to search in EdgeSwitch","pixel launcher bridge app drawer");
        sectionByView.put(startAtBoot,0); finder.add(startAtBoot,0,"Start sidebar after restart","boot automatically reboot");
        sectionByView.put(recoverSidebar,0); finder.add(recoverSidebar,0,"Recover sidebar after unexpected close","restore recents process kill start automatically");
        sectionByView.put(startAfterUpdate,0); finder.add(startAfterUpdate,0,"Resume sidebar after updates","automatically start running sidebar after upgrade APK update");
        sectionByView.put(contactSearch,2); finder.add(contactSearch,2,"Search contacts","phone contacts whatsapp people");
        sectionByView.put(manageTags,2); finder.add(manageTags,2,"Manage tags","add remove tags labels rename apps",target->manageTags.performClick());
        sectionByView.put(savedShortcuts,2); finder.add(savedShortcuts,2,"Add or manage saved shortcuts","capture pin launcher home shortcuts",target->savedShortcuts.performClick());
        sectionByView.put(iconPacks,1); finder.add(iconPacks,1,"Icon pack","icon style native",target->iconPacks.performClick());
        sectionByView.put(appIconSize,1); finder.add(appIconSize,1,"App icon size","resize enlarge system apps shortcut icons 300%",target->appIconSize.performClick());
        sectionByView.put(panelButtonSize,1); finder.add(panelButtonSize,1,"Panel button size","small medium large compact full controls scroll",target->panelButtonSize.performClick());
        sectionByView.put(arrangement,1); finder.add(arrangement,1,"Panel arrangement",
                "search results bottom to top top to bottom search bar move position keyboard close buttons",
                target->arrangement.performClick());
        sectionByView.put(showAppShortcuts,1); finder.add(showAppShortcuts,1,"Show app shortcuts on panel (search unchanged)","hide shortcuts show shortcuts full compact simple button tiles");
        sectionByView.put(shortcutRefresh,1);finder.add(shortcutRefresh,1,"Refresh app shortcuts","rescan update published shortcuts apps launcher valid");
        sectionByView.put(rowLayout,1); finder.add(rowLayout,1,"Panel row layout","recents app icon right green dot split floating row style",target->rowLayout.performClick());
        sectionByView.put(archive,4); finder.add(archive,4,"Notification import & archive","notification history local archive",target->archive.performClick());
        sectionByView.put(liveNotifications,4); finder.add(liveNotifications,4,"Live notification capture",
                "notification history without root fallback streaming new archive permission",
                target->liveNotifications.performClick());
        sectionByView.put(previews,4); finder.add(previews,4,"Panel notification previews",
                "notification badges alerts active notification access compact full",target->previews.performClick());
        sectionByView.put(usage,4); finder.add(usage,4,"App usage","screen time foreground duration Android usage access permission rootless",target->usage.performClick());
        sectionByView.put(backups,5); finder.add(backups,5,"Backup and restore","export import migrate archive data",target->backups.performClick());
        sectionByView.put(rollback,5); finder.add(rollback,5,"Undo last settings change",
                "rollback restore previous layout search arrangement sleep settings",target->rollback.performClick());
        sectionByView.put(exportApps,5); finder.add(exportApps,5,"Export app list","installed packages versions frozen status");
        sectionByView.put(updates,5); finder.add(updates,5,"Check for updates","github updater version update apk automatic background daily update notifications");
        sectionByView.put(notifications,0); finder.add(notifications,0,"Allow sidebar notification","foreground notification permission");
        sectionByView.put(enableMethod,3); finder.add(enableMethod,3,"Frozen app launch method",
                "enable defrost shizuku root magisk manual permissions");
        sectionByView.put(motion,1); finder.add(motion,1,"Reduce motion","animations accessibility");
        sectionByView.put(keepLive,0); finder.add(keepLive,0,"Keep live windows running with screen off","miniature background video audio");
        sectionByView.put(windows,0); finder.add(windows,0,"Recover floating windows","restore lost missing miniature");
        sub(appearance,1,AppearanceActivity.class,"Mode|dark light system theme","Panel style|soft arc outline glass separate rounded individual cards",
                "Colors|colour palette wallpaper lagoon jade ember orchid graphite","Custom|hex custom colour");
        sub(edge,0,t->HandleSettings.show(this,t),"Position|move bottom top left right","Orientation|vertical horizontal",
                "Left/right position|distance from edge inset flush","Up/down position|raise lower vertical placement",
                "Style|pill grip dots bar","Handle height / length|handle size height","Thickness|handle width","Handle opacity|transparency visibility fade alpha",
                "Colour|color hex","Open with|tap swipe behavior","Snap to left or right edge|dock",
                HandleSettings.RUNNING_LABEL+"|downward gesture green dots background app icons live recents",
                HandleHiddenApps.LABEL+"|app blocklist blacklist hide overlay foreground",
                "Lock handle position|drag lock","Vibrate when ready to drag|haptic vibration");
        sub(webSearch,2,this::showWebSearch,"Offer web search when there are no local matches|fallback",
                "Search engine|google bing duckduckgo","Choose default search browser|default browser open web",
                "Clear default browser|forget browser default","Online suggestions while typing|predictive autocomplete",
                "Use browser account sessions|sign in account private tabs","Save web searches in Recents|recent search history",
                "Clear web Recents|delete web searches");
        sub(searchHistory,4,this::showSearchHistory,"Keep web search history|save queries",
                "Keep phone search history|save queries","Clear search history|delete saved queries");
        sub(linkRouting,3,t->RouteSettings.show(this,t),"Offer EdgeSwitch for web links|http https",
                "Set as default browser|android browser role","Offer EdgeSwitch for email links|mailto",
                "Open supported sites in apps automatically|auto app links skip chooser",
                "Open remembered link apps directly|saved defaults","Test a web link|preview dry run route URL",
                "Last handoff|routing result retry report", "Auto links exceptions|always ask open in browser site rules",
                "Clear default link browser|forget browser for incoming links","Clear remembered link apps|forget site defaults");
        sub(descriptions,2,AppDescriptionsActivity.class,"Search app descriptions in the main panel|metadata in search",
                "Smart semantic search|AI HNSW meaning embeddings","Download or refresh descriptions|stores catalog","Stop download|cancel download",
                "Clear downloaded descriptions|remove local descriptions","View last download report|progress failures");
        sub(autoFreeze,3,AutoFreezeActivity.class,"Usage Access|Android permission","Shizuku access|non root freeze",
                "Optional root fallback|magisk","Manage user and system apps|choose freezer apps",
                "Freeze controls|use once end session refreeze undo freeze all green dot explanations report",
                "Lock Freezer on entry|biometric password","Choose user apps to freeze|select apps",
                "Automatically add new apps to Freezer|new installs auto enroll",
                "Screen-off delay|time minutes auto freeze","Google apps cache maintenance (root)|play store play services wallet force stop cache clearing","Charging|skip when charging power",
                "Apps with notifications|skip notification exceptions","Apps on foreground|skip active apps");
        sub(enableRules,3,EnableRulesActivity.class,"Add enable rule|edit delete helper apps every detected game",
                "Bluetooth panel profiles|car Mazda paired devices app order");
        sub(backups,5,BackupActivity.class,"Create backup|export archive data","Restore from backup|import archived data");
        sub(savedShortcuts,2,ShortcutCaptureActivity.class,"Start shortcut capture|pinned launcher shortcuts",
                "Saved shortcuts|manage remove","Index and save launcher shortcuts|refresh launcher",
                "Reconnect all saved pins|restore links frozen");
        sub(manageTags,2,TagSettingsActivity.class,"Refresh data|index tag entries rename add remove tags");
        sub(archive,4,t->openFloatingViewer(SidebarService.OPEN_FROM_ARCHIVE,t),
                "Auto-import|turn off enable automatic notification history",
                "Import interval|timer hourly periodic notification history",
                "Import on power connection|charging automatic notifications",
                "Timed imports|periodic notification archive");
        int tab=0;
        while(staging.getChildCount()>0){
            View child=staging.getChildAt(0);
            Integer bucket=sectionByView.get(child);
            if(bucket!=null)tab=bucket;
            if(child instanceof TextView&&"How to use it".contentEquals(((TextView)child).getText()))tab=5;
            staging.removeViewAt(0);
            finder.place(child,tab);
        }
        finder.finish();
        setContentView(page);
        if(b==null){
            if(!showGuideDestination(getIntent())){
                if(!WhatsNew.maybeOpen(this))GettingStarted.maybeOpen(this);
            }
        }
    }

    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);
        showGuideDestination(intent);
    }

    // Only reveal known controls; an incoming intent cannot grant a permission or change a preference.
    private boolean showGuideDestination(Intent intent){
        if(intent==null||finder==null)return false;
        String target=intent.getStringExtra(WhatsNew.DESTINATION);
        if(!"Search contacts".equals(target)&&!"Panel notification previews".equals(target)&&!"Refresh app shortcuts".equals(target))return false;
        intent.removeExtra(WhatsNew.DESTINATION);
        finder.openNamed(target);
        return true;
    }

    private void showWindowSupport(){
        String split=WindowControls.splitSummary(this)
                +". EdgeSwitch can use Shizuku or a compatible Pixel bridge for automatic launch.";
        String floating=WindowControls.popup(this)
                ?"This device has opened a native pop-up through Shizuku. EdgeSwitch still checks each launch."
                :WindowControls.floating(this)?"Custom EdgeSwitch windows are available with root."
                :"The pop-up button stays hidden until EdgeSwitch verifies a real floating launch. With Shizuku you can test an app here.";
        new android.app.AlertDialog.Builder(this).setTitle("Window support")
                .setMessage(split+"\n\n"+floating)
                .setNegativeButton("Done",null)
                .setNeutralButton(WindowControls.canCheckSplit()?"Test split screen":"Shizuku setup",(d,w)->{
                    if(WindowControls.canCheckSplit())startActivity(PopupLaunchActivity.splitTest(this));
                    else askRecentShizuku();
                })
                .setPositiveButton(WindowControls.canCheckSplit()?"Test native pop-up":"", (d,w)->{
                    if(WindowControls.canCheckSplit())startActivity(PopupLaunchActivity.intent(this,null,true));
                }).show();
    }

    private void sub(View parent,int tab,Class<?> activity,String... entries){
        sub(parent,tab,target->SettingsFinder.launch(this,activity,target),entries);
    }
    private void sub(View parent,int tab,SettingsFinder.Open route,String... entries){
        for(String entry:entries){
            String[] pieces=entry.split("\\|",2);
            finder.add(parent,tab,pieces[0],pieces.length>1?pieces[1]:"",route);
        }
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        if(finder!=null)finder.save(out);
    }
    @Override public void onBackPressed(){
        if(finder==null||!finder.back())super.onBackPressed();
    }

    @Override public void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(SidebarService.STATE);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(state,filter,RECEIVER_NOT_EXPORTED);
        else registerReceiver(state,filter);
    }

    private void updateRecentRoot(){
        int visibility=RecentTaskSnapshot.enabled(this)?View.VISIBLE:View.GONE;
        if(recentRoot!=null)recentRoot.setVisibility(visibility);
        if(recentShizuku!=null)recentShizuku.setVisibility(visibility);
    }
    void requestWatchdogPermission(){
        try{
            if(ShizukuEnable.available()&&!ShizukuEnable.allowed()&&!Shizuku.shouldShowRequestPermissionRationale()){
                Shizuku.requestPermission(REQUEST_HONOR_WATCHDOG);return;
            }
        }catch(RuntimeException ignored){}
        HonorSidebarRecovery.watchdogOptions(this);
    }
    private void recentAccessResult(String message){
        if(!isFinishing()&&!isDestroyed())new android.app.AlertDialog.Builder(this).setTitle("Live Recents")
                .setMessage(message).setPositiveButton("OK",null).show();
    }
    private void askRecentShizuku(){
        if(requestingRecentShizuku||recentAccessWork!=null)return;
        try {
            if(!ShizukuEnable.available()){
                recentAccessResult("Start Shizuku v13 or newer, then try again. You can start it with Android’s Wireless debugging without root.");
            }else if(ShizukuEnable.allowed())checkRecentShizuku();
            else if(Shizuku.shouldShowRequestPermissionRationale()){
                recentAccessResult("Allow EdgeSwitch in Shizuku’s authorized apps, then try again.");
            }else {
                requestingRecentShizuku=true;
                Shizuku.requestPermission(REQUEST_RECENTS_SHIZUKU);
                recentShizuku.postDelayed(()->{
                    if(!requestingRecentShizuku||isFinishing()||isDestroyed())return;
                    requestingRecentShizuku=false;
                    recentAccessResult("No response from Shizuku. Check that it’s running, then try again.");
                },30000);
            }
        }catch(RuntimeException disconnected){
            requestingRecentShizuku=false;
            recentAccessResult("Shizuku disconnected. Start it and try again.");
        }
    }
    private void checkRecentShizuku(){
        if(recentAccessWork!=null)return;
        recentShizuku.setEnabled(false);
        recentRoot.setEnabled(false);
        recentShizuku.setText("Checking Shizuku…");
        recentAccessWork=new Thread(()->{
            boolean verified=false;
            try(ShizukuRecents check=new ShizukuRecents(this,"setup")){
                verified=check.read(35000)!=null;
            }catch(InterruptedException canceled){Thread.currentThread().interrupt();return;}
            final boolean usable=verified;
            final boolean adbMode=verified&&ShizukuEnable.shellMode();
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                recentAccessWork=null;
                recentShizuku.setEnabled(true);
                recentRoot.setEnabled(true);
                recentShizuku.setText("Set up Live Recents with Shizuku");
                if(usable)Ui.prefs(this).edit().putBoolean(RecentTaskSnapshot.SHIZUKU_ALLOWED,true).apply();
                recentAccessResult(usable?(adbMode?"Shizuku verified without root. ":"Shizuku and live tasks verified. ")
                        +"Open an app from EdgeSwitch, press Home, then open Recent."
                        :"Shizuku didn’t return a usable live task list. Regular Recents still works.");
            });
        },"Live Recents Shizuku check");
        recentAccessWork.start();
    }
    private void refreshAppShortcuts(TextView button){
        if(shortcutRefreshWork!=null)return;
        if(SemanticRefreshService.busy()){
            Toast.makeText(this,"Smart Semantic refresh is already refreshing app shortcuts.",Toast.LENGTH_SHORT).show();return;
        }
        final android.os.CancellationSignal signal=new android.os.CancellationSignal();
        shortcutRefreshSignal=signal;final int revision=ManualData.reserve();
        final ManualData.Snapshot previous=ManualData.current;
        button.setText("Refreshing app shortcuts…");button.setEnabled(false);
        shortcutRefreshWork=new Thread(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            ManualData.Snapshot result=null;
            try{result=ManualData.refreshShortcuts(getApplicationContext(),previous,signal);}
            catch(android.os.OperationCanceledException stopped){return;}
            catch(RuntimeException ignored){}
            final ManualData.Snapshot refreshed=result;
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()||signal.isCanceled())return;
                shortcutRefreshWork=null;shortcutRefreshSignal=null;
                button.setText("Refresh app shortcuts");button.setEnabled(true);
                if(refreshed==null){Toast.makeText(this,"Could not refresh app shortcuts. Try again.",Toast.LENGTH_SHORT).show();return;}
                if(!ManualData.isCurrentRevision(revision)){Toast.makeText(this,"A newer search refresh is active.",Toast.LENGTH_SHORT).show();return;}
                ManualData.commit(this,revision,refreshed);
                Toast.makeText(this,"App shortcuts refreshed · "+SidebarService.shortcutCount(refreshed.catalog),Toast.LENGTH_SHORT).show();
            });
        },"EdgeSwitch shortcut refresh");
        shortcutRefreshWork.start();
    }
    @Override protected void onDestroy(){
        Shizuku.removeRequestPermissionResultListener(recentPermission);
        if(recentAccessWork!=null)recentAccessWork.interrupt();
        if(shortcutRefreshSignal!=null)shortcutRefreshSignal.cancel();
        if(shortcutRefreshWork!=null)shortcutRefreshWork.interrupt();
        super.onDestroy();
    }
    private void checkRecentRoot(){
        if(recentAccessWork!=null||requestingRecentShizuku)return;
        recentRoot.setEnabled(false);
        recentShizuku.setEnabled(false);
        recentRoot.setText("Checking Live Recents…");
        recentAccessWork=new Thread(()->{
            boolean granted=AutoFreeze.probeRoot();
            if(granted)Ui.prefs(this).edit().putBoolean(RecentTaskSnapshot.ROOT_ALLOWED,true).apply();
            java.util.Map<String,Integer> snapshot=granted?RecentTaskSnapshot.readRoot():null;
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                recentAccessWork=null;
                recentRoot.setEnabled(true);
                recentShizuku.setEnabled(true);
                recentRoot.setText("Check Live Recents root access (optional)");
                String message=!granted?"Root wasn’t confirmed. Allow EdgeSwitch in Magisk and try again."
                        :snapshot==null?"Root granted, but Android didn’t provide a usable live task list."
                        :"Root and live tasks verified. Open a regular app from EdgeSwitch, press Home, then open Recent.";
                new android.app.AlertDialog.Builder(this).setTitle("Live Recents")
                        .setMessage(message).setPositiveButton("OK",null).show();
            });
        },"Live Recents root check");
        recentAccessWork.start();
    }

    private void exportAppList(){
        Intent create=new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain")
                .putExtra(Intent.EXTRA_TITLE,"EdgeSwitch-app-list.txt");
        try{startActivityForResult(create,EXPORT_APP_LIST);}
        catch(RuntimeException unavailable){Toast.makeText(this,"No file picker is available.",Toast.LENGTH_SHORT).show();}
    }

    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=EXPORT_APP_LIST||result!=RESULT_OK||data==null||data.getData()==null)return;
        final Context app=getApplicationContext();
        final Uri file=data.getData();
        new Thread(()->{
            String message;
            try{
                int count=AppInventoryExport.save(app,file);
                message="Saved "+count+" apps. Attach EdgeSwitch-app-list.txt to your chat if you want to share it.";
            }catch(java.io.IOException|RuntimeException failed){message="Could not save the app list.";}
            final String resultText=message;
            runOnUiThread(()->{if(!isDestroyed())Toast.makeText(this,resultText,Toast.LENGTH_LONG).show();});
        },"EdgeSwitch app inventory export").start();
    }

    @Override public void onResume() {
        super.onResume();
        if(!Ui.appearance(this).encode().equals(renderedAppearance)){recreate();return;}
        FloatActivity.resumeWindows(this);refreshMotion();refresh();
    }
    @Override public void onStop() { unregisterReceiver(state); super.onStop(); }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants) {
        super.onRequestPermissionsResult(request,permissions,grants);
        if (request==102) Ui.prefs(this).edit().putBoolean(ContactSearch.OPT_IN,
                grants.length>0 && grants[0]==PackageManager.PERMISSION_GRANTED).apply();
        if(request==REQUEST_SLEEP_BLUETOOTH&&grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED){
            android.content.SharedPreferences prefs=Ui.prefs(this);
            prefs.edit().putInt(SleepRadios.CONFIG,prefs.getInt(SleepRadios.CONFIG,0)|SleepRadios.BT).apply();
        }
        refresh();
    }

    private int readPanelDock() {
        return SidebarPlacement.normalize(Ui.prefs(this).getInt(SidebarPlacement.PREF,SidebarPlacement.DEFAULT));
    }

    private void showWebSearch(){showWebSearch(null);}
    private void showWebSearch(String target){
        Ui.Palette colors=new Ui.Palette(this);
        android.content.SharedPreferences prefs=Ui.prefs(this);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Ui.dp(this,20),Ui.dp(this,4),Ui.dp(this,20),0);
        Switch enabled=new Switch(this);
        enabled.setText("Offer web search when there are no local matches");
        enabled.setChecked(prefs.getBoolean(WebSearch.ENABLED,false));
        Ui.place(this,body,enabled,6);
        TextView engine=Ui.action(this,"Search engine: "+WebSearch.engine(prefs).label,false,colors);
        Ui.place(this,body,engine,6);
        engine.setOnClickListener(v->{
            WebSearchPolicy.Engine[] engines=WebSearchPolicy.Engine.values();
            String[] labels=new String[engines.length];
            for(int i=0;i<engines.length;i++)labels[i]=engines[i].label;
            new android.app.AlertDialog.Builder(this).setTitle("Search engine")
                    .setSingleChoiceItems(labels,WebSearch.engine(prefs).ordinal(),(d,i)->{
                        SettingsRollback.set(this,WebSearch.ENGINE,engines[i].id);
                        engine.setText("Search engine: "+engines[i].label);
                        d.dismiss();
                    }).setNegativeButton("Cancel",null).show();
        });
        TextView pickBrowser=Ui.action(this,"Choose default search browser",false,colors);
        pickBrowser.setOnClickListener(v->startActivity(new Intent(this,WebBrowserPickerActivity.class)));
        Ui.place(this,body,pickBrowser,6);
        TextView clearBrowser=Ui.action(this,"Clear default browser",false,colors);
        clearBrowser.setOnClickListener(v->{
            WebSearch.setBrowserDefault(this,null);
            Toast.makeText(this,"Search browser cleared. Android’s default is unchanged.",Toast.LENGTH_SHORT).show();
        });
        Ui.place(this,body,clearBrowser,6);
        Switch suggestions=new Switch(this);
        suggestions.setText("Online suggestions while typing");
        suggestions.setChecked(prefs.getBoolean(WebSearch.SUGGEST_ENABLED,false));
        suggestions.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean(WebSearch.SUGGEST_ENABLED,on).apply());
        Ui.place(this,body,suggestions,8);
        Ui.place(this,body,Ui.label(this,"When on, typed queries with no local matches are sent to the selected engine.",13,colors.sub),2);
        Switch account=new Switch(this);
        account.setText("Use browser account sessions");
        account.setChecked(prefs.getBoolean(WebSearch.ACCOUNT_SESSION,false));
        account.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean(WebSearch.ACCOUNT_SESSION,on).apply());
        Ui.place(this,body,account,8);
        Ui.place(this,body,Ui.label(this,"Off opens searches in a compatible private browser tab. EdgeSwitch never signs in or stores passwords.",13,colors.sub),2);
        Switch history=new Switch(this);
        history.setText("Save web searches in Recents");
        history.setChecked(WebRecents.enabled(this));
        Ui.place(this,body,history,8);
        Ui.place(this,body,Ui.label(this,"Shows saved searches in Recents and Search phone, including private-tab searches. Stored only on this device. Turning it off clears them.",13,colors.sub),2);
        TextView clearHistory=Ui.action(this,"Clear web Recents",false,colors);
        clearHistory.setOnClickListener(v->{
            WebRecents.clear(this);
            Toast.makeText(this,"Web Recents cleared.",Toast.LENGTH_SHORT).show();
        });
        Ui.place(this,body,clearHistory,5);
        history.setOnCheckedChangeListener((v,on)->WebRecents.toggle(this,on));
        enabled.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean(WebSearch.ENABLED,on).apply());
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);
        scroll.addView(body);
        new android.app.AlertDialog.Builder(this).setTitle("Web search").setView(scroll).setPositiveButton("Done",null).show();
        SettingsFinder.reveal(scroll,target);
    }

    private void showSearchHistory(){showSearchHistory(null);}
    private void showSearchHistory(String target) {
        Ui.Palette colors=new Ui.Palette(this);
        LinearLayout body=new LinearLayout(this);
        body.setPadding(Ui.dp(this,20),Ui.dp(this,6),Ui.dp(this,20),0);
        body.setOrientation(LinearLayout.VERTICAL);
        Ui.place(this,body,Ui.label(this,"Keeps your opted-in searches beyond Recents. Nothing is saved while typing. Use Search phone to find past queries.",14,colors.sub),8);
        for(boolean web:new boolean[]{true,false}){
            Switch toggle=new Switch(this);
            toggle.setText(web?"Keep web search history":"Keep phone search history");
            toggle.setChecked(SearchArchive.enabled(this,web));
            toggle.setOnCheckedChangeListener((v,on)->Ui.prefs(this).edit()
                    .putBoolean(web?SearchArchive.WEB_ENABLED:SearchArchive.PHONE_ENABLED,on).apply());
            Ui.place(this,body,toggle,6);
        }
        Ui.place(this,body,Ui.label(this,"History stays on this device, outside backups. Web history can include private-tab searches. Turning a switch off hides its entries and stops saving; clear to delete them.",13,colors.sub),8);
        TextView feedback=Ui.label(this,"",13,colors.sub);
        TextView clear=Ui.action(this,"Clear search history",false,colors);
        clear.setOnClickListener(v->new android.app.AlertDialog.Builder(this)
                .setTitle("Clear both search histories?")
                .setMessage("This deletes archived web and phone searches. The separate Recents list is unchanged.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Clear",(d,j)->{
                    clear.setEnabled(false);
                    SearchArchive.clear(this,ok->{
                        clear.setEnabled(true);
                        feedback.setText(ok?"Search history cleared.":"Couldn’t clear search history. Try again.");
                    });
                }).show());
        Ui.place(this,body,clear,8);
        Ui.place(this,body,feedback,8);
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);
        scroll.addView(body);
        new android.app.AlertDialog.Builder(this).setTitle("Search history").setView(scroll).setPositiveButton("Done",null).show();
        SettingsFinder.reveal(scroll,target);
    }

    private void showRecentLimit() {
        android.widget.NumberPicker picker=new android.widget.NumberPicker(this);
        picker.setMinValue(RecentLimit.MIN);
        picker.setMaxValue(RecentLimit.MAX);
        picker.setValue(AppLaunch.recentLimit(Ui.prefs(this)));
        picker.setWrapSelectorWheel(false);
        picker.setContentDescription("Number of recent items");
        android.widget.FrameLayout body=new android.widget.FrameLayout(this);
        body.addView(picker,new android.widget.FrameLayout.LayoutParams(-2,-2,android.view.Gravity.CENTER));
        new android.app.AlertDialog.Builder(this).setTitle("Recents limit").setView(body)
                .setNegativeButton("Cancel",null).setPositiveButton("Save",(dialog,which)->{
                    picker.clearFocus();
                    SettingsRollback.set(this,RecentLimit.PREF,picker.getValue());
                    refreshPanelSettings();
                }).show();
    }

    private void showPanelNotificationSettings(){
        boolean enabled=PanelNotifications.enabled(this);
        String state=!enabled?"Off":PanelNotifications.granted(this)?"On":"Waiting for Android Notification Access";
        new android.app.AlertDialog.Builder(this)
                .setTitle("Panel notification previews")
                .setMessage(state+"\n\nSee a badge beside apps with active notifications in the floating panel. Tap the badge, or hold an app and choose View notifications. Previews are not saved and do not turn on notification history.")
                .setNegativeButton("Close",null)
                .setNeutralButton(enabled?"Turn off":"Turn on",(dialog,which)->{
                    if(!PanelNotifications.set(this,!enabled)){
                        android.widget.Toast.makeText(this,"Could not change notification previews.",android.widget.Toast.LENGTH_LONG).show();
                    }else if(!enabled&&!PanelNotifications.granted(this))openPanelNotificationAccess();
                    else showPanelNotificationSettings();
                })
                .setPositiveButton(enabled?"Notification access":null,(dialog,which)->openPanelNotificationAccess())
                .show();
    }

    private void openPanelNotificationAccess(){
        try{startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}
        catch(RuntimeException unavailable){
            android.widget.Toast.makeText(this,"Open Android Settings and search for Notification access.",android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private void showPanelArrangement(){
        android.content.SharedPreferences prefs=Ui.prefs(this);
        String[] keys={PanelPreferences.BOTTOM_UP,PanelPreferences.SEARCH_BOTTOM,PanelPreferences.BUTTONS_TOP};
        String[] labels={"Search results: bottom to top","Search bar at the bottom","Bottom buttons at the top"};
        boolean[] selected=new boolean[keys.length];
        for(int i=0;i<keys.length;i++)selected[i]=prefs.getBoolean(keys[i],false);
        new android.app.AlertDialog.Builder(this).setTitle("Panel arrangement")
                .setMultiChoiceItems(labels,selected,(dialog,index,checked)->selected[index]=checked)
                .setNegativeButton("Cancel",null).setPositiveButton("Save",(dialog,which)->{
                    SettingsRollback.setArrangement(this,selected);
                }).show();
    }

    private void showSleepConnectivity(){
        android.content.SharedPreferences prefs=Ui.prefs(this);
        int mask=prefs.getInt(SleepRadios.CONFIG,0);
        boolean[] enabled=new boolean[SleepRadios.LABELS.length];
        for(int i=0;i<enabled.length;i++)enabled[i]=(mask&(1<<i))!=0;
        String explanation="Only while the screen is off and EdgeSwitch is asleep. "
                +"Mobile data and Bluetooth switched off by EdgeSwitch come back when the screen turns on. "
                +"Wi-Fi has its own screen-on switch. Shizuku must stay running; if it stops, "
                +"use Quick Settings to reconnect.";
        if(!SleepRadios.eligible())explanation="Only the primary device user can change these connections.";
        else if(!ShizukuEnable.allowed())explanation+=" Shizuku isn't ready. Open Device setup to connect it.";
        if(KeepLocationService.dataEnabled(this))explanation+=" Keep mobile data on is enabled, so mobile data is skipped by idle sleep until you turn that guard off.";
        if(SleepRadios.get(this).pending())explanation+=" A previous change still needs to be restored.";
        android.widget.LinearLayout contents=new android.widget.LinearLayout(this);
        contents.setOrientation(android.widget.LinearLayout.VERTICAL);
        contents.setPadding(Ui.dp(this,24),Ui.dp(this,8),Ui.dp(this,24),0);
        android.widget.TextView note=new android.widget.TextView(this);
        note.setText(explanation);
        contents.addView(note);
        for(int i=0;i<enabled.length;i++){
            final int index=i;
            android.widget.CheckBox toggle=new android.widget.CheckBox(this);
            toggle.setMinHeight(Ui.dp(this,48));
            toggle.setText(SleepRadios.LABELS[i]);
            toggle.setChecked(enabled[i]);
            toggle.setEnabled(SleepRadios.eligible());
            toggle.setOnCheckedChangeListener((view,checked)->enabled[index]=checked);
            contents.addView(toggle);
        }
        android.widget.CheckBox wifiWake=new android.widget.CheckBox(this);
        wifiWake.setText(SleepRadios.WIFI_WAKE_LABEL);
        wifiWake.setMinHeight(Ui.dp(this,48));
        wifiWake.setChecked(prefs.getBoolean(SleepRadios.WIFI_WAKE,false));
        wifiWake.setEnabled(SleepRadios.eligible());
        contents.addView(wifiWake);
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);
        scroll.addView(contents);
        new android.app.AlertDialog.Builder(this).setTitle("Connectivity during idle sleep")
                .setView(scroll).setNegativeButton("Cancel",null).setPositiveButton("Save",(dialog,which)->{
                    prefs.edit().putBoolean(SleepRadios.WIFI_WAKE,wifiWake.isChecked()).apply();
                    int selected=0;
                    for(int i=0;i<enabled.length;i++)if(enabled[i])selected|=1<<i;
                    if((selected&SleepRadios.BT)!=0&&!BluetoothRules.permitted(this)){
                        prefs.edit().putInt(SleepRadios.CONFIG,selected&~SleepRadios.BT).apply();
                        requestPermissions(new String[]{android.Manifest.permission.BLUETOOTH_CONNECT},REQUEST_SLEEP_BLUETOOTH);
                    }else prefs.edit().putInt(SleepRadios.CONFIG,selected).apply();
                }).show();
    }

    private int idleSleepIndex(){
        return SidebarIdle.selected(Ui.prefs(this).getInt(SidebarIdle.PREF,SidebarIdle.DEFAULT_MINUTES));
    }

    private void refreshPanelSettings() {
        idleSleep.setText("Idle sleep: "+SidebarIdle.LABELS[idleSleepIndex()]);
        recentLimit.setText("Recents: show up to "+AppLaunch.recentLimit(Ui.prefs(this)));
        String[] placements={"Left","Centre","Right"};
        panelDock.setText("Panel position: "+placements[readPanelDock()]);
        panelOpening.setText("Panel entrance: "+PanelEntrance.OPTIONS[Ui.panelEntrance(this)]);
        panelSpeed.setText("Panel entrance speed: "+PanelEntrance.SPEEDS[Ui.panelEntranceSpeed(this)-1]);
    }

    private void refreshMotion() {
        boolean reduce = Ui.prefs(this).getBoolean(Ui.REDUCE_MOTION,false);
        motion.setText(reduce ? "Reduce motion: On" : "Reduce motion: Off");
        for (TextView view : new TextView[]{enable,edge,notifications,enableMethod,motion,windows,panelDock,panelOpening,panelSpeed}) Ui.pressMotion(view);
    }

    private void refreshPanelMode(){
        int mode=PanelModes.selected(Ui.prefs(this));
        updatingPanelMode=true;
        compactPanel.setChecked(mode==PanelModes.COMPACT);
        updatingPanelMode=false;
        panelMode.setText("Panel mode: "+PanelModes.LABELS[mode]);
    }

    private void refresh() {
        boolean allowed = Settings.canDrawOverlays(this);
        refreshPanelSettings();
        refreshPanelMode();
        // A denied or revoked Android permission is independent of the in-app switch.
        keyboardOnLaunch.setChecked(Ui.prefs(this).getBoolean(Ui.KEYBOARD_ON_LAUNCH,false));
        panelBack.setChecked(Ui.prefs(this).getBoolean(PanelPreferences.BACK_NAVIGATION,true));
        showAppShortcuts.setChecked(PanelPreferences.showAppShortcuts(Ui.prefs(this)));
        pixelSwipe.setChecked(Ui.prefs(this).getBoolean(PixelSwipePolicy.PREF,true));
        updatingContactSwitch=true;
        contactSearch.setChecked(ContactSearch.allowed(this));
        if(!ContactSearch.allowed(this)) { ManualData.clearContacts(); AppLaunch.forgetContactHistory(this); }
        updatingContactSwitch=false;
        windows.setVisibility(FloatActivity.hasWindows(this) ? View.VISIBLE : View.GONE);
        summary.setText(SidebarService.running ? "Sidebar is on" : "Sidebar is off");
        if(!SidebarService.running||!GettingStarted.store(this).getBoolean(GettingStarted.TIPS,false))
            handleGuide.setVisibility(View.GONE);
        else if(GettingStarted.showTip(this,GettingStarted.HANDLE)){
            handleGuide.setVisibility(View.VISIBLE);
            GettingStarted.tipShown(this,GettingStarted.HANDLE);
        }
        enable.setVisibility(SidebarService.running ? View.GONE : View.VISIBLE);
        enable.setText(allowed ? "Start EdgeSwitch" : "Allow display over other apps");
        deviceAdminActive=EdgeSwitchAdmin.active(this);
        finder.refresh();
        edge.setText("Sidebar handle");
        enableMethod.setText("Frozen app launch method: "+EnableActivity.METHODS[EnableActivity.method(this)]);
        notifications.setVisibility(Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ? View.VISIBLE : View.GONE);
    }

    private void requestStop() {
        if(!SidebarService.running)return;
        if(EdgeSwitchAdmin.active(this)){
            new android.app.AlertDialog.Builder(this).setTitle("Device Admin is active")
                    .setMessage("Deactivate EdgeSwitch Device Admin before stopping the sidebar. You can do this in Android's Device admin apps settings or here with your confirmation.")
                    .setNegativeButton("Cancel",null)
                    .setPositiveButton("Manage Device Admin",(d,w)->EdgeSwitchAdmin.manage(this)).show();
            return;
        }
        HonorSidebarRecovery.manualStop(this);
        stopService(new Intent(this,SidebarService.class));
    }

    private void startSidebar(View unused) {
        if(SidebarService.running)return;
        Intent service = new Intent(this,SidebarService.class);
        try {
            if (!Settings.canDrawOverlays(this)) {
                Intent settings = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:" + getPackageName()));
                if (settings.resolveActivity(getPackageManager()) == null) settings.setData(null);
                startActivity(settings);
                return;
            }
            startForegroundService(service);
        } catch (RuntimeException ex) {
            Toast.makeText(this,"Could not start. Check Android’s display-over-apps setting.",Toast.LENGTH_LONG).show();
        }
    }
    private void openFloatingViewer(String action) { openFloatingViewer(action,null); }
    private void openFloatingViewer(String action,String target) {
        if(!Settings.canDrawOverlays(this)) {
            Toast.makeText(this,"Allow display over other apps to use the floating viewer.",Toast.LENGTH_LONG).show();
            try { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.fromParts("package",getPackageName(),null))); }
            catch (RuntimeException ignored) { }
            return;
        }
        try {
            Intent open=new Intent(this,SidebarService.class).setAction(action);
            if(target!=null)open.putExtra(SettingsFinder.TARGET,target);
            startForegroundService(open);
            if(target==null)finish();
        } catch(RuntimeException unavailable) {
            Toast.makeText(this,"Couldn’t open the floating EdgeSwitch viewer.",Toast.LENGTH_SHORT).show();
        }
    }

}
