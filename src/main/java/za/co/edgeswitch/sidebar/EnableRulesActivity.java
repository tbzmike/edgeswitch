package za.co.edgeswitch.sidebar;

import android.app.Activity;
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

import java.util.ArrayList;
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

    private IconPacks.Pack iconPack;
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
        Ui.place(this,content,Ui.label(this,"Choose an app you open in the panel, then choose the helpers to enable first. Helpers stay enabled. No background checks.",15,colors.sub),8);
        int method=EnableActivity.method(this);
        String access=method==0?"Choose Shizuku or Root in Apps & links to enable helpers automatically."
                :method==1&&!ShizukuEnable.allowed()?"Shizuku is selected but unavailable. Start it and grant EdgeSwitch access."
                :"Automatic enable: "+EnableActivity.METHODS[method]+".";
        Ui.place(this,content,Ui.label(this,access,13,colors.sub),4);
        action(ready?"Add enable rule":"Finding installed apps…",ready?()->pick(null):null);
        SettingsFinder.reveal(this,content);
        if(!ready)return;
        for(String owner:EnableRules.targets(this)){
            List<String> helpers=EnableRules.helpers(this,owner);
            boolean includeGames=EnableRules.allGames(this,owner);
            if(helpers.isEmpty()&&!includeGames)continue;
            App trigger=app(owner);
            Ui.place(this,content,Ui.label(this,"When you open",13,colors.sub),12);
            Ui.place(this,content,appRow(trigger,false,false),2);
            if(!helpers.isEmpty()){
                Ui.place(this,content,Ui.label(this,"Enable first",13,colors.sub),4);
                for(String helper:helpers)Ui.place(this,content,appRow(app(helper),false,false),2);
            }
            if(includeGames)Ui.place(this,content,Ui.label(this,"Also enable every detected game",13,colors.text),4);
            TextView edit=Ui.action(this,"Edit rule",false,colors);
            edit.setContentDescription("Edit rule: "+trigger.label+" · "+owner);
            edit.setOnClickListener(v->pick(owner));
            Ui.place(this,content,edit,5);
        }
        if(EnableRules.targets(this).isEmpty()&&ready)
            Ui.place(this,content,Ui.label(this,"No rules yet.",14,colors.sub),10);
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
        LinkedHashSet<String> selected=new LinkedHashSet<>();
        if(editing)selected.addAll(EnableRules.helpers(this,owner));
        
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
        if(editing)build.setPositiveButton("Save rule",(d,w)->{
            if(!EnableRules.save(this,owner,new ArrayList<>(selected),games.isChecked()))
                Toast.makeText(this,"You can save up to 64 enable rules.",Toast.LENGTH_LONG).show();
            render();
        }).setNeutralButton("Remove rule",(d,w)->{EnableRules.save(this,owner,java.util.Collections.emptyList(),false);render();});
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
    }
    @Override protected void onDestroy(){
        if(dialog!=null)dialog.dismiss();
        if(loader!=null)loader.interrupt();
        super.onDestroy();
    }
}
