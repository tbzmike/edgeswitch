package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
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

    private static final class App {
        final String label,pkg;
        final boolean launchable;
        App(String label,String pkg,boolean launchable){this.label=label;this.pkg=pkg;this.launchable=launchable;}
        String display(){return label+" · "+pkg;}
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
            runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){apps.addAll(catalog);ready=true;render();}});
        },"EdgeSwitch enable rule app picker");
        loader.start();
    }

    private List<App> listApps(){
        PackageManager pm=getPackageManager();
        Set<String> launchable=new HashSet<>();
        Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for(ResolveInfo result:pm.queryIntentActivities(launcher,AppLaunch.MATCH_INACTIVE))
            if(result.activityInfo!=null&&result.activityInfo.exported)launchable.add(result.activityInfo.packageName);
        List<App> list=new ArrayList<>();
        for(ApplicationInfo info:pm.getInstalledApplications(AppLaunch.MATCH_INACTIVE)){
            if(Thread.currentThread().isInterrupted())break;
            String pkg=info.packageName;
            if(!EnableRules.valid(this,pkg))continue;
            String label=info.loadLabel(pm).toString().replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]"," ").trim();
            if(label.isEmpty())label=pkg;
            if(label.length()>100)label=label.substring(0,100);
            list.add(new App(label,pkg,launchable.contains(pkg)));
        }
        list.sort(Comparator.comparing((App a)->a.label,String.CASE_INSENSITIVE_ORDER).thenComparing(a->a.pkg));
        return list;
    }

    private void render(){
        content.removeAllViews();
        Ui.place(this,content,Ui.label(this,"Enable rules",28,colors.text),8);
        Ui.place(this,content,Ui.label(this,
                "When you open an app or its shortcut from the EdgeSwitch panel, enable the helper apps you choose first. Helpers stay enabled. No background checks.",
                15,colors.sub),8);
        Ui.place(this,content,Ui.label(this,"Uses the root or Shizuku enable permission you’ve already turned on.",13,colors.sub),4);
        action(ready?"Add enable rule":"Finding installed apps…",ready?()->pick(null):null);
        SettingsFinder.reveal(this,content);
        for(String owner:EnableRules.targets(this)){
            List<String> helpers=EnableRules.helpers(this,owner);
            boolean includeGames=EnableRules.allGames(this,owner);
            if(helpers.isEmpty()&&!includeGames)continue;
            String mode=includeGames?"Every detected game":"";
            if(!helpers.isEmpty())mode+=(includeGames?" + ":"")+helpers.size()+" helper"+(helpers.size()==1?"":"s");
            action(label(owner)+" · "+mode,ready?()->pick(owner):null);
        }
        if(EnableRules.targets(this).isEmpty()&&ready)
            Ui.place(this,content,Ui.label(this,"No rules yet.",14,colors.sub),10);
    }

    private String label(String pkg){
        for(App app:apps)if(app.pkg.equals(pkg))return app.label;
        return pkg;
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
        if(editing)selected.removeIf(pkg->!EnableRules.installed(this,pkg));
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,15);
        box.setPadding(pad,0,pad,0);
        EditText search=new EditText(this);
        search.setSingleLine(true);
        search.setHint("Search app name or package");
        box.addView(search);
        CheckBox games=new CheckBox(this);
        if(editing){
            games.setText("Every detected game");
            games.setContentDescription("Every detected game");
            games.setChecked(EnableRules.allGames(this,owner));
            box.addView(games);
            TextView detail=Ui.label(this,"Also enable apps Android marks as games. The game check runs only when you open this rule’s app.",13,colors.sub);
            box.addView(detail);
        }
        ListView items=new ListView(this);
        items.setChoiceMode(editing?ListView.CHOICE_MODE_MULTIPLE:ListView.CHOICE_MODE_NONE);
        box.addView(items,new LinearLayout.LayoutParams(-1,Ui.dp(this,editing?245:310)));
        List<App> shown=new ArrayList<>();
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,
                editing?android.R.layout.simple_list_item_multiple_choice:android.R.layout.simple_list_item_1);
        items.setAdapter(adapter);
        Runnable filter=()->{
            shown.clear();
            adapter.clear();
            items.clearChoices();
            String needle=search.getText().toString().trim().toLowerCase(Locale.ROOT);
            for(App app:apps){
                if(editing?owner.equals(app.pkg):!app.launchable)continue;
                if(!app.display().toLowerCase(Locale.ROOT).contains(needle))continue;
                shown.add(app);adapter.add(app.display());
                if(editing&&selected.contains(app.pkg))items.setItemChecked(shown.size()-1,true);
            }
        };
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){filter.run();}
            public void afterTextChanged(Editable s){}
        });
        AlertDialog.Builder build=new AlertDialog.Builder(this)
                .setTitle(editing?"Helpers for "+label(owner):"Choose the app you open")
                .setView(box).setNegativeButton("Cancel",null);
        if(editing)build.setPositiveButton("Save rule",(d,w)->{
            if(!EnableRules.save(this,owner,new ArrayList<>(selected),games.isChecked()))
                Toast.makeText(this,"You can save up to 64 enable rules.",Toast.LENGTH_LONG).show();
            render();
        }).setNeutralButton("Remove rule",(d,w)->{EnableRules.save(this,owner,java.util.Collections.emptyList(),false);render();});
        dialog=build.create();
        dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        items.setOnItemClickListener((a,v,i,id)->{
            if(i<0||i>=shown.size())return;
            String pkg=shown.get(i).pkg;
            if(!editing){dialog.dismiss();pick(pkg);return;}
            if(!items.isItemChecked(i))selected.remove(pkg);
            else if(selected.size()<EnableRules.MAX_HELPERS)selected.add(pkg);
            else {
                items.setItemChecked(i,false);
                Toast.makeText(this,"Choose up to 8 helper apps.",Toast.LENGTH_SHORT).show();
            }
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
