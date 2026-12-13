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
    private TextView summary, enable, edge, notifications, rootOff, shizukuOff, windows;
    private TextView motion, iconPacks, panelDock, panelOpening, recentRoot, recentShizuku, recentLimit;
    private static final int REQUEST_RECENTS_SHIZUKU=671;
    private boolean requestingRecentShizuku;
    private Thread recentAccessWork;
    private final Shizuku.OnRequestPermissionResultListener recentPermission=(request,grant)->{
        if(request!=REQUEST_RECENTS_SHIZUKU)return;
        runOnUiThread(()->{
            if(!requestingRecentShizuku||isFinishing()||isDestroyed())return;
            requestingRecentShizuku=false;
            if(grant==PackageManager.PERMISSION_GRANTED)checkRecentShizuku();
            else recentAccessResult("Shizuku access wasn’t granted. You can still use regular Recents.");
        });
    };
    private Switch keyboardOnLaunch, contactSearch, pixelSwipe, compactPanel, panelBack;
    private boolean updatingContactSwitch;
    private final BroadcastReceiver state = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refresh(); }
    };

    private String renderedAppearance;
    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(Ui.themedContext(base));
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        Shizuku.addRequestPermissionResultListener(recentPermission);
        BackupActivity.recoverInterruptedRestore(this);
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
        int pad = Ui.dp(this,22);
        hero.setPadding(pad,pad,pad,pad);
        TextView eyebrow = Ui.label(this,"MULTITASKING",12,colors.onContainer);
        eyebrow.setLetterSpacing(.08f);
        Ui.emphasize(eyebrow);
        Ui.place(this,hero,eyebrow,0);
        TextView title = Ui.label(this,"EdgeSwitch",38,colors.onContainer);
        title.setAccessibilityHeading(true);
        Ui.emphasize(title);
        Ui.place(this,hero,title,8);
        Ui.place(this,hero,Ui.label(this,"Apps and Android settings, one tap from the edge.",16,colors.onContainer),4);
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
        enable.setOnClickListener(this::toggle);
        Ui.place(this,controls,enable,8);
        TextView appearance=Ui.action(this,"Appearance · themes, colors & styles",false,colors);
        appearance.setOnClickListener(v->startActivity(new Intent(this,AppearanceActivity.class)));
        Ui.place(this,controls,appearance,8);
        edge = Ui.action(this,"",false,colors);
        edge.setOnClickListener(v -> HandleSettings.show(this));
        Ui.place(this,controls,edge,8);
        panelDock=Ui.action(this,"",false,colors);
        panelDock.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
                .setTitle("Panel position")
                .setSingleChoiceItems(new String[]{"Left","Centre","Right"},readPanelDock(),(dialog,which)->{
                    Ui.prefs(this).edit().putInt(SidebarPlacement.PREF,which).apply();
                    dialog.dismiss();
                    refreshPanelSettings();
                }).setNegativeButton("Cancel",null).show());
        Ui.place(this,controls,panelDock,8);
        panelOpening=Ui.action(this,"",false,colors);
        panelOpening.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
                .setTitle("Panel entrance")
                .setSingleChoiceItems(new String[]{"Slide up from bottom","Slide down from top"},
                        Ui.prefs(this).getBoolean(PanelEntrance.FROM_TOP,false)?1:0,(dialog,which)->{
                            Ui.prefs(this).edit().putBoolean(PanelEntrance.FROM_TOP,which==1).apply();
                            dialog.dismiss();
                            refreshPanelSettings();
                        }).setNegativeButton("Cancel",null).show());
        Ui.place(this,controls,panelOpening,8);
        compactPanel = new Switch(this);
        compactPanel.setText("Compact panel");
        compactPanel.setTextColor(colors.text);
        compactPanel.setMinHeight(Ui.dp(this,48));
        compactPanel.setChecked(Ui.prefs(this).getBoolean(Ui.COMPACT_PANEL,false));
        compactPanel.setOnCheckedChangeListener((button,checked) ->
                Ui.prefs(this).edit().putBoolean(Ui.COMPACT_PANEL,checked).apply());
        Ui.place(this,controls,compactPanel,8);
        Ui.place(this,controls,Ui.label(this,
                "Open to Recents. Show the keyboard to search in the same panel.",13,colors.sub),0);
        recentLimit=Ui.action(this,"",false,colors);
        recentLimit.setOnClickListener(v->showRecentLimit());
        Ui.place(this,controls,recentLimit,8);
        TextView webSearch=Ui.action(this,"Web search",false,colors);
        webSearch.setOnClickListener(v->showWebSearch());
        Ui.place(this,controls,webSearch,8);
        TextView searchHistory=Ui.action(this,"Search history",false,colors);
        searchHistory.setOnClickListener(v->showSearchHistory());
        Ui.place(this,controls,searchHistory,8);
        TextView linkRouting=Ui.action(this,"Web and email link routing",false,colors);
        linkRouting.setOnClickListener(v->RouteSettings.show(this));
        Ui.place(this,controls,linkRouting,8);
        TextView declaredLinks=Ui.action(this,"Supported links",false,colors);
        declaredLinks.setOnClickListener(v->startActivity(new Intent(this,LinkSupportActivity.class)));
        Ui.place(this,controls,declaredLinks,8);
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
        Ui.place(this,controls,clearFileChoices,8);
        TextView descriptions=Ui.action(this,"App descriptions",false,colors);
        descriptions.setOnClickListener(v->startActivity(new Intent(this,AppDescriptionsActivity.class)));
        Ui.place(this,controls,descriptions,8);
        TextView enableRules=Ui.action(this,"Enable rules",false,colors);
        enableRules.setOnClickListener(v->startActivity(new Intent(this,EnableRulesActivity.class)));
        Ui.place(this,controls,enableRules,8);
        TextView autoFreeze=Ui.action(this,"Auto Freeze",false,colors);
        autoFreeze.setOnClickListener(v->startActivity(new Intent(this,AutoFreezeActivity.class)));
        Ui.place(this,controls,autoFreeze,8);
        Switch liveRecents=new Switch(this);
        liveRecents.setText("Live Recents");
        liveRecents.setTextColor(colors.text);
        liveRecents.setMinHeight(Ui.dp(this,48));
        liveRecents.setChecked(RecentTaskSnapshot.enabled(this));
        liveRecents.setOnCheckedChangeListener((button,checked)->{
            Ui.prefs(this).edit().putBoolean(RecentTaskSnapshot.ENABLED,checked).apply();
            updateRecentRoot();
        });
        Ui.place(this,controls,liveRecents,8);
        Ui.place(this,controls,Ui.label(this,
                "Show green dots and a running count with Shizuku. Root is optional. Off stops live checks and removes the extra Auto Freeze protection for live recents.",
                13,colors.sub),0);
        recentShizuku=Ui.action(this,"Set up Live Recents with Shizuku",true,colors);
        recentShizuku.setOnClickListener(v->askRecentShizuku());
        Ui.place(this,controls,recentShizuku,6);
        recentRoot=Ui.action(this,"Check Live Recents root access (optional)",false,colors);
        recentRoot.setOnClickListener(v->checkRecentRoot());
        Ui.place(this,controls,recentRoot,6);
        updateRecentRoot();

        keyboardOnLaunch = new Switch(this);
        keyboardOnLaunch.setText("Open keyboard on launch");
        keyboardOnLaunch.setTextColor(colors.text);
        keyboardOnLaunch.setMinHeight(Ui.dp(this,48));
        keyboardOnLaunch.setChecked(Ui.prefs(this).getBoolean(Ui.KEYBOARD_ON_LAUNCH,false));
        keyboardOnLaunch.setOnCheckedChangeListener((button,checked) ->
                Ui.prefs(this).edit().putBoolean(Ui.KEYBOARD_ON_LAUNCH,checked).apply());
        Ui.place(this,controls,keyboardOnLaunch,8);
        Ui.place(this,controls,Ui.label(this,
                "Focus search and show the keyboard when you open the sidebar.",13,colors.sub),0);
        panelBack = new Switch(this);
        panelBack.setText("Back returns to previous panel page");
        panelBack.setTextColor(colors.text);
        panelBack.setMinHeight(Ui.dp(this,48));
        panelBack.setChecked(Ui.prefs(this).getBoolean(PanelPreferences.BACK_NAVIGATION,true));
        panelBack.setOnCheckedChangeListener((button,checked) ->
                Ui.prefs(this).edit().putBoolean(PanelPreferences.BACK_NAVIGATION,checked).apply());
        Ui.place(this,controls,panelBack,8);
        Ui.place(this,controls,Ui.label(this,
                "Turn off to close EdgeSwitch with Android Back. On-screen Back buttons still work.",13,colors.sub),0);
        pixelSwipe = new Switch(this);
        pixelSwipe.setText("Swipe up to search in EdgeSwitch");
        pixelSwipe.setTextColor(colors.text);
        pixelSwipe.setMinHeight(Ui.dp(this,48));
        pixelSwipe.setChecked(Ui.prefs(this).getBoolean(PixelSwipePolicy.PREF, true));
        pixelSwipe.setOnCheckedChangeListener((button,checked) ->
                Ui.prefs(this).edit().putBoolean(PixelSwipePolicy.PREF,checked).apply());
        Ui.place(this,controls,pixelSwipe,8);
        Ui.place(this,controls,Ui.label(this,
                "Requires the Pixel Swipe Bridge. Turning this off keeps the search-bar tap working. No restart needed.",
                13,colors.sub),0);
        Switch startAtBoot = new Switch(this);
        startAtBoot.setText("Start sidebar after restart");
        startAtBoot.setTextColor(colors.text);
        startAtBoot.setMinHeight(Ui.dp(this,48));
        startAtBoot.setChecked(Ui.prefs(this).getBoolean(SidebarStartupReceiver.OPT_IN,false));
        startAtBoot.setOnCheckedChangeListener((button,checked) ->
                Ui.prefs(this).edit().putBoolean(SidebarStartupReceiver.OPT_IN,checked).apply());
        Ui.place(this,controls,startAtBoot,8);
        Ui.place(this,controls,Ui.label(this,
                "Show the sidebar handle after you unlock following a restart. Pixel Launcher search does not need this on.",
                13,colors.sub),0);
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
        Ui.place(this,controls,contactSearch,8);
        Ui.place(this,controls,Ui.label(this,
                "After enabling, tap Refresh in the sidebar to load phone contacts and supported chat actions. No messages are read.",
                13,colors.sub),0);
        TextView manageTags=Ui.action(this,"Manage tags",false,colors);
        manageTags.setOnClickListener(v->startActivity(new Intent(this,TagSettingsActivity.class)));
        Ui.pressMotion(manageTags);
        Ui.place(this,controls,manageTags,8);
        TextView savedShortcuts=Ui.action(this,"Add or manage saved shortcuts",false,colors);
        savedShortcuts.setOnClickListener(v->startActivity(new Intent(this,ShortcutCaptureActivity.class)));
        Ui.pressMotion(savedShortcuts);
        Ui.place(this,controls,savedShortcuts,8);
        iconPacks=Ui.action(this,"Icon pack",false,colors);
        iconPacks.setOnClickListener(v->IconPacks.choose(this));
        Ui.pressMotion(iconPacks);
        Ui.place(this,controls,iconPacks,8);
        TextView archive=Ui.action(this,"Notification import & archive",false,colors);
        archive.setOnClickListener(v->openFloatingViewer(SidebarService.OPEN_FROM_ARCHIVE));
        Ui.pressMotion(archive);
        Ui.place(this,controls,archive,8);
        TextView usage=Ui.action(this,getString(R.string.sidebar_usage),false,colors);
        usage.setOnClickListener(v->openFloatingViewer(SidebarService.OPEN_USAGE));
        Ui.pressMotion(usage);
        Ui.place(this,controls,usage,8);
        TextView backups=Ui.action(this,"Backup and restore",false,colors);
        backups.setOnClickListener(v->startActivity(new Intent(this,BackupActivity.class)));
        Ui.pressMotion(backups);
        Ui.place(this,controls,backups,8);
        TextView exportApps=Ui.action(this,"Export app list",false,colors);
        exportApps.setOnClickListener(v->exportAppList());
        Ui.place(this,controls,exportApps,8);
        Ui.place(this,controls,Ui.label(this,"Save app names, package IDs, versions and enabled or frozen status. Nothing is uploaded automatically.",13,colors.sub),2);

        TextView updates=Ui.action(this,"Check for updates",false,colors);
        updates.setOnClickListener(v->ReleaseUpdater.check(this));
        Ui.pressMotion(updates);
        Ui.place(this,controls,updates,8);
        notifications = Ui.action(this,"Allow sidebar notification (optional)",false,colors);
        notifications.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 33)
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},101);
        });
        Ui.place(this,controls,notifications,8);
        rootOff = Ui.action(this,"Turn off automatic enable with root",false,colors);
        rootOff.setOnClickListener(v -> {
            Ui.prefs(this).edit().remove(AppLaunch.ROOT_OPT_IN).apply();
            refresh();
        });
        Ui.place(this,controls,rootOff,8);
        shizukuOff = Ui.action(this,"Turn off automatic enable with Shizuku",false,colors);
        shizukuOff.setOnClickListener(v -> {
            Ui.prefs(this).edit().remove(ShizukuEnable.OPT_IN).apply();
            refresh();
        });
        Ui.place(this,controls,shizukuOff,8);
        motion = Ui.action(this,"",false,colors);
        motion.setOnClickListener(v -> {
            boolean reduce = !Ui.prefs(this).getBoolean(Ui.REDUCE_MOTION,false);
            Ui.prefs(this).edit().putBoolean(Ui.REDUCE_MOTION,reduce).apply();
            refreshMotion();
        });
        Ui.place(this,controls,motion,8);
        android.widget.Switch keepLive=new android.widget.Switch(this);
        keepLive.setText("Keep live windows running with screen off");
        keepLive.setTextColor(colors.text);
        keepLive.setMinHeight(Ui.dp(this,48));
        String liveKey=fr.neamar.kiss.freeform.FreeformOverlayService.KEEP_LIVE_SCREEN_OFF;
        keepLive.setChecked(Ui.prefs(this).getBoolean(liveKey,true));
        keepLive.setOnCheckedChangeListener((view,checked)->Ui.prefs(this).edit().putBoolean(liveKey,checked).apply());
        Ui.place(this,controls,keepLive,6);
        Ui.place(this,controls,Ui.label(this,"Windows stay where you left them either way. Turning this on keeps live previews active while locked and may use more battery. Audio depends on the app and Android.",13,colors.sub),5);
        windows = Ui.action(this,"Recover floating windows",false,colors);
        windows.setOnClickListener(v -> FloatActivity.recoverWindows(this));
        Ui.place(this,controls,windows,8);
        refreshMotion();
        Ui.place(this,controls,Ui.label(this,"How to use it",19,colors.text),26);
        Ui.place(this,controls,Ui.label(this,
                "• Tap the handle over any app. Hold and drag it to move it.\n• Search for apps or settings. Press Enter to open the top match, or hold a result for options.\n• Tap Refresh in the sidebar header to update searchable data. Recent updates when you open an item.\n• Tap an app under Disabled to enable and open it.\n• Stop the sidebar here or from its notification.",15,colors.sub),8);
        Ui.place(this,controls,Ui.label(this,
                "EdgeSwitch contacts GitHub only when you check for updates. It does not use an accessibility service or usage-history permission. Some secure screens hide overlays.",13,colors.sub),18);
        setContentView(page);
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
    @Override protected void onDestroy(){
        Shizuku.removeRequestPermissionResultListener(recentPermission);
        if(recentAccessWork!=null)recentAccessWork.interrupt();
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
        refresh();
    }

    private int readPanelDock() {
        return SidebarPlacement.normalize(Ui.prefs(this).getInt(SidebarPlacement.PREF,SidebarPlacement.DEFAULT));
    }

    private void showWebSearch(){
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
                        prefs.edit().putString(WebSearch.ENGINE,engines[i].id).apply();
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
    }

    private void showSearchHistory() {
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
                    Ui.prefs(this).edit().putInt(RecentLimit.PREF,picker.getValue()).apply();
                    refreshPanelSettings();
                }).show();
    }

    private void refreshPanelSettings() {
        recentLimit.setText("Recents: show up to "+AppLaunch.recentLimit(Ui.prefs(this)));
        String[] placements={"Left","Centre","Right"};
        panelDock.setText("Panel position: "+placements[readPanelDock()]);
        panelOpening.setText(Ui.prefs(this).getBoolean(PanelEntrance.FROM_TOP,false)
                ? "Panel entrance: From top" : "Panel entrance: From bottom");
    }

    private void refreshMotion() {
        boolean reduce = Ui.prefs(this).getBoolean(Ui.REDUCE_MOTION,false);
        motion.setText(reduce ? "Reduce motion: On" : "Reduce motion: Off");
        for (TextView view : new TextView[]{enable,edge,notifications,rootOff,motion,windows,panelDock,panelOpening}) Ui.pressMotion(view);
    }

    private void refresh() {
        boolean allowed = Settings.canDrawOverlays(this);
        refreshPanelSettings();
        compactPanel.setChecked(Ui.prefs(this).getBoolean(Ui.COMPACT_PANEL,false));
        // A denied or revoked Android permission is independent of the in-app switch.
        keyboardOnLaunch.setChecked(Ui.prefs(this).getBoolean(Ui.KEYBOARD_ON_LAUNCH,false));
        panelBack.setChecked(Ui.prefs(this).getBoolean(PanelPreferences.BACK_NAVIGATION,true));
        pixelSwipe.setChecked(Ui.prefs(this).getBoolean(PixelSwipePolicy.PREF,true));
        updatingContactSwitch=true;
        contactSearch.setChecked(ContactSearch.allowed(this));
        if(!ContactSearch.allowed(this)) { ManualData.clearContacts(); AppLaunch.forgetContactHistory(this); }
        updatingContactSwitch=false;
        windows.setVisibility(FloatActivity.hasWindows(this) ? View.VISIBLE : View.GONE);
        summary.setText(SidebarService.running ? "Sidebar is on" : "Sidebar is off");
        enable.setText(SidebarService.running ? "Stop sidebar" : allowed ? "Start sidebar" : "Allow display over other apps");
        edge.setText("Sidebar handle");
        shizukuOff.setVisibility(Ui.prefs(this).getBoolean(ShizukuEnable.OPT_IN,false)
                ? View.VISIBLE : View.GONE);
        rootOff.setVisibility(Ui.prefs(this).getBoolean(AppLaunch.ROOT_OPT_IN,false) ? View.VISIBLE : View.GONE);
        notifications.setVisibility(Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ? View.VISIBLE : View.GONE);
    }

    private void toggle(View unused) {
        Intent service = new Intent(this,SidebarService.class);
        if (SidebarService.running) { stopService(service); return; }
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
    private void openFloatingViewer(String action) {
        if(!Settings.canDrawOverlays(this)) {
            Toast.makeText(this,"Allow display over other apps to use the floating viewer.",Toast.LENGTH_LONG).show();
            try { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.fromParts("package",getPackageName(),null))); }
            catch (RuntimeException ignored) { }
            return;
        }
        try {
            startForegroundService(new Intent(this,SidebarService.class).setAction(action));
            finish();
        } catch(RuntimeException unavailable) {
            Toast.makeText(this,"Couldn’t open the floating EdgeSwitch viewer.",Toast.LENGTH_SHORT).show();
        }
    }

}
