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
    private ChooserWindows windows;
    private static final int WINDOW_ENABLE=805;
    private int pendingWindow=ChooserWindows.NORMAL;private String pendingBrowser;private boolean pendingRemember;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        query=WebSearchPolicy.query(getIntent().getStringExtra(QUERY));
        engine=WebSearchPolicy.Engine.from(getIntent().getStringExtra(ENGINE));
        settingsOnly=!getIntent().hasExtra(QUERY);
        url=settingsOnly?null:WebSearchPolicy.resultUrl(engine,query);
        if(!settingsOnly&&url==null){finish();return;}
        if(!settingsOnly)windows=new ChooserWindows(this);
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
        if(windows!=null){ChooserLinkPreview.add(this,col,palette,url);Ui.place(this,col,windows.status(palette),4);}
        rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);
        Ui.place(this,col,rows,0);
        TextView cancel=Ui.action(this,"Cancel",false,palette);
        cancel.setOnClickListener(v->finish());
        Ui.place(this,col,cancel,7);
    }
    @Override protected void onStart(){
        super.onStart();
        if(rows==null||handled||pendingWindow!=ChooserWindows.NORMAL)return;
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
    private void openWindow(String pkg,boolean remember,int mode,boolean prepared){
        if(handled||settingsOnly||windows==null||isFinishing()||isDestroyed())return;
        WebSearch.Browser browser=WebSearch.browser(this,pkg);
        boolean accounts=Ui.prefs(this).getBoolean(WebSearch.ACCOUNT_SESSION,false);
        if(browser==null||!accounts&&!browser.privateTabs||!windows.can(mode,browser.component,true)){
            status.setText("That browser or window mode is no longer available.");return;
        }
        if(browser.frozen){
            if(prepared){status.setText("Browser is still frozen. Choose it again.");return;}
            try{
                pendingWindow=mode;pendingBrowser=pkg;pendingRemember=remember;
                Intent enable=new Intent(this,EnableActivity.class)
                        .putExtra(EnableActivity.TARGET,browser.component.flattenToString())
                        .putExtra(QUERY,query).putExtra(ENGINE,engine.id)
                        .putExtra(EnableActivity.WINDOW_THAW,true);
                startActivityForResult(enable,WINDOW_ENABLE);
            }catch(RuntimeException unavailable){pendingWindow=ChooserWindows.NORMAL;status.setText("Could not enable this browser.");}
            return;
        }
        if(!windows.open(mode,browser.component,options->WebSearch.openBrowser(this,url,pkg,
                Ui.prefs(this).getBoolean(WebSearch.ACCOUNT_SESSION,false),true,options),()->{
            handled=true;
            if(remember)WebSearch.setBrowserDefault(this,pkg);
            WebRecents.remember(this,engine,query,System.currentTimeMillis());
            finish();
        }))status.setText("Could not open the selected browser window.");
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=WINDOW_ENABLE)return;
        int mode=pendingWindow;pendingWindow=ChooserWindows.NORMAL;
        if(result==RESULT_OK&&mode!=ChooserWindows.NORMAL){
            rows.post(()->openWindow(pendingBrowser,pendingRemember,mode,true));
        }else status.setText("Browser was not enabled. Choose another app.");
    }
    @Override protected void onDestroy(){if(windows!=null)windows.close();super.onDestroy();}
    private void render(List<WebSearch.Browser> choices){
        if(windows!=null)windows.clearRows();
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
            android.view.View row=settingsOnly?PickerViews.withLeadingIcon(this,button,browser.component):windows.row(button,palette,browser.component,browser.label,usable,
                    mode->openWindow(browser.pkg,remember.isChecked(),mode,false));
            Ui.place(this,rows,row,6);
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
