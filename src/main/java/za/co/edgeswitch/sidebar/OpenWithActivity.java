package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.view.WindowInsets;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

/** Receives an Android file chooser handoff, then delegates the same URI to a compatible viewer. */
public final class OpenWithActivity extends Activity {
    private static final int ENABLE_FILE=702;
    private final CancellationSignal signal=new CancellationSignal();
    private Thread loader;
    private Ui.Palette palette;
    private LinearLayout rows;
    private boolean routing;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        palette=new Ui.Palette(this);
        setScreen();
        if(state!=null&&state.getBoolean("enabling")) {
            routing=true;
            label("Opening the file…",15,palette.sub);
            return;
        }
        label("Finding apps that can open this file…",15,palette.sub);
        action("Cancel",this::finish);
        final Intent request=getIntent();
        loader=new Thread(()->{
            FilesOpener.File file=FilesOpener.inspectReceived(this,request,signal);
            if(signal.isCanceled())return;
            List<FilesOpener.Choice> choices=file==null?java.util.Collections.emptyList():FilesOpener.choices(this,file);
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()||signal.isCanceled())return;
                if(file==null) {
                    message("EdgeSwitch couldn’t read this file. Open a single file from an app that grants read access.");
                    return;
                }
                FilesOpener.Choice remembered=FilesOpener.remembered(this,file,choices);
                if(remembered!=null && route(file,remembered,true))return;
                // A plain external VIEW intent cannot prove a chooser gesture. A disabled
                // viewer requires a direct choice unless the user previously approved it.
                if(choices.size()==1&&!choices.get(0).disabled&&route(file,choices.get(0),false))return;
                showChoices(file,choices);
            });
        },"EdgeSwitch file routing");
        loader.start();
    }

    private void setScreen() {
        int pad=Ui.dp(this,20);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(palette.bg);
        rows=new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(pad,pad,pad,pad);
        scroll.addView(rows,new ScrollView.LayoutParams(-1,-2));
        if(Build.VERSION.SDK_INT>=30)scroll.setOnApplyWindowInsetsListener((v,insets)->{
            Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            rows.setPadding(pad+safe.left,pad+safe.top,pad+safe.right,pad+safe.bottom);
            return insets;
        });
        else scroll.setFitsSystemWindows(true);
        setContentView(scroll);
    }

    private void showChoices(FilesOpener.File file,List<FilesOpener.Choice> choices) {
        if(choices.isEmpty()) {
            message("No compatible viewer is installed for "+file.mime+".");
            return;
        }
        rows.removeAllViews();
        label("Open with EdgeSwitch",24,palette.text);
        label(file.title+" · "+file.mime,15,palette.sub);
        CheckBox remember=new CheckBox(this);
        if(file.key!=null){
            remember.setTextColor(palette.text);
            remember.setText("Remember this viewer for this file type, even if it needs re-enabling");
            Ui.place(this,rows,remember,10);
        }
        TextView error=Ui.label(this,"",14,palette.sub);
        Ui.place(this,rows,error,0);
        for(FilesOpener.Choice choice:choices)action(choice.label+(choice.disabled?" · Enable and open":""),()->{
            if(!route(file,choice,remember.isChecked()))
                error.setText("This viewer or file is no longer available.");
        });
        action("Cancel",this::finish);
    }

    private boolean route(FilesOpener.File file,FilesOpener.Choice choice,boolean remember) {
        if(routing||isFinishing()||isDestroyed())return false;
        try {
            if(choice.disabled) {
                if(!FilesOpener.canEnableReceived(this,file,choice))return false;
                Intent enable=EnableActivity.forFile(this,file,choice,remember);
                // Keep the original inbound grant owner alive while the private activity
                // handles Android Settings or waits for root/Shizuku authorization.
                enable.setFlags(enable.getFlags()&~Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivityForResult(enable,ENABLE_FILE);
                routing=true;
                return true;
            }
            if(!FilesOpener.launch(this,file,choice))return false;
            if(remember)FilesOpener.remember(this,file,choice);
            routing=true;
            finish();
            return true;
        } catch(RuntimeException unavailable){return false;}
    }

    private void message(String reason) {
        rows.removeAllViews();
        label("Open with EdgeSwitch",24,palette.text);
        label(reason,15,palette.sub);
        action("Close",this::finish);
    }

    private void label(String text,int size,int color) {
        Ui.place(this,rows,Ui.label(this,text,size,color),8);
    }
    private void action(String title,Runnable task) {
        TextView button=Ui.action(this,title,false,palette);
        button.setMinHeight(Ui.dp(this,48));
        button.setOnClickListener(v->task.run());
        Ui.place(this,rows,button,8);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==ENABLE_FILE)finish();
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("enabling",routing);
    }
    @Override protected void onDestroy() {
        signal.cancel();
        if(loader!=null)loader.interrupt();
        super.onDestroy();
    }
}
