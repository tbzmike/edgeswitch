package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

/** Explicit, foreground picker. Its default is independent of the Android browser role. */
public final class WebBrowserPickerActivity extends Activity {
    static final String QUERY="browser_search_query",ENGINE="browser_search_engine",
            REMEMBER="remember_search_browser";
    private Thread lookup;
    private LinearLayout rows;
    private TextView status;
    private Ui.Palette palette;
    private WebSearchPolicy.Engine engine;
    private String query,url;
    private boolean settingsOnly;
    private boolean handled, rememberSelection;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        query=WebSearchPolicy.query(getIntent().getStringExtra(QUERY));
        engine=WebSearchPolicy.Engine.from(getIntent().getStringExtra(ENGINE));
        settingsOnly=!getIntent().hasExtra(QUERY);
        url=settingsOnly?null:WebSearchPolicy.resultUrl(engine,query);
        if(!settingsOnly&&url==null){finish();return;}
        palette=new Ui.Palette(this);
        ScrollView scroll=new ScrollView(this);
        LinearLayout col=new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,18);
        col.setPadding(pad,pad,pad,pad);
        col.setBackgroundColor(palette.bg);
        scroll.addView(col);
        setContentView(scroll);
        Ui.place(this,col,Ui.label(this,settingsOnly?"Default search browser":"Open web search in browser",21,palette.text),8);
        status=Ui.label(this,"Finding installed browsers…",14,palette.sub);
        Ui.place(this,col,status,8);
        rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);
        Ui.place(this,col,rows,0);
        TextView cancel=Ui.action(this,"Cancel",false,palette);
        cancel.setOnClickListener(v->finish());
        Ui.place(this,col,cancel,7);
    }
    @Override protected void onStart(){
        super.onStart();
        if(rows==null||handled)return;
        Thread task=new Thread(()->{
            List<WebSearch.Browser> choices=WebSearch.browsers(this);
            Thread owner=Thread.currentThread();
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()||lookup!=owner)return;
                lookup=null;render(choices);
            });
        },"EdgeSwitch browser picker");
        lookup=task;task.start();
    }
    @Override protected void onStop(){
        if(lookup!=null){lookup.interrupt();lookup=null;}
        super.onStop();
    }
    private void render(List<WebSearch.Browser> choices){
        rows.removeAllViews();
        boolean accounts=Ui.prefs(this).getBoolean(WebSearch.ACCOUNT_SESSION,false);
        CheckBox remember=new CheckBox(this);
        remember.setText("Set as default search browser");
        remember.setTextColor(palette.text);
        remember.setChecked(rememberSelection);
        remember.setOnCheckedChangeListener((v,on)->rememberSelection=on);
        if(!settingsOnly)Ui.place(this,rows,remember,5);
        boolean eligible=false;
        for(WebSearch.Browser browser:choices){
            boolean usable=accounts||browser.privateTabs;
            eligible|=usable;
            TextView button=Ui.action(this,browser.label+(browser.frozen?" · Frozen":"")
                    +(usable?"":" · No private tabs"),usable,palette);
            button.setContentDescription(browser.label+(usable?"":", private tabs unavailable"));
            button.setEnabled(usable);
            button.setOnClickListener(v->{
                if(handled)return;
                if(settingsOnly){WebSearch.setBrowserDefault(this,browser.pkg);handled=true;finish();return;}
                WebSearch.LaunchResult result=WebSearch.dispatch(this,engine,query,browser.pkg,
                        Ui.prefs(this).getBoolean(WebSearch.ACCOUNT_SESSION,false),remember.isChecked());
                if(result!=WebSearch.LaunchResult.OPENED&&result!=WebSearch.LaunchResult.ENABLING_BROWSER){
                    status.setText("Couldn’t open that browser in the selected mode.");return;
                }
                handled=true;
                if(result==WebSearch.LaunchResult.OPENED){
                    if(remember.isChecked())WebSearch.setBrowserDefault(this,browser.pkg);
                    WebRecents.remember(this,engine,query,System.currentTimeMillis());
                }
                finish();
            });
            Ui.place(this,rows,button,6);
        }
        if(choices.isEmpty())status.setText("No compatible web browser installed.");
        else if(!eligible){
            status.setText("These browsers cannot open private search tabs.");
            TextView normal=Ui.action(this,"Allow normal browser tabs",false,palette);
            normal.setOnClickListener(v->{
                Ui.prefs(this).edit().putBoolean(WebSearch.ACCOUNT_SESSION,true).apply();
                render(choices);
            });
            Ui.place(this,rows,normal,8);
        }
        else status.setText(accounts?"Uses the browser’s normal session.":"Only browsers with private tabs can be selected.");
        if(WebSearch.browserDefault(this)!=null){
            TextView clear=Ui.action(this,"Clear default browser",false,palette);
            clear.setOnClickListener(v->{WebSearch.setBrowserDefault(this,null);render(choices);});
            Ui.place(this,rows,clear,8);
        }
    }
}
