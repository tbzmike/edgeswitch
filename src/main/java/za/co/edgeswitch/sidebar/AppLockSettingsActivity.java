package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Authenticated setup with a searchable activity browser. No target app is started or inspected. */
public final class AppLockSettingsActivity extends Activity {
    private static final int PICK_LOCK_BACKGROUND=892;
    private FreezerDeviceAuth auth;
    private boolean unlocked,resumed,authSuccess;
    private int page,scanEpoch;
    private String browserPackage,browserLabel,packageQuery="";
    private Ui.Palette colors;
    private LinearLayout layout;
    private ListView list;
    private EditText search;
    private final ArrayList<Row> all=new ArrayList<>(),visible=new ArrayList<>();
    private Thread scan;
    private boolean registered;
    private final BroadcastReceiver screenOff=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){forget();draw();}
    };
    private static final class Row {
        final String key,label,subtitle,searchTerms;
        final boolean selectable,hasChildren;
        Row(String k,String l,String s){this(k,l,s,true,"");}
        Row(String k,String l,String s,boolean selectable,String terms){this(k,l,s,selectable,terms,false);}
        Row(String k,String l,String s,boolean selectable,String terms,boolean children){
            key=k;label=l;subtitle=s;this.selectable=selectable;hasChildren=children;
            searchTerms=searchForm(l+" "+k+" "+s+" "+terms);
        }
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        auth=new FreezerDeviceAuth(this,true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if(Build.VERSION.SDK_INT>=31)getWindow().setHideOverlayWindows(true);
        if(Build.VERSION.SDK_INT>=33)setRecentsScreenshotEnabled(false);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(screenOff,new IntentFilter(Intent.ACTION_SCREEN_OFF),Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(screenOff,new IntentFilter(Intent.ACTION_SCREEN_OFF));
        registered=true;draw();
    }
    @Override protected void onResume(){
        super.onResume();resumed=true;
        if(authSuccess&&auth.ready()){authSuccess=false;unlocked=true;}
        draw();
    }
    @Override protected void onStop(){
        if(auth!=null)auth.cancelCustom();
        resumed=false;
        // Protect the settings window again before it leaves the foreground.
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if(!auth.pending()){forget();draw();}
        super.onStop();
    }
    private boolean allowed(){return unlocked&&resumed&&auth.ready()&&!isFinishing()&&!isDestroyed();}
    private void forget(){unlocked=false;authSuccess=false;page=0;browserPackage=null;browserLabel=null;packageQuery="";cancelScan();}
    private void cancelScan(){scanEpoch++;if(scan!=null){scan.interrupt();scan=null;}}
    private void unlock(){
        auth.start("Unlock App Lock settings",ok->{
            authSuccess=ok;
            if(ok&&resumed&&auth.ready()){authSuccess=false;unlocked=true;draw();}
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==PICK_LOCK_BACKGROUND){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null&&"content".equals(data.getData().getScheme())){
                android.net.Uri chosen=data.getData();
                auth.start("Confirm App Lock background",ok->{
                    if(!ok||!auth.ready())return;
                    Context app=getApplicationContext();
                    new Thread(()->{
                        boolean saved=AppLockAppearance.save(app,chosen);
                        runOnUiThread(()->{
                            if(isDestroyed()||isFinishing())return;
                            Toast.makeText(this,saved?"App Lock background saved locally.":"Could not save the selected image.",Toast.LENGTH_LONG).show();
                            forget();draw();
                        });
                    },"AppLock-background").start();
                });
            }
            return;
        }
        auth.result(request,result);
    }
    @Override protected void onDestroy(){
        cancelScan();if(registered)unregisterReceiver(screenOff);auth.destroy();super.onDestroy();
    }
    private void frame(){
        colors=new Ui.Palette(this);layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,14);layout.setPadding(pad,pad,pad,pad);layout.setBackgroundColor(colors.bg);
        if(Build.VERSION.SDK_INT>=30)layout.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            layout.setPadding(pad+bars.left,pad+bars.top,pad+bars.right,pad+bars.bottom);return insets;
        });
    }
    private void heading(LinearLayout target,String title){
        TextView view=Ui.label(this,title,24,colors.text);Ui.emphasize(view);Ui.place(this,target,view,4);
    }
    private void action(LinearLayout target,String label,boolean primary,Runnable run){
        TextView v=Ui.action(this,label,primary,colors);v.setOnClickListener(w->run.run());Ui.place(this,target,v,8);
    }
    private void text(LinearLayout target,String value){Ui.place(this,target,Ui.label(this,value,14,colors.sub),6);}
    private void draw(){
        if(isFinishing()||isDestroyed())return;
        // This is our own authenticated catalogue, not another app's screen.
        // Its rows and checkmarks can be captured for support and review.
        // Authentication, settings, recents thumbnails, and any custom password dialog
        // keep their independent protections.
        if(allowed()&&page!=0)getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        cancelScan();frame();
        if(!unlocked){heading(layout,"App Lock settings locked");
            text(layout,AppLockPassword.configured(this)?"Enter the separate App Lock password to view or change protection rules.":"Authenticate with your phone's enrolled biometrics or screen lock to view or change protected apps and features.");
            action(layout,"Unlock App Lock settings",true,this::unlock);action(layout,"Back",false,this::finish);
            setContentView(layout);return;}
        if(page!=0){drawBrowser();return;}
        ScrollView scroll=new ScrollView(this);scroll.addView(layout);setContentView(scroll);
        heading(layout,"App Lock");
        heading(layout,"Authentication");
        boolean custom=AppLockPassword.configured(this);
        text(layout,custom?"Custom App Lock password is active. All App Lock authentication uses it instead of phone credentials. Existing trusted contexts and re-entry grace remain as configured.":"Use your phone's authentication or set a separate App Lock password. Android credentials are still required to use App Lock.");
        action(layout,custom?"Change custom App Lock password":"Set custom App Lock password",true,()->{
            if(allowed())AppLockPassword.change(this,this::allowed,()->{forget();draw();});
        });
        if(custom)action(layout,"Return to phone authentication",false,()->{
            if(!allowed())return;
            new android.app.AlertDialog.Builder(this).setTitle("Remove custom App Lock password?")
                .setMessage("App Lock will return to your existing phone authentication preferences.")
                .setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->{
                    if(allowed()&&AppLockPassword.remove(this)){forget();draw();}
                }).show();
        });
        boolean on=AppLockConfig.enabled(this),ready=AppLockService.ready(this),secure=AppLockConfig.secure(this);
        text(layout,on?(ready&&secure?"Protection active when selected apps or activities appear.":"Protection paused: device authentication or Accessibility access is unavailable.")
                :"Protection is off. Saved rules are kept until you enable it.");
        switchRow("Enable App Lock",on,value->{
            if(!allowed())return;
            if(value&&!ready){
                new android.app.AlertDialog.Builder(this).setTitle("Allow App Lock accessibility")
                    .setMessage("Turn on EdgeSwitch App Lock in Android Accessibility. It observes only foreground package and activity names to challenge selected apps. It never reads screen contents. Return here and enable App Lock.")
                    .setNegativeButton("Not now",(d,w)->draw()).setPositiveButton("Open Accessibility settings",(d,w)->openAccess()).show();draw();return;
            }
            AppLockConfig.prefs(this).edit().putBoolean(AppLockConfig.ENABLED,value).apply();draw();
        });
        action(layout,ready?"Accessibility access: Connected":"Connect App Lock accessibility",false,this::openAccess);
        text(layout,"When granted, EdgeSwitch checks foreground activity events from the launcher, Recents and app shortcuts. No screen text or messages are retrieved, saved or sent. There is no polling.");
        switchRow("Advanced mode",AppLockConfig.advanced(this),value->{
            if(!allowed())return;AppLockConfig.prefs(this).edit().putBoolean(AppLockConfig.ADVANCED,value).apply();draw();
        });
        switchRow("Automatically lock newly installed apps",AppLockConfig.newAppsEnabled(this),value->{
            if(allowed()){AppLockConfig.setNewAppsEnabled(this,value);draw();}
        });
        text(layout,"Only genuinely new eligible user apps are added as whole-app rules. Existing apps and updates are not added. This setting does not enable protection by itself.");
        action(layout,"Choose whole apps ("+AppLockConfig.apps(this).size()+")",true,()->{if(allowed()){page=1;draw();}});
        text(layout,"Standard locks eligible downloaded apps. Advanced also includes supported ordinary preinstalled apps.");
        if(AppLockConfig.advanced(this)){
            action(layout,"Activity Browser ("+AppLockConfig.features(this).size()+" rules)",true,()->{if(allowed()){page=2;packageQuery="";draw();}});
            text(layout,"Pick individual declared activities from eligible apps, including supported built-in gallery, calculator and music apps. Turning Advanced off pauses these system-app and activity rules without deleting them.");
            switchRow("Experimental exact screen-header lock",AppLockLockHeadersOn(),value->{
                if(!allowed())return;
                if(value&&!AppLockScreenService.ready(this)){
                    new android.app.AlertDialog.Builder(this).setTitle("Optional screen-header access")
                        .setMessage("Use a second Accessibility service only if you want to mark a specific screen within a shared Activity. It queries only the header view ID you choose in that exact app/activity and saves a device-local digest, never the plaintext. Duplicate or inaccessible headers cannot be distinguished. Return here after enabling the service, then turn this switch on.")
                        .setNegativeButton("Cancel",(d,w)->draw()).setPositiveButton("Open Accessibility settings",(d,w)->openAccess()).show();draw();return;
                }
                AppLockConfig.prefs(this).edit().putBoolean(AppLockScreenRules.ENABLED,value).apply();draw();
            });
            action(layout,AppLockScreenService.ready(this)?"Screen-header access: Connected":"Connect optional screen-header access",false,this::openAccess);
            if(AppLockLockHeadersOn()&&!AppLockScreenService.ready(this))text(layout,"Marked screen rules are paused until optional screen-header access is connected.");
            action(layout,"Manage marked screen rules ("+AppLockScreenRules.rules(this).size()+")",false,this::markedRules);
            text(layout,"To mark a screen, open the activity’s Options button in Activity Browser and choose Mark a particular screen. Open that app, navigate to the selected activity and tap Mark screen header. EdgeSwitch suggests only visible header resource names (not their contents); choose one if several are offered. Headers that are identical, hidden or changed by an app update cannot be guaranteed unique.");

        }
        switchRow("Hide notifications in EdgeSwitch from protected apps",AppLockConfig.prefs(this).getBoolean(AppLockConfig.HIDE_NOTIFICATIONS,true),value->{
            if(allowed())AppLockConfig.prefs(this).edit().putBoolean(AppLockConfig.HIDE_NOTIFICATIONS,value).apply();
        });
        text(layout,"Only EdgeSwitch notification archive and panel entries are hidden; Android’s own notifications cannot be reliably hidden by this control.");
        action(layout,"Lock controls and authentication history",false,()->{
            if(allowed())startActivity(new Intent(this,AppLockControlsActivity.class));
        });
        action(layout,"Trusted locations and devices",false,()->{
            if(allowed())startActivity(new Intent(this,AppLockTrustActivity.class));
        });
        action(layout,"Back up or restore lock rules",false,()->{
            if(allowed())startActivity(new Intent(this,AppLockBackupActivity.class));
        });
        switchRow("Use enrolled biometrics when available",AppLockConfig.prefs(this).getBoolean(AppLockConfig.USE_BIOMETRICS,true),value->{
            if(allowed())AppLockConfig.prefs(this).edit().putBoolean(AppLockConfig.USE_BIOMETRICS,value).apply();
        });
        text(layout,"When the custom password is not configured, Android 11 and newer use your available enrolled face/fingerprint or phone PIN, pattern or password through the Android prompt. Older versions use compatible device credentials. EdgeSwitch never sees them. Use Options beside a selected activity or app to choose its authentication and re-entry grace period. Screen off always re-locks.");
        switchRow("Advanced detection with already-authorized Shizuku",AppLockDetection.enabled(this),value->{
            if(allowed())AppLockConfig.prefs(this).edit().putBoolean(AppLockDetection.ENABLED,value).apply();
        });
        text(layout,AppLockDetection.diagnostics(this,ready));
        heading(layout,"Lock screen appearance");
        action(layout,"Theme · "+AppLockAppearance.THEMES[AppLockAppearance.theme(this)],false,()->{
            if(!allowed())return;
            new android.app.AlertDialog.Builder(this).setTitle("App Lock theme")
                .setSingleChoiceItems(AppLockAppearance.THEMES,AppLockAppearance.theme(this),(d,w)->{
                    if(allowed())AppLockAppearance.setTheme(this,w);d.dismiss();draw();
                }).setNegativeButton("Cancel",null).show();
        });
        action(layout,AppLockAppearance.hasPhoto(this)?"Replace lock-screen background":"Choose lock-screen background",false,()->{
            if(!allowed())return;
            try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),PICK_LOCK_BACKGROUND);}
            catch(RuntimeException unavailable){Toast.makeText(this,"Android image picker unavailable",Toast.LENGTH_LONG).show();}
        });
        if(AppLockAppearance.hasPhoto(this))action(layout,"Remove lock-screen background",false,()->{
            if(allowed()){AppLockAppearance.clearPhoto(this);draw();}
        });
        text(layout,"The background is an optional reduced local copy, used only on EdgeSwitch's clearly labelled lock screen. Android's biometric prompt keeps its native appearance. No original URI or metadata is saved; the image is visible while App Lock asks for authentication.");
        heading(layout,"Important limitations");
        text(layout,"Android third-party App Lock is best effort: it reacts after the foreground event, not before an app draws; Recents snapshots, notifications, split screen and apps that do not expose a distinct Activity can reveal content. Android Settings, administrator, installer, permissions, emergency, home, dialer and keyboard remain outside App Lock. Disabling Accessibility or force-stopping EdgeSwitch disables external-app protection. Use an app's own security for sensitive data. WhatsApp chats commonly share one Activity. The optional exact screen-header marker can distinguish only uniquely exposed headers; use WhatsApp's native Chat Lock for reliable individual chat protection.");
        action(layout,"Back",false,this::finish);
    }
    private void switchRow(String label,boolean checked,java.util.function.Consumer<Boolean> change){
        Switch s=new Switch(this);s.setText(label);s.setTextColor(colors.text);s.setMinHeight(Ui.dp(this,48));s.setChecked(checked);
        s.setOnCheckedChangeListener((v,on)->change.accept(on));Ui.place(this,layout,s,8);
    }
    private void openAccess(){
        if(!allowed())return;
        try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}catch(RuntimeException unavailable){Toast.makeText(this,"Open Android Accessibility in Settings",Toast.LENGTH_LONG).show();}
    }
    private void drawBrowser(){
        final int viewPage=page;
        heading(layout,page==1?"Choose whole apps":page==2?"Activity Browser · Choose app":"Activity Browser · "+browserLabel);
        text(layout,page==3?"Tap or check an eligible activity to select or deselect it. Long press selects it. Multiple rules may be checked. Read-only entries cannot be protected. No activity is launched.":page==2?"Tap an app to browse its activities. Long press or check its box to protect the whole app; tapping an app without activities selects it. Check multiple eligible items. Read-only entries can be browsed but not protected.":"Tap or check eligible apps to protect them. Check multiple items. Read-only items cannot be protected.");
        search=new EditText(this);search.setSingleLine(true);search.setTextColor(colors.text);search.setHintTextColor(colors.sub);
        search.setHint(page==3?"Search activity name or class":"Search app or package");
        search.setContentDescription(page==3?"Search activity name or class":"Search app or package");
        Ui.place(this,layout,search,6);
        list=new ListView(this);list.setDividerHeight(Ui.dp(this,1));list.setAdapter(adapter);
        layout.addView(list,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));
        TextView empty=Ui.label(this,"Loading…",14,colors.sub);list.setEmptyView(empty);layout.addView(empty);
        action(layout,"Back",false,this::browserBack);
        setContentView(layout);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){filter();}
            public void afterTextChanged(Editable e){}
        });
        all.clear();visible.clear();adapter.notifyDataSetChanged();
        if(viewPage==2&&!packageQuery.isEmpty())search.setText(packageQuery);
        final int epoch=scanEpoch;final String pkg=browserPackage;
        scan=new Thread(()->{
            ArrayList<Row> rows=viewPage==3?activityRows(pkg):appRows();
            if(Thread.currentThread().isInterrupted())return;
            runOnUiThread(()->{if(epoch==scanEpoch&&page==viewPage&&allowed()){
                all.clear();all.addAll(rows);empty.setText("No matching items.");filter();
            }});
        },"AppLockBrowser");scan.start();
    }
    private static final String ADMIN_INFO="@system-managed-device-admin";
    private static String safeLabel(PackageItemInfo item,PackageManager pm,String fallback){
        try{
            CharSequence label=item.loadLabel(pm);
            if(label!=null){String clean=label.toString().replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]"," ").trim();if(!clean.isEmpty())return clean;}
        }catch(RuntimeException ignored){}
        return fallback;
    }
    private static String activityLabel(ActivityInfo a,PackageManager pm){
        String simple=a.name.substring(a.name.lastIndexOf('.')+1);
        return a.nonLocalizedLabel!=null||a.labelRes!=0?safeLabel(a,pm,simple):simple;
    }
    private ArrayList<Row> appRows(){
        ArrayList<Row> rows=new ArrayList<>();PackageManager pm=getPackageManager();
        Set<String> excluded=AppLockConfig.excluded(this),launchers=new HashSet<>(),seen=new HashSet<>();
        boolean advanced=AppLockConfig.advanced(this);
        try{for(ResolveInfo r:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),AppLaunch.MATCH_INACTIVE)){
            if(r.activityInfo!=null)launchers.add(r.activityInfo.packageName);
        }}catch(RuntimeException ignored){}
        // Use the same installed-package visibility as the launcher and existing inventory.
        // No extra shell queries, privilege changes, target starts, or enforcement changes.
        try{
            for(PackageInfo info:pm.getInstalledPackages(AppLaunch.MATCH_INACTIVE|(advanced?PackageManager.GET_ACTIVITIES:0))){
                if(Thread.currentThread().isInterrupted())break;
                String pkg=info.packageName;ApplicationInfo a=info.applicationInfo;
                if(pkg==null||!seen.add(pkg)||a==null||(a.flags&ApplicationInfo.FLAG_INSTALLED)==0)continue;
                boolean launcher=launchers.contains(pkg),eligible=launcher&&AppLockConfig.eligible(this,pkg,excluded);
                if(!advanced&&!eligible)continue;
                boolean system=AppLockConfig.preinstalled(a),disabled=false;
                try{disabled=AppLaunch.isDisabled(pm,a);}catch(RuntimeException ignored){}
                String reason=eligible?"":excluded.contains(pkg)||system?" · Read-only · System-managed or protected":!launcher?" · Read-only · No launcher activity":" · Read-only · Not eligible for protection";
                String subtitle=pkg+(system?" · Built-in app":" · User app")+(disabled?" · Disabled/frozen":" · Enabled")+(!launcher?" · No launcher":"")+reason;
                StringBuilder terms=new StringBuilder();
                if(advanced&&info.activities!=null)for(ActivityInfo activity:info.activities){
                    if(Thread.currentThread().isInterrupted())break;
                    if(activity.name!=null)terms.append(' ').append(activity.name).append(' ').append(activityLabel(activity,pm));
                }
                rows.add(new Row(pkg,safeLabel(a,pm,pkg),subtitle,eligible,terms.toString(),info.activities!=null&&info.activities.length>0));
            }
        }catch(RuntimeException ignored){}
        if(advanced)rows.add(new Row(ADMIN_INFO,"Device admin apps","Android security · System-managed, not lockable",false,"device administration"));
        rows.sort(Comparator.comparing((Row r)->r.label.toLowerCase(Locale.ROOT)).thenComparing(r->r.key));return rows;
    }
    private ArrayList<Row> activityRows(String pkg){
        ArrayList<Row> rows=new ArrayList<>();PackageManager pm=getPackageManager();
        boolean eligible=AppLockConfig.eligible(this,pkg,AppLockConfig.excluded(this));
        Set<String> seen=new HashSet<>();
        try{
            PackageInfo info=pm.getPackageInfo(pkg,PackageManager.GET_ACTIVITIES|AppLaunch.MATCH_INACTIVE);
            if(info.activities!=null)for(ActivityInfo a:info.activities){
                if(Thread.currentThread().isInterrupted())break;
                if(a.name==null)continue;
                String k=AppLockPolicy.feature(pkg,a.name);
                if(k==null||!seen.add(k))continue;
                boolean alias=a.targetActivity!=null,enabled=false;
                try{enabled=AppLaunch.isLauncherComponentEnabled(pm,a);}catch(RuntimeException ignored){}
                boolean selectable=eligible&&!alias&&enabled;
                String reason=!eligible?" · Read-only · Package not eligible for protection":alias?" · Read-only · Alias of "+a.targetActivity:!enabled?" · Read-only · Disabled activity":"";
                rows.add(new Row(k,activityLabel(a,pm),pkg+" · "+a.name+(a.exported?" · Exported":" · Internal")+(enabled?"":" · Disabled")+reason,selectable,a.targetActivity==null?"":a.targetActivity));
            }
        }catch(PackageManager.NameNotFoundException|RuntimeException ignored){}
        rows.sort(Comparator.comparing((Row r)->r.label.toLowerCase(Locale.ROOT)).thenComparing(r->r.key));return rows;
    }
    private static String searchForm(String value){
        // Match labels and class names such as ConnectedDevices, AppInfo, and
        // AccessibilitySettings even when the query includes spaces or punctuation.
        return value.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");
    }
    private void filter(){
        if(search==null)return;String q=searchForm(search.getText().toString());
        visible.clear();for(Row row:all)if(row.searchTerms.contains(q))visible.add(row);
        adapter.notifyDataSetChanged();
    }
    private final BaseAdapter adapter=new BaseAdapter(){
        @Override public int getCount(){return visible.size();}
        @Override public Row getItem(int p){return visible.get(p);}
        @Override public long getItemId(int p){return p;}
        @Override public View getView(int p,View old,ViewGroup parent){
            Row row=getItem(p);LinearLayout cell=new LinearLayout(AppLockSettingsActivity.this);cell.setOrientation(LinearLayout.HORIZONTAL);cell.setGravity(Gravity.CENTER_VERTICAL);
            int pad=Ui.dp(AppLockSettingsActivity.this,8);cell.setPadding(pad,pad,pad,pad);
            LinearLayout labels=new LinearLayout(AppLockSettingsActivity.this);labels.setOrientation(LinearLayout.VERTICAL);
            labels.addView(Ui.label(AppLockSettingsActivity.this,row.label,16,colors.text));
            labels.addView(Ui.label(AppLockSettingsActivity.this,row.subtitle,12,colors.sub));cell.addView(labels,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
            final int rowPage=page;
            final boolean expandable=rowPage==2&&row.hasChildren;
            if(expandable){
                TextView arrow=Ui.label(AppLockSettingsActivity.this,"›",22,colors.sub);
                arrow.setContentDescription("Browse activities in "+row.label);
                cell.addView(arrow,new LinearLayout.LayoutParams(Ui.dp(AppLockSettingsActivity.this,24),ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            if(row.selectable){
                final String pref=rowPage==3?AppLockConfig.FEATURES:AppLockConfig.APPS;
                CheckBox box=new CheckBox(AppLockSettingsActivity.this);
                box.setChecked(selected(pref,row.key));
                box.setContentDescription("Protect "+row.label+" "+row.subtitle);
                // A visible independent checkbox always affects only the row, never its children.
                cell.addView(box,new LinearLayout.LayoutParams(Ui.dp(AppLockSettingsActivity.this,48),Ui.dp(AppLockSettingsActivity.this,48)));
                TextView menu=Ui.action(AppLockSettingsActivity.this,"⋮",false,colors);
                menu.setContentDescription("Options for "+row.label+" "+row.subtitle);
                cell.addView(menu,new LinearLayout.LayoutParams(Ui.dp(AppLockSettingsActivity.this,44),Ui.dp(AppLockSettingsActivity.this,48)));
                Runnable refreshMenu=()->menu.setVisibility(box.isChecked()||(rowPage==3&&AppLockScreenRules.enabled(AppLockSettingsActivity.this))?View.VISIBLE:View.INVISIBLE);
                refreshMenu.run();
                menu.setOnClickListener(v->showRowOptions(row,rowPage,box.isChecked()));
                box.setOnCheckedChangeListener((v,on)->{
                    if(!allowed()||page!=rowPage||!setSelection(row,rowPage,pref,on)){
                        boolean actual=selected(pref,row.key);
                        if(box.isChecked()!=actual)box.setChecked(actual);
                    }
                    refreshMenu.run();
                });
                cell.setOnClickListener(v->{
                    if(!allowed()||page!=rowPage)return;
                    if(expandable)expand(row);else box.toggle();
                });
                cell.setOnLongClickListener(v->{
                    if(allowed()&&page==rowPage){
                        // Holding an item selects it; it never opens a target or
                        // accidentally removes a rule that was already selected.
                        if(rowPage==1&&box.isChecked())showRowOptions(row,rowPage,true);
                        else box.setChecked(true);
                    }
                    return true;
                });
            }else if(expandable){
                // Browsing remains available; the inline row status is enough.
                cell.setOnClickListener(v->{if(allowed()&&page==rowPage)expand(row);});
                cell.setOnLongClickListener(v->true);
            } // Non-selectable leaves have no action or warning popup.
            return cell;
        }
    };
    private boolean selected(String pref,String key){
        return (AppLockConfig.APPS.equals(pref)?AppLockConfig.apps(this):AppLockConfig.features(this)).contains(key);
    }
    private boolean setSelection(Row row,int rowPage,String pref,boolean on){
        if(!allowed()||!row.selectable||page!=rowPage)return false;
        if(on){
            String pkg=row.key;
            if(rowPage==3){
                int slash=row.key.indexOf('/');if(slash<=0)return false;
                pkg=row.key.substring(0,slash);
                try{
                    ActivityInfo activity=getPackageManager().getActivityInfo(
                        new ComponentName(pkg,row.key.substring(slash+1)),AppLaunch.MATCH_INACTIVE);
                    if(activity.targetActivity!=null||!AppLaunch.isLauncherComponentEnabled(getPackageManager(),activity))return false;
                }catch(PackageManager.NameNotFoundException|RuntimeException e){return false;}
            }
            if(!AppLockConfig.eligible(this,pkg,AppLockConfig.excluded(this)))return false;
        }
        AppLockConfig.toggle(this,pref,row.key,on);return true;
    }
    private void expand(Row row){
        if(!allowed()||page!=2||!row.hasChildren)return;
        String query=search==null?"":search.getText().toString();
        packageQuery=query;
        boolean activityMatch=!searchForm(row.label+" "+row.key+" "+row.subtitle).contains(searchForm(query));
        browserPackage=row.key;browserLabel=row.label;page=3;draw();
        if(activityMatch&&search!=null)search.setText(query);
    }
    private void showRowOptions(Row row,int rowPage,boolean checked){
        if(!allowed()||page!=rowPage||!row.selectable)return;
        if(rowPage==3&&AppLockScreenRules.enabled(this)){
            ArrayList<String> entries=new ArrayList<>();
            if(checked)entries.add("Individual rule options");
            entries.add("Mark a particular screen (experimental)");
            new android.app.AlertDialog.Builder(this).setTitle(row.label)
                .setItems(entries.toArray(new String[0]),(d,w)->{
                    if(entries.get(w).startsWith("Mark"))markScreen(row);else options(row);
                }).show();
        }else if(checked)options(row);
    }
    private void browserBack(){
        if(page==3)page=2;else {page=0;packageQuery="";}
        draw();
    }
    private boolean AppLockLockHeadersOn(){return AppLockConfig.prefs(this).getBoolean(AppLockScreenRules.ENABLED,false);}
    private void markScreen(Row row){
        if(!allowed()||!AppLockScreenService.ready(this)||!AppLockService.ready(this)||!AppLockConfig.enabled(this)){
            Toast.makeText(this,"Enable both App Lock services and protection first.",Toast.LENGTH_LONG).show();return;
        }
        int slash=row.key.indexOf('/');if(slash<=0)return;
        String pkg=row.key.substring(0,slash),cls=row.key.substring(slash+1);
        EditText id=new EditText(this);id.setSingleLine(true);id.setHint("Optional exact resource ID");
        new android.app.AlertDialog.Builder(this).setTitle("Mark a particular screen")
            .setMessage("Leave the ID blank to discover visible header resource names after you press Mark, or enter a known exact ID (e.g. toolbar_title). EdgeSwitch will show a Mark button in the selected Activity. If several eligible header IDs appear, choose one. Only the selected unique header is read; no body or message text is read.")
            .setView(id).setNegativeButton("Cancel",null).setPositiveButton("Start 2-minute marking session",(d,w)->{
                if(!allowed())return;
                if(!AppLockScreenService.arm(this,pkg,cls,id.getText().toString().trim())){
                    Toast.makeText(this,"Header ID or access unavailable. No mark was started.",Toast.LENGTH_LONG).show();return;
                }
                Toast.makeText(this,"Open the app, navigate to the selected screen, then tap Mark screen header.",Toast.LENGTH_LONG).show();
                finish();
            }).show();
    }
    private void markedRules(){
        if(!allowed())return;
        ArrayList<String> keys=new ArrayList<>(AppLockScreenRules.rules(this));
        ArrayList<String> labels=new ArrayList<>();
        keys.removeIf(k->AppLockScreenRules.parse(k)==null);
        for(String k:keys){
            AppLockScreenRules.Rule r=AppLockScreenRules.parse(k);
            labels.add(r.pkg+" · "+r.cls.substring(r.cls.lastIndexOf('.')+1)+"\n"+r.id);
        }
        if(keys.isEmpty()){new android.app.AlertDialog.Builder(this).setTitle("No marked screen rules").setPositiveButton("OK",null).show();return;}
        new android.app.AlertDialog.Builder(this).setTitle("Marked screen rules").setItems(labels.toArray(new String[0]),(d,w)->{
            if(!allowed())return;
            String key=keys.get(w);
            new android.app.AlertDialog.Builder(this).setTitle("Screen rule")
                .setItems(new String[]{"Authentication and re-lock options","Remove screen rule"},(a,i)->{
                    if(!allowed())return;
                    if(i==0)options(new Row(key,"Marked screen",labels.get(w)));
                    else new android.app.AlertDialog.Builder(this).setTitle("Remove this screen rule?").setNegativeButton("Cancel",null)
                        .setPositiveButton("Remove",(x,y)->{if(allowed()){AppLockScreenRules.remove(this,key);draw();}}).show();
                }).show();
        }).setNegativeButton("Back",null).show();
    }
    private void options(Row row){
        if(!allowed())return;
        String[] modes={"Use global preference","Biometrics + device credential","Device PIN / pattern / password"};
        String[] times={"Immediately on leaving","30 seconds after leaving","1 minute after leaving","5 minutes after leaving"};
        int[] seconds={0,30,60,300};
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);int pad=Ui.dp(this,18);form.setPadding(pad,pad,pad,0);
        form.addView(Ui.label(this,AppLockPassword.configured(this)?"Phone-mode authentication (used after removing custom password)":"Authentication",15,colors.text));
        Spinner mode=new Spinner(this);mode.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,modes));mode.setSelection(AppLockConfig.authMode(this,row.key));form.addView(mode);
        form.addView(Ui.label(this,"Re-lock on leaving",15,colors.text));
        Spinner time=new Spinner(this);time.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,times));
        int initial=AppLockConfig.relockSeconds(this,row.key);for(int i=0;i<seconds.length;i++)if(seconds[i]==initial)time.setSelection(i);
        form.addView(time);
        new android.app.AlertDialog.Builder(this).setTitle(row.label+" protection").setView(form)
            .setMessage("The re-entry grace applies only to this exact rule; screen off always clears it.")
            .setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
                if(allowed())AppLockConfig.ruleOptions(this,row.key,mode.getSelectedItemPosition(),seconds[time.getSelectedItemPosition()]);
            }).show();
    }
    @Override public void onBackPressed(){if(unlocked&&page!=0)browserBack();else finish();}
}
