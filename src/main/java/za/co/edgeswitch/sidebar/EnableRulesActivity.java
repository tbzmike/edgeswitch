package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.Manifest;
import android.bluetooth.BluetoothDevice;
import android.widget.RadioGroup;
import android.widget.RadioButton;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.ComponentName;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.BaseAdapter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.Spinner;
import android.widget.ArrayAdapter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class EnableRulesActivity extends Activity {
    private Ui.Palette colors;
    private LinearLayout content;
    private final List<App> apps=new ArrayList<>();
    private boolean ready;
    private Thread loader;
    private AlertDialog dialog;
    private AlertDialog conflictDialog;
    private EnableRuleRun testRun;
    private String testingOwner;

    private IconPacks.Pack iconPack;
    private static final int NEARBY_REQUEST=309,PROFILE_NEARBY_REQUEST=310;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener bluetoothStatus=(prefs,key)->{
        if(!isFinishing()&&!isDestroyed()&&(dialog==null||!dialog.isShowing()))render();
    };

    @Override protected void onStart(){
        super.onStart();
        BluetoothRules.prefs(this).registerOnSharedPreferenceChangeListener(bluetoothStatus);
    }

    @Override protected void onResume(){
        super.onResume();
        if(ready&&(dialog==null||!dialog.isShowing()))render();
    }

    @Override protected void onStop(){
        BluetoothRules.prefs(this).unregisterOnSharedPreferenceChangeListener(bluetoothStatus);
        super.onStop();
    }

    private static final class App {
        final String label,nativeLabel,pkg;
        final ComponentName component;
        final ApplicationInfo info;
        final List<String> tags;
        App(String label,String nativeLabel,String pkg,ComponentName component,ApplicationInfo info,List<String> tags){
            this.label=label;this.nativeLabel=nativeLabel;this.pkg=pkg;this.component=component;
            this.info=info;this.tags=tags;
        }
        boolean matches(String query){
            return (label+" "+nativeLabel+" "+pkg+" "+String.join(" ",tags))
                    .toLowerCase(Locale.ROOT).contains(query);
        }
    }

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        colors=new Ui.Palette(this);
        ScrollView page=new ScrollView(this);
        page.setFitsSystemWindows(true);
        page.setBackgroundColor(colors.bg);
        content=new LinearLayout(this);
        int padding=Ui.dp(this,20);
        content.setPadding(padding,padding,padding,padding);
        if(android.os.Build.VERSION.SDK_INT>=30)page.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars()
                    |android.view.WindowInsets.Type.displayCutout());
            content.setPadding(padding+bars.left,padding+bars.top,padding+bars.right,padding+bars.bottom);
            return insets;
        });
        content.setOrientation(LinearLayout.VERTICAL);
        page.addView(content);
        setContentView(page);
        render();
        loader=new Thread(()->{
            List<App> catalog=listApps();
            IconPacks.Pack pack=IconPacks.load(this,Ui.prefs(this).getString(IconPacks.PREF,""));
            runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){
                iconPack=pack;apps.addAll(catalog);ready=true;render();
            }});
        },"EdgeSwitch enable rule app picker");
        loader.start();
    }

    private List<App> listApps(){
        PackageManager pm=getPackageManager();
        Map<String,List<ComponentName>> launchers=new HashMap<>();
        Map<String,List<String>> knownTags=new Tags(this).snapshot();
        Map<String,String> names=PanelPreferences.names(Ui.prefs(this));
        Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for(ResolveInfo result:pm.queryIntentActivities(launcher,AppLaunch.MATCH_INACTIVE))
            if(result.activityInfo!=null&&result.activityInfo.exported){
                String pkg=result.activityInfo.packageName;
                launchers.computeIfAbsent(pkg,ignored->new ArrayList<>()).add(
                        new ComponentName(pkg,result.activityInfo.name));
            }
        List<App> list=new ArrayList<>();
        Set<String> seen=new LinkedHashSet<>();
        for(ApplicationInfo info:pm.getInstalledApplications(AppLaunch.MATCH_INACTIVE)){
            if(Thread.currentThread().isInterrupted())break;
            String pkg=info.packageName;
            if(!EnableRules.valid(this,pkg)||(info.flags&ApplicationInfo.FLAG_INSTALLED)==0)continue;
            String label=info.loadLabel(pm).toString().replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]"," ").trim();
            if(label.isEmpty())label=pkg;
            if(label.length()>100)label=label.substring(0,100);
            List<ComponentName> components=launchers.getOrDefault(pkg,java.util.Collections.emptyList());
            list.add(new App(names.getOrDefault(pkg,label),label,pkg,
                    components.isEmpty()?null:components.get(0),info,appTags(pkg,knownTags)));
            seen.add(pkg);
        }
        for(String pkg:DhizukuFreezer.owned(this)){
            if(!EnableRules.valid(this,pkg)||!seen.add(pkg))continue;
            String label=DhizukuFreezer.label(this,pkg);
            list.add(new App(names.getOrDefault(pkg,label),label,pkg,DhizukuFreezer.launcher(this,pkg),null,
                    appTags(pkg,knownTags)));
        }
        list.sort(Comparator.comparing((App a)->a.label,String.CASE_INSENSITIVE_ORDER).thenComparing(a->a.pkg));
        return list;
    }

    private static List<String> appTags(String pkg,Map<String,List<String>> known){
        LinkedHashSet<String> tags=new LinkedHashSet<>();
        if(known.containsKey(pkg))tags.addAll(known.get(pkg));
        for(Map.Entry<String,List<String>> entry:known.entrySet()){
            if(entry.getKey().startsWith(pkg+"/")&&ComponentName.unflattenFromString(entry.getKey())!=null)
                tags.addAll(entry.getValue());
        }
        return new ArrayList<>(tags);
    }

    private View appRow(App app,boolean chooser,boolean checked){
        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int pad=Ui.dp(this,8);
        row.setPadding(pad,pad,pad,pad);
        String state=DhizukuFreezer.owns(this,app.pkg)?"Frozen"
                :app.info==null?"Not installed":EnableRules.enabled(this,app.pkg)?"Enabled":"Disabled";
        boolean inactive=state.equals("Frozen")||state.equals("Disabled");
        ImageView icon=new ImageView(this);
        Drawable art=null;
        if(iconPack!=null&&app.component!=null)
            art=iconPack.resolve(app.pkg,app.component.getClassName());
        if(art==null&&app.info!=null)
            try {art=app.info.loadIcon(getPackageManager());}catch(RuntimeException ignored){}
        if(art==null)art=getPackageManager().getDefaultActivityIcon();
        icon.setImageDrawable(art);
        if(inactive)icon.setColorFilter(PanelPreferences.FROZEN_FILTER);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int box=Ui.dp(this,36);
        row.addView(icon,new LinearLayout.LayoutParams(box,box));
        LinearLayout labels=new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPaddingRelative(pad,0,pad,0);
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        labels.addView(Ui.label(this,app.label,15,colors.text));
        labels.addView(Ui.label(this,app.pkg,12,colors.sub));
        labels.addView(Ui.label(this,state,12,colors.sub));
        if(!app.tags.isEmpty())labels.addView(Ui.label(this,"Tags: "+String.join(" · ",app.tags),12,colors.text));
        if(chooser){
            CheckBox check=new CheckBox(this);
            check.setChecked(checked);
            check.setClickable(false);
            check.setFocusable(false);
            check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(check);
            row.setContentDescription((checked?"Selected: ":"Not selected: ")+app.label+", "+app.pkg+", "+state
                    +(app.tags.isEmpty()?"":", tags "+String.join(", ",app.tags)));
        }
        return row;
    }

    private void render(){
        content.removeAllViews();
        Ui.place(this,content,Ui.label(this,"Enable rules",28,colors.text),8);
        Ui.place(this,content,Ui.label(this,"Choose helpers to enable before EdgeSwitch launches an app, including links, shares and Open with. To enable helpers after apps open outside EdgeSwitch, turn on App-launch detection below. No continuous polling.",15,colors.sub),8);
        int method=EnableActivity.method(this);
        String access=method==0?"Choose Shizuku or Root in Apps & links to enable helpers automatically."
                :method==1&&!ShizukuEnable.allowed()?"Shizuku is selected but unavailable. Start it and grant EdgeSwitch access."
                :"Automatic enable: "+EnableActivity.METHODS[method]+".";
        Ui.place(this,content,Ui.label(this,access,13,colors.sub),4);
        boolean detection=ForegroundEnableService.enabled(this);
        Ui.place(this,content,Ui.label(this,detection?"App-launch detection: On":"App-launch detection: Off",14,colors.sub),4);
        action(detection?"Manage app-launch detection":"Enable app-launch detection",()->{
            try{startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));}
            catch(RuntimeException unavailable){Toast.makeText(this,"Open Accessibility in Android Settings.",Toast.LENGTH_LONG).show();}
        });
        Ui.place(this,content,Ui.label(this,"Enable EdgeSwitch app-launch rules in Accessibility. Only apps you selected trigger rules. If you also hide the handle in certain apps, EdgeSwitch uses app window events to recognize when you switch away. It never reads screen content.",13,colors.sub),4);
        action(ready?"Add enable rule":"Finding installed apps…",ready?()->pick(null):null);
        if(!ready){SettingsFinder.reveal(this,content);return;}
        showHelperSuggestions();
        for(String owner:EnableRules.targets(this)){
            List<String> helpers=EnableRules.helpers(this,owner);
            boolean includeGames=EnableRules.allGames(this,owner);
            List<AccessibilityDemand.Rule> accessActions=EnableRules.accessibility(this,owner);
            if(helpers.isEmpty()&&!includeGames&&accessActions.isEmpty())continue;
            App trigger=app(owner);
            Ui.place(this,content,Ui.label(this,"When you open",13,colors.sub),12);
            Ui.place(this,content,appRow(trigger,false,false),2);
            if(!helpers.isEmpty()){
                Ui.place(this,content,Ui.label(this,"Enable first",13,colors.sub),4);
                for(String helper:helpers)Ui.place(this,content,appRow(app(helper),false,false),2);
                if(helpers.stream().anyMatch(h->EnableRules.state(this,h)==EnableRules.HelperState.ABSENT))
                    Ui.place(this,content,Ui.label(this,"Not installed helpers are skipped by automatic app-launch detection. Edit this rule to remove them; explicit EdgeSwitch launches still require all configured helpers.",13,colors.sub),4);
            }
            if(includeGames)Ui.place(this,content,Ui.label(this,"Also enable every detected game",13,colors.text),4);
            for(AccessibilityDemand.Rule action:accessActions)Ui.place(this,content,Ui.label(this,action.label()+(action.enable&&AccessibilityDemand.scopeOnly(this,action.id)&&action.scope==null?" · Paused; select exact scope":""),13,colors.text),4);
            TextView edit=Ui.action(this,"Edit rule",false,colors);
            edit.setContentDescription("Edit rule: "+trigger.label+" · "+owner);
            edit.setOnClickListener(v->pick(owner));
            edit.setEnabled(!owner.equals(testingOwner));
            Ui.place(this,content,edit,5);
            Ui.place(this,content,Ui.label(this,owner.equals(testingOwner)?"Testing this rule…"
                    :EnableRuleReport.describe(this,owner),13,colors.sub),4);
            TextView test=Ui.action(this,"Test rule",false,colors);
            test.setEnabled(testingOwner==null);
            test.setContentDescription("Test rule: "+trigger.label+" · "+owner);
            test.setOnClickListener(v->confirmTest(trigger));
            Ui.place(this,content,test,4);
        }
        if(EnableRules.targets(this).isEmpty())
            Ui.place(this,content,Ui.label(this,"No app-launch rules yet.",14,colors.sub),10);
        showBluetoothPanelProfiles();
        showBluetoothRules();
        SettingsFinder.reveal(this,content);
    }

    private void showHelperSuggestions(){
        android.widget.Switch learn=new android.widget.Switch(this);
        learn.setText("Suggest helper rules");
        learn.setTextColor(colors.text);
        learn.setMinHeight(Ui.dp(this,48));
        learn.setChecked(HelperSuggestions.enabled(this));
        learn.setOnCheckedChangeListener((v,on)->{HelperSuggestions.setEnabled(this,on);render();});
        Ui.place(this,content,learn,10);
        Ui.place(this,content,Ui.label(this,"Learns only from apps you open through EdgeSwitch. Data stays on this phone and is cleared when you turn this off. No rule is saved without your approval.",13,colors.sub),4);
        if(!learn.isChecked())return;
        List<HelperSuggestionPolicy.Pair> proposed=HelperSuggestions.current(this);
        if(proposed.isEmpty())Ui.place(this,content,Ui.label(this,"No suggestions yet. Open the same pair of apps close together at least three times through EdgeSwitch.",13,colors.sub),6);
        for(HelperSuggestionPolicy.Pair pair:proposed){
            App trigger=app(pair.owner), helper=app(pair.helper);
            action("Review suggestion: "+trigger.label+" → "+helper.label,()->reviewSuggestion(pair,trigger,helper));
        }
    }

    private void reviewSuggestion(HelperSuggestionPolicy.Pair pair,App trigger,App helper){
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,18);
        body.setPadding(pad,0,pad,pad);
        Ui.place(this,body,Ui.label(this,"When you open",13,colors.sub),6);
        Ui.place(this,body,appRow(trigger,false,false),3);
        Ui.place(this,body,Ui.label(this,"Enable first",13,colors.sub),6);
        Ui.place(this,body,appRow(helper,false,false),3);
        Ui.place(this,body,Ui.label(this,"You opened these apps in this order "+pair.count+" times through EdgeSwitch. Saving this rule does not open or enable any app now.",13,colors.sub),8);
        dialog=new AlertDialog.Builder(this).setTitle("Suggested helper rule")
                .setView(body)
                .setNeutralButton("Dismiss suggestion",(d,w)->{HelperSuggestions.dismiss(this,pair);render();})
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Save rule",null).show();
        AlertDialog editor=dialog;
        editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->reviewConflicts(
                RuleConflicts.helpers(this,pair.owner,java.util.Collections.singletonList(pair.helper),false,
                        pkg->app(pkg).label),()->{
                    if(!HelperSuggestions.approve(this,pair))
                        Toast.makeText(this,"Suggestion no longer available, or the rule limit was reached.",Toast.LENGTH_LONG).show();
                    editor.dismiss();render();
                }));
    }

    private void confirmTest(App trigger){
        dialog=new AlertDialog.Builder(this).setTitle("Test rule")
                .setMessage("Run the rule for "+trigger.label+"? This can enable its helpers and run app-wide accessibility controls, but won’t open "+trigger.label+".")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Run test",(d,w)->testRule(trigger.pkg)).create();
        dialog.show();
    }

    private void testRule(String owner){
        if(testingOwner!=null)return;
        testingOwner=owner;
        testRun=EnableRuleRun.forRule(this,owner,EnableRuleReport.TEST,failures->{
            testRun=null;
            testingOwner=null;
            if(!isFinishing()&&!isDestroyed())render();
        });
        if(testRun==null)testingOwner=null;
        render();
        if(testRun!=null)testRun.start();
    }

    private static final String[] DISCONNECT={"Do nothing","Refreeze apps this device enabled","Enable a different set of apps"};

    private Map<String,String> pairedNames(){
        Map<String,String> out=new java.util.TreeMap<>();
        for(BluetoothDevice device:BluetoothRules.paired(this))try{
            String address=BluetoothRulePolicy.address(device.getAddress());
            if(address!=null)out.put(address,BluetoothPanelProfiles.title(device.getName()));
        }catch(SecurityException denied){}
        return out;
    }
    private void showBluetoothPanelProfiles(){
        Ui.place(this,content,Ui.label(this,"Bluetooth panel profiles",22,colors.text),18);
        Ui.place(this,content,Ui.label(this,
                "Show your chosen apps first while a paired device is connected. Normal order returns on disconnect. Profiles do not enable, freeze, or launch apps.",
                14,colors.sub),6);
        Ui.place(this,content,Ui.label(this,
                "EdgeSwitch uses connection changes while the sidebar runs. Reconnect an already-connected device if it has not been detected.",
                13,colors.sub),4);
        action("Add Bluetooth panel profile",()->choosePairedDevice(true));
        for(String id:BluetoothPanelProfiles.addresses(this)){
            BluetoothPanelProfiles.Profile profile=BluetoothPanelProfiles.load(this,id);
            if(profile==null)continue;
            Ui.place(this,content,Ui.label(this,profile.title+" · "+id,15,colors.text),8);
            List<String> labels=new ArrayList<>();
            for(int i=0;i<Math.min(profile.packages.size(),5);i++)labels.add(app(profile.packages.get(i)).label);
            String summary=String.join(" → ",labels);
            if(profile.packages.size()>5)summary+=" · "+(profile.packages.size()-5)+" more";
            Ui.place(this,content,Ui.label(this,summary,13,colors.sub),4);
            action("Edit panel profile: "+profile.title,()->editBluetoothPanelProfile(id,profile.title));
        }
    }

    private void editBluetoothPanelProfile(String id,String name){
        BluetoothPanelProfiles.Profile prior=BluetoothPanelProfiles.load(this,id);
        LinkedHashSet<String> selected=new LinkedHashSet<>();
        if(prior!=null)selected.addAll(prior.packages);
        ScrollView scroll=new ScrollView(this);
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,14);form.setPadding(pad,0,pad,pad);
        scroll.addView(form);
        Ui.place(this,form,Ui.label(this,id,13,colors.sub),4);
        EditText title=new EditText(this);
        title.setSingleLine(true);title.setHint("Profile name");
        title.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});
        title.setText(BluetoothPanelProfiles.title(name));
        Ui.place(this,form,title,4);
        TextView pick=Ui.action(this,"",false,colors);
        Ui.place(this,form,pick,6);
        Ui.place(this,form,Ui.label(this,"Apps appear in this order. Use Up or Down to move them.",13,colors.sub),4);
        LinearLayout rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);
        Ui.place(this,form,rows,4);
        TextView validation=Ui.label(this,"",13,colors.onContainer);
        validation.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Ui.place(this,form,validation,6);
        Runnable refresh=new Runnable(){
            @Override public void run(){
                pick.setText("Choose apps for panel ("+selected.size()+")");
                rows.removeAllViews();
                List<String> order=new ArrayList<>(selected);
                for(int i=0;i<order.size();i++){
                    final int position=i;
                    String pkg=order.get(i);
                    App app=app(pkg);
                    LinearLayout row=new LinearLayout(EnableRulesActivity.this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                    row.addView(appRow(app,false,false),new LinearLayout.LayoutParams(0,-2,1f));
                    LinearLayout moves=new LinearLayout(EnableRulesActivity.this);
                    moves.setOrientation(LinearLayout.VERTICAL);
                    TextView up=Ui.action(EnableRulesActivity.this,"Up",false,colors);
                    TextView down=Ui.action(EnableRulesActivity.this,"Down",false,colors);
                    up.setContentDescription("Move "+app.label+" up");
                    down.setContentDescription("Move "+app.label+" down");
                    up.setEnabled(i>0);down.setEnabled(i+1<order.size());
                    up.setOnClickListener(v->moveProfileApp(selected,position,-1,this));
                    down.setOnClickListener(v->moveProfileApp(selected,position,1,this));
                    moves.addView(up);moves.addView(down);
                    row.addView(moves,new LinearLayout.LayoutParams(Ui.dp(EnableRulesActivity.this,76),-2));
                    Ui.place(EnableRulesActivity.this,rows,row,4);
                }
            }
        };
        refresh.run();
        pick.setOnClickListener(v->pickBluetoothApps("Choose apps for panel",selected,refresh,true));
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle("Bluetooth panel profile")
                .setView(scroll).setNegativeButton("Cancel",null).setPositiveButton("Save profile",null);
        if(prior!=null)builder.setNeutralButton("Remove profile",(d,w)->{BluetoothPanelProfiles.remove(this,id);render();});
        dialog=builder.show();
        AlertDialog editor=dialog;
        editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(selected.isEmpty()){validation.setText("Choose at least one app for this profile.");return;}
            if(prior==null&&!pairedNames().containsKey(id)){
                validation.setText("Pair this device again in Android settings, then retry.");return;
            }
            if(!BluetoothPanelProfiles.save(this,id,title.getText().toString(),new ArrayList<>(selected))){
                validation.setText("Could not save this profile. Remove an old profile or choose fewer apps.");return;
            }
            editor.dismiss();render();
        });
    }

    private static void moveProfileApp(LinkedHashSet<String> selected,int from,int direction,Runnable changed){
        List<String> order=new ArrayList<>(selected);
        int to=from+direction;
        if(from<0||from>=order.size()||to<0||to>=order.size())return;
        java.util.Collections.swap(order,from,to);
        selected.clear();selected.addAll(order);changed.run();
    }

    private void showBluetoothRules(){
        Ui.place(this,content,Ui.label(this,"Bluetooth rules",22,colors.text),18);
        Ui.place(this,content,Ui.label(this,
                "A linked device keeps EdgeSwitch awake. With the Auto Freeze Bluetooth exception on (default), its connection apps also stay enabled with the screen off. Other apps and disconnect actions follow their usual rules.",14,colors.sub),6);
        action("Add Bluetooth rule",this::chooseBluetoothDevice);
        Map<String,String> names=pairedNames();
        for(String id:BluetoothRules.addresses(this)){
            BluetoothRules.Rule r=BluetoothRules.load(this,id);
            if(r==null)continue;
            String device=names.getOrDefault(id,"Saved Bluetooth device");
            Ui.place(this,content,Ui.label(this,device+" · "+id,15,colors.text),10);
            Ui.place(this,content,Ui.label(this,"On connection",13,colors.sub),3);
            for(String app:r.connect)Ui.place(this,content,appRow(app(app),false,false),2);
            Ui.place(this,content,Ui.label(this,"On disconnect: "+DISCONNECT[r.disconnect],13,colors.sub),3);
            if(r.disconnect==BluetoothRulePolicy.ENABLE_OTHER)
                for(String app:r.other)Ui.place(this,content,appRow(app(app),false,false),2);
            String status=BluetoothRules.status(this,id);
            if(!status.isEmpty())Ui.place(this,content,Ui.label(this,status,13,colors.sub),3);
            action("Edit Bluetooth rule: "+device,()->editBluetoothRule(id,device));
        }
    }

    private void chooseBluetoothDevice(){choosePairedDevice(false);}

    private void choosePairedDevice(boolean forProfile){
        if(!BluetoothRules.permitted(this)&&android.os.Build.VERSION.SDK_INT>=31){
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},forProfile?PROFILE_NEARBY_REQUEST:NEARBY_REQUEST);
            return;
        }
        Map<String,String> names=pairedNames();
        if(names.isEmpty()){
            Toast.makeText(this,"Pair a device in Android Bluetooth settings first.",Toast.LENGTH_LONG).show();
            return;
        }
        List<String> addresses=new ArrayList<>(names.keySet());
        addresses.sort(Comparator.comparing((String id)->names.get(id),String.CASE_INSENSITIVE_ORDER)
                .thenComparing(id->id));
        CharSequence[] rows=new CharSequence[addresses.size()];
        for(int i=0;i<rows.length;i++)rows[i]=names.get(addresses.get(i))+" · "+addresses.get(i);
        dialog=new AlertDialog.Builder(this).setTitle("Choose a paired Bluetooth device")
                .setItems(rows,(d,i)->{
                    String id=addresses.get(i);
                    BluetoothPanelProfiles.Profile profile=forProfile?BluetoothPanelProfiles.load(this,id):null;
                    if(forProfile)editBluetoothPanelProfile(id,profile==null?names.get(id):profile.title);
                    else editBluetoothRule(id,names.get(id));
                })
                .setNegativeButton("Cancel",null).show();
    }

    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request==NEARBY_REQUEST&&BluetoothRules.permitted(this))chooseBluetoothDevice();
        if(request==PROFILE_NEARBY_REQUEST&&BluetoothRules.permitted(this))choosePairedDevice(true);
    }

    private void editBluetoothRule(String id,String name){
        BluetoothRules.Rule prior=BluetoothRules.load(this,id);
        LinkedHashSet<String> connect=new LinkedHashSet<>(), other=new LinkedHashSet<>();
        if(prior!=null){connect.addAll(prior.connect);other.addAll(prior.other);}
        ScrollView panel=new ScrollView(this);
        LinearLayout form=new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,14);
        form.setPadding(pad,0,pad,0);
        panel.addView(form);
        form.addView(Ui.label(this,id,13,colors.sub));
        LinearLayout onPreview=new LinearLayout(this), offPreview=new LinearLayout(this);
        onPreview.setOrientation(LinearLayout.VERTICAL);
        offPreview.setOrientation(LinearLayout.VERTICAL);
        TextView on=Ui.action(this,"",false,colors);
        TextView off=Ui.action(this,"",false,colors);
        TextView validation=Ui.label(this,"",14,colors.text);
        validation.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        validation.setVisibility(View.GONE);
        Runnable refresh=()->{
            validation.setVisibility(View.GONE);
            on.setText("Apps to enable on connection ("+connect.size()+")");
            off.setText("Apps to enable on disconnect ("+other.size()+")");
            onPreview.removeAllViews();
            offPreview.removeAllViews();
            for(String pkg:connect)onPreview.addView(appRow(app(pkg),false,false));
            for(String pkg:other)offPreview.addView(appRow(app(pkg),false,false));
        };
        on.setOnClickListener(v->pickBluetoothApps("Apps to enable on connection",connect,refresh));
        off.setOnClickListener(v->pickBluetoothApps("Apps to enable on disconnect",other,refresh));
        Ui.place(this,form,on,8);
        Ui.place(this,form,Ui.label(this,"With the Auto Freeze Bluetooth exception on, these apps stay enabled while the device is connected, even with the screen off. Leave empty for a disconnect-only rule.",13,colors.sub),4);
        form.addView(onPreview);
        Ui.place(this,form,Ui.label(this,"On disconnect",15,colors.text),12);
        RadioGroup modes=new RadioGroup(this);
        for(int i=0;i<DISCONNECT.length;i++){
            RadioButton mode=new RadioButton(this);
            mode.setId(5000+i);mode.setText(DISCONNECT[i]);mode.setTextColor(colors.text);modes.addView(mode);
        }
        modes.check(5000+(prior==null?0:prior.disconnect));
        form.addView(modes);
        Ui.place(this,form,off,6);form.addView(offPreview);
        TextView safety=Ui.label(this,"Refreeze skips protected apps and system apps.",13,colors.sub);
        form.addView(safety);
        Ui.place(this,form,validation,8);
        Runnable visibility=()->{
            int mode=modes.getCheckedRadioButtonId()-5000;
            off.setVisibility(mode==BluetoothRulePolicy.ENABLE_OTHER?View.VISIBLE:View.GONE);
            offPreview.setVisibility(off.getVisibility());
            safety.setVisibility(mode==BluetoothRulePolicy.RESTORE?View.VISIBLE:View.GONE);
        };
        modes.setOnCheckedChangeListener((group,checked)->{validation.setVisibility(View.GONE);visibility.run();});
        refresh.run();visibility.run();
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(name)
                .setView(panel).setNegativeButton("Cancel",null).setPositiveButton("Save rule",null);
        if(prior!=null)builder.setNeutralButton("Remove rule",(d,w)->{BluetoothRules.remove(this,id);render();});
        dialog=builder.show();
        AlertDialog editor=dialog;
        editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            int mode=modes.getCheckedRadioButtonId()-5000;
            List<String> connecting=new ArrayList<>(connect), disconnecting=new ArrayList<>(other);
            Runnable save=()->{
                if(!BluetoothRules.save(this,id,mode,connecting,disconnecting)){
                    String message=mode==BluetoothRulePolicy.ENABLE_OTHER&&disconnecting.isEmpty()
                            ?"Choose apps to enable on disconnect."
                            :connecting.isEmpty()&&mode!=BluetoothRulePolicy.ENABLE_OTHER
                                ?"Choose apps to enable on connection, or set an action for disconnect."
                                :"Remove an existing rule before adding another device (12 devices maximum).";
                    validation.setText(message);
                    validation.setVisibility(View.VISIBLE);
                    panel.post(()->panel.fullScroll(View.FOCUS_DOWN));
                    return;
                }
                editor.dismiss();render();
            };
            if(BluetoothRulePolicy.hasAction(mode,!connecting.isEmpty(),!disconnecting.isEmpty())
                    &&(prior!=null||BluetoothRules.addresses(this).size()<BluetoothRules.MAX_DEVICES)){
                reviewConflicts(RuleConflicts.bluetooth(this,mode,connecting,disconnecting,pkg->app(pkg).label),save);
            }else save.run();
        });
    }

    private void pickBluetoothApps(String title,LinkedHashSet<String> selection,Runnable changed){
        pickBluetoothApps(title,selection,changed,false);
    }

    private void pickBluetoothApps(String title,LinkedHashSet<String> selection,Runnable changed,boolean launcherOnly){
        LinkedHashSet<String> pending=new LinkedHashSet<>(selection);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,14);box.setPadding(pad,0,pad,0);
        EditText search=new EditText(this);search.setSingleLine(true);search.setHint("Search name, package or tags");
        box.addView(search);
        TextView count=Ui.label(this,"",13,colors.sub);
        box.addView(count);
        ListView list=new ListView(this);
        box.addView(list,new LinearLayout.LayoutParams(-1,Ui.dp(this,300)));
        List<App> shown=new ArrayList<>();
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return shown.size();}
            public App getItem(int position){return shown.get(position);}
            public long getItemId(int position){return position;}
            public View getView(int i,View recycled,ViewGroup parent){
                App row=getItem(i);return appRow(row,true,pending.contains(row.pkg));
            }
        };
        Runnable tally=()->count.setText(pending.size()+(pending.size()==1?" app selected":" apps selected"));
        Runnable filter=()->{
            shown.clear();
            String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
            for(App app:apps)if((!launcherOnly||app.component!=null)&&app.matches(q))shown.add(app);
            for(String pkg:pending){App item=app(pkg);if((item.info==null||launcherOnly)&&item.component==null&&item.matches(q)
                    &&shown.stream().noneMatch(existing->existing.pkg.equals(pkg)))shown.add(item);}
            adapter.notifyDataSetChanged();
            tally.run();
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((a,v,i,unused)->{
            String pkg=shown.get(i).pkg;
            if(!pending.remove(pkg))pending.add(pkg);
            tally.run();adapter.notifyDataSetChanged();
        });
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){filter.run();}
            public void afterTextChanged(Editable s){}
        });
        filter.run();
        AlertDialog picker=new AlertDialog.Builder(this).setTitle(title).setView(box)
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Done",(d,w)->{selection.clear();selection.addAll(pending);changed.run();})
                .create();
        picker.show();
        if(picker.getWindow()!=null)
            picker.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }

    private App app(String pkg){
        for(App app:apps)if(app.pkg.equals(pkg))return app;
        return new App(pkg,pkg,pkg,null,null,java.util.Collections.emptyList());
    }
    private void action(String name,Runnable click){
        TextView button=Ui.action(this,name,false,colors);
        button.setEnabled(click!=null);
        if(click!=null)button.setOnClickListener(v->click.run());
        Ui.place(this,content,button,8);
    }

    private void pick(String owner){
        final boolean editing=owner!=null;
        final String expected=editing?EnableRules.rawRule(this,owner):"";
        LinkedHashSet<String> selected=new LinkedHashSet<>();
        if(editing)selected.addAll(EnableRules.helpers(this,owner));
        List<AccessibilityDemand.Rule> accessActions=editing?new ArrayList<>(EnableRules.accessibility(this,owner)):new ArrayList<>();
        
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,15);
        box.setPadding(pad,0,pad,0);
        EditText search=new EditText(this);
        search.setSingleLine(true);
        search.setHint("Search name, package or tags");
        box.addView(search);
        CheckBox games=new CheckBox(this);
        if(editing){
            box.addView(appRow(app(owner),false,false),1);
            games.setText("Every detected game");
            games.setContentDescription("Every detected game");
            games.setChecked(EnableRules.allGames(this,owner));
            box.addView(games);
            TextView detail=Ui.label(this,"Also enable apps Android marks as games. The game check runs only when you open this rule’s app.",13,colors.sub);
            box.addView(detail);
            TextView actions=Ui.action(this,"Accessibility actions ("+accessActions.size()+")",false,colors);
            actions.setOnClickListener(v->pickAccessActions(owner,accessActions,()->actions.setText("Accessibility actions ("+accessActions.size()+")")));
            box.addView(actions);
        }
        TextView count=Ui.label(this,"",13,colors.sub);
        if(editing)box.addView(count);
        ListView items=new ListView(this);
        box.addView(items,new LinearLayout.LayoutParams(-1,Ui.dp(this,editing?245:310)));
        List<App> shown=new ArrayList<>();
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return shown.size();}
            public App getItem(int i){return shown.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,ViewGroup parent){
                App app=getItem(i);
                return appRow(app,editing,selected.contains(app.pkg));
            }
        };
        items.setAdapter(adapter);
        Runnable updateCount=()->count.setText(selected.size()+" of "+EnableRules.MAX_HELPERS+" helpers selected");
        Runnable filter=()->{
            shown.clear();
            String needle=search.getText().toString().trim().toLowerCase(Locale.ROOT);
            if(editing)for(String pkg:selected){
                App saved=app(pkg);
                if(saved.matches(needle))shown.add(saved);
            }
            for(App app:apps){
                if(editing?(owner.equals(app.pkg)||selected.contains(app.pkg)):app.component==null)continue;
                if(app.matches(needle))shown.add(app);
            }
            adapter.notifyDataSetChanged();
            updateCount.run();
        };
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){filter.run();}
            public void afterTextChanged(Editable s){}
        });
        AlertDialog.Builder build=new AlertDialog.Builder(this)
                .setTitle(editing?"Helpers for "+app(owner).label:"Choose the app you open")
                .setView(box).setNegativeButton("Cancel",null);
        if(editing)build.setPositiveButton("Save rule",null).setNeutralButton("Remove rule",null);
        dialog=build.create();
        if(dialog.getWindow()!=null)
            dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        items.setOnItemClickListener((a,v,i,id)->{
            if(i<0||i>=shown.size())return;
            String pkg=shown.get(i).pkg;
            if(!editing){dialog.dismiss();pick(pkg);return;}
            if(!selected.remove(pkg)){
                if(selected.size()<EnableRules.MAX_HELPERS)selected.add(pkg);
                else Toast.makeText(this,"Choose up to 8 helper apps.",Toast.LENGTH_SHORT).show();
            }
            adapter.notifyDataSetChanged();
            updateCount.run();
        });
        filter.run();
        dialog.show();
        AlertDialog editor=dialog;
        if(editing)editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            List<String> chosen=new ArrayList<>(selected);
            boolean allGames=games.isChecked();
            List<AccessibilityDemand.Rule> chosenActions=new ArrayList<>(accessActions);
            reviewConflicts(RuleConflicts.helpers(this,owner,chosen,allGames,pkg->app(pkg).label),
                    ()->persistRuleEditor(editor,owner,expected,chosen,allGames,chosenActions));
        });
        if(editing)editor.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->
                persistRuleEditor(editor,owner,expected,Collections.emptyList(),false,Collections.emptyList()));
    }

    private void persistRuleEditor(AlertDialog editor,String owner,String expected,List<String> chosen,boolean games,List<AccessibilityDemand.Rule> actions){
        if(!editor.isShowing())return;
        boolean durable=EnableRules.requiresDurable(expected,actions);
        java.util.function.Consumer<Boolean> result=ok->{
            if(isFinishing()||isDestroyed()||!editor.isShowing())return;
            if(ok){editor.dismiss();render();}
            else{
                for(int which:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL})
                    editor.getButton(which).setEnabled(true);
                editor.setCancelable(true);editor.setCanceledOnTouchOutside(true);
                Toast.makeText(this,"Rule was not saved. Check consent, rule changes and storage, then reopen and retry.",Toast.LENGTH_LONG).show();
            }
        };
        if(!durable){result.accept(EnableRules.saveIfUnchanged(this,owner,expected,chosen,games,actions));return;}
        // Save/remove of a sensitive rule is confirmed only after disk commit.
        // The screen remains responsive; block duplicate editor submissions.
        for(int which:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL})
            editor.getButton(which).setEnabled(false);
        editor.setCancelable(false);editor.setCanceledOnTouchOutside(false);
        android.content.Context ctx=getApplicationContext();
        new Thread(()->{
            boolean ok;
            try{ok=EnableRules.saveIfUnchanged(ctx,owner,expected,chosen,games,actions);}
            catch(RuntimeException unavailable){ok=false;}
            final boolean saved=ok;
            runOnUiThread(()->result.accept(saved));
        },"EdgeSwitch confirmed accessibility rule save").start();
    }

    private void pickAccessActions(String owner,List<AccessibilityDemand.Rule> selected,Runnable changed){
        AlertDialog parent=dialog;
        Toast.makeText(this,"Finding exact app routes…",Toast.LENGTH_SHORT).show();
        new Thread(()->{
            List<AccessibilityDemand.RouteChoice> routes;
            try{routes=AccessibilityDemand.routes(this,owner);}catch(RuntimeException unavailable){routes=Collections.emptyList();}
            String ownerSigner=AccessibilityKeepAlive.signer(this,owner);
            final List<AccessibilityDemand.RouteChoice> choices=routes;
            runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()&&parent!=null&&parent.isShowing())
                showAccessActions(selected,changed,choices,ownerSigner);});
        },"EdgeSwitch exact accessibility rule routes").start();
    }
    private void showAccessActions(List<AccessibilityDemand.Rule> selected,Runnable changed,List<AccessibilityDemand.RouteChoice> discovered,String ownerSigner){
        List<AccessibilityDemand.Rule> services=AccessibilityDemand.available(this);
        if(services.isEmpty()){
            if(!selected.isEmpty()){
                new AlertDialog.Builder(this).setTitle("On-demand consent removed")
                    .setMessage("The saved accessibility actions are no longer authorized. Remove them from this rule, or return to Allow on-demand controls in Keep Alive.")
                    .setNegativeButton("Back",null).setPositiveButton("Remove actions",(d,w)->{selected.clear();changed.run();}).show();
                return;
            }
            new AlertDialog.Builder(this).setTitle("Choose authorized services first")
                .setMessage("Open Accessibility Keep Alive. Authorize the exact service in Android Accessibility and Allow on-demand controls. Rules cannot grant first-time access.")
                .setNegativeButton("Back",null).setPositiveButton("Open Keep Alive",(d,w)->startActivity(new Intent(this,AccessibilityKeepAliveActivity.class))).show();
            return;
        }
        ScrollView sc=new ScrollView(this);LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,14);body.setPadding(pad,pad,pad,pad);sc.addView(body);
        Ui.place(this,body,Ui.label(this,"Actions run after helpers. Choose Any app launch, or select one exact published shortcut or accessible activity. Shortcut/activity scopes run only on a matching managed EdgeSwitch launch, never on a package-only observation or Test rule.",13,colors.sub),6);
        List<AccessibilityDemand.RouteChoice> routes=new ArrayList<>();routes.add(new AccessibilityDemand.RouteChoice(null,"Any app launch"));
        routes.addAll(discovered);
        for(AccessibilityDemand.Rule saved:selected)if(saved.scope!=null&&saved.scopeSigner.equals(ownerSigner)
                &&routes.stream().noneMatch(x->saved.scope.equals(x.route)))routes.add(new AccessibilityDemand.RouteChoice(saved.scope,"Saved exact route: "+saved.scope));
        List<String> routeLabels=new ArrayList<>();for(AccessibilityDemand.RouteChoice choice:routes)routeLabels.add(choice.label);
        ArrayAdapter<String> routeAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,routeLabels);
        List<Spinner> spinners=new ArrayList<>(),scopePickers=new ArrayList<>();
        for(AccessibilityDemand.Rule service:services){
            Ui.place(this,body,Ui.label(this,service.id,13,colors.text),4);
            Spinner picker=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"No action","Enable accessibility","Disable accessibility"});
            picker.setAdapter(adapter);
            Spinner scope=new Spinner(this);scope.setAdapter(routeAdapter);scope.setContentDescription("Trigger exact route for "+service.id);
            for(AccessibilityDemand.Rule saved:selected)if(service.id.equals(saved.id)&&service.signer.equals(saved.signer)){
                if(saved.scope==null)picker.setSelection(saved.enable?1:2);
                else if(saved.scopeSigner.equals(ownerSigner))for(int i=1;i<routes.size();i++)if(saved.scope.equals(routes.get(i).route)){scope.setSelection(i);picker.setSelection(saved.enable?1:2);break;}
                // Changed app signing identity: never silently broaden a
                // previously scoped rule; leave unselected for fresh review.
            }
            body.addView(picker);spinners.add(picker);body.addView(scope);scopePickers.add(scope);
        }
        AlertDialog chooser=new AlertDialog.Builder(this).setTitle("Accessibility actions").setView(sc)
                .setNegativeButton("Cancel",null).setPositiveButton("Done",null).show();
        chooser.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            List<AccessibilityDemand.Rule> next=new ArrayList<>();
            for(int i=0;i<services.size();i++){int mode=spinners.get(i).getSelectedItemPosition();AccessibilityDemand.Rule service=services.get(i);
                if(mode>0){
                    String scope=routes.get(scopePickers.get(i).getSelectedItemPosition()).route;
                    if(mode==1&&AccessibilityDemand.scopeOnly(this,service.id)&&scope==null){
                        Toast.makeText(this,"Choose an exact shortcut or activity for this service’s scoped-only recovery.",Toast.LENGTH_LONG).show();return;}
                    if(scope!=null&&ownerSigner==null){Toast.makeText(this,"Cannot verify trigger app signing identity.",Toast.LENGTH_LONG).show();return;}
                    next.add(new AccessibilityDemand.Rule(service.id,service.signer,mode==1,scope,scope==null?null:ownerSigner));
                }}
            if(next.size()>EnableRules.MAX_ACCESS_ACTIONS){Toast.makeText(this,"Choose up to 8 exact accessibility actions.",Toast.LENGTH_SHORT).show();return;}
            selected.clear();selected.addAll(next);changed.run();chooser.dismiss();
        });
    }
    private void reviewConflicts(String warning,Runnable save){
        if(warning==null){save.run();return;}
        conflictDialog=new AlertDialog.Builder(this).setTitle("Possible rule conflict")
                .setMessage(warning)
                .setNegativeButton("Back to edit",null)
                .setPositiveButton("Save anyway",(d,w)->save.run()).show();
    }

    @Override protected void onDestroy(){
        if(testRun!=null)testRun.close();
        if(conflictDialog!=null)conflictDialog.dismiss();
        if(dialog!=null)dialog.dismiss();
        if(loader!=null)loader.interrupt();
        super.onDestroy();
    }
}
