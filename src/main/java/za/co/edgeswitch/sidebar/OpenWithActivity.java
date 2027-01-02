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
    private static final int ENABLE_FILE=702, VIEW_FILE=703;
    private final CancellationSignal signal=new CancellationSignal();
    private Thread loader;
    private Ui.Palette palette;
    private LinearLayout rows;
    private boolean routing,rememberSelection,skipAutomaticDefault;
    private String appQuery="";
    private String pendingComponent,pendingMime;
    private boolean pendingRemember,thawDelivered,pendingFrozen;

    private void report(HandoffReport.Outcome outcome){
        HandoffReport.record(this,HandoffReport.Kind.FILE,outcome,
                HandoffReport.packageFor(pendingComponent),pendingFrozen);
    }
    private PickerWindow picker;
    private ChooserWindows windows;
    private int pendingWindow=ChooserWindows.NORMAL;private boolean restoredWindow;
    private HandoffReport.Outcome problem;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        palette=new Ui.Palette(this);
        if(state!=null){
            problem=HandoffReport.savedOutcome(state);
            appQuery=state.getString("appQuery","");
            pendingComponent=state.getString("pendingComponent");
            pendingMime=state.getString("pendingMime");
            pendingRemember=state.getBoolean("pendingRemember");
            pendingFrozen=state.getBoolean("pendingFrozen");
            pendingWindow=state.getInt("windowMode",ChooserWindows.NORMAL);restoredWindow=pendingWindow!=ChooserWindows.NORMAL;
            thawDelivered=state.getBoolean("thawDelivered");
            rememberSelection=state.getBoolean("rememberSelection");
            skipAutomaticDefault=state.getBoolean("skipAutomaticDefault");
        }
        setScreen(state!=null&&state.getBoolean("fullscreen"));
        if(state!=null&&state.getBoolean("enabling")) {
            routing=true;
            label("Opening the file…",15,palette.sub);
            if(thawDelivered)deliverAfterThaw();
            return;
        }
        label("Finding apps that can open this file…",15,palette.sub);
        action("Cancel",this::finish);
        final Intent request=getIntent();
        loader=new Thread(()->{
            FilesOpener.File file=FilesOpener.inspectReceived(this,request,signal);
            if(signal.isCanceled())return;
            List<FilesOpener.Choice> choices=file==null?java.util.Collections.emptyList():FilesOpener.choices(this,file);
            List<FilesOpener.InstalledApp> others=file==null?java.util.Collections.emptyList():FilesOpener.otherInstalled(this,choices);
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()||signal.isCanceled())return;
                if(file==null) {
                    report(HandoffReport.Outcome.UNAVAILABLE);
                    message("EdgeSwitch couldn’t read this file. Open a single file from an app that grants read access.");
                    return;
                }
                FilesOpener.Choice remembered=FilesOpener.remembered(this,file,choices);
                if(!skipAutomaticDefault&&remembered!=null && route(file,remembered,true))return;
                if(pendingComponent==null)report(choices.isEmpty()?HandoffReport.Outcome.NO_MATCH:HandoffReport.Outcome.CHOOSER);
                showChoices(file,choices,others);
            });
        },"EdgeSwitch file routing");
        loader.start();
    }

    private void setScreen(boolean fullscreen) {
        int pad=Ui.dp(this,20);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        rows=new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setFocusableInTouchMode(true);
        rows.requestFocus();
        rows.setPadding(pad,pad,pad,pad);
        scroll.addView(rows,new ScrollView.LayoutParams(-1,-2));
        if(Build.VERSION.SDK_INT>=30)scroll.setOnApplyWindowInsetsListener((v,insets)->{
            Insets safe=picker!=null&&picker.fullscreen()?
                    insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()):Insets.NONE;
            rows.setPadding(pad+safe.left,pad+safe.top,pad+safe.right,pad+safe.bottom);
            return insets;
        });
        else scroll.setFitsSystemWindows(true);
        picker=PickerWindow.attach(this,scroll);
        picker.setFullscreen(fullscreen);
    }

    private void showChoices(FilesOpener.File file,List<FilesOpener.Choice> choices,List<FilesOpener.InstalledApp> others) {
        if(windows==null)windows=new ChooserWindows(this);else windows.clearRows();
        rows.removeAllViews();
        rows.requestFocus();
        header();
        label(file.title+" · "+file.mime,15,palette.sub);
        Ui.place(this,rows,windows.status(palette),4);
        CheckBox remember=new CheckBox(this);
        remember.setChecked(rememberSelection);
        remember.setOnCheckedChangeListener((button,checked)->rememberSelection=checked);
        if(file.key!=null){
            remember.setTextColor(palette.text);
            remember.setText("Remember this viewer for this file type, even if it needs re-enabling");
            Ui.place(this,rows,remember,10);
        }
        FilesOpener.Choice saved=FilesOpener.remembered(this,file,choices);
        TextView current=saved==null?null:Ui.label(this,"Default: "+saved.label,13,palette.sub);
        if(current!=null)Ui.place(this,rows,current,4);
        TextView clear=Ui.action(this,"Clear default for this type",false,palette);
        clear.setEnabled(saved!=null);
        if(saved==null)clear.setAlpha(.62f);
        clear.setOnClickListener(v->{
            FilesOpener.forget(this,file);
            if(current!=null)current.setVisibility(android.view.View.GONE);
            clear.setEnabled(false);
            clear.setAlpha(.62f);
        });
        Ui.place(this,rows,clear,6);
        TextView error=Ui.label(this,"",14,palette.sub);
        Ui.place(this,rows,error,0);
        label("Hold an app for details and optional store lookup.",13,palette.sub);
        PickerAppSearch appSearch=new PickerAppSearch(rows,palette,appQuery,q->appQuery=q,
                "No installed app specifically declares support for this file.");
        TextView compatible=Ui.label(this,"File viewers",15,palette.text);
        Ui.place(this,rows,compatible,8);
        PickerAppSearch.Group viewers=appSearch.group(compatible);
        for(FilesOpener.Choice choice:choices){
            android.view.View row=PickerViews.appRow(this,palette,choice.component,choice.label,
                    choice.explanation(),choice.disabled,()->{
                        if(!route(file,choice,remember.isChecked()))
                            error.setText("This viewer or file is no longer available.");
                    });
            row=windows.row(row,palette,choice.component,choice.label,true,mode->{if(!route(file,choice,remember.isChecked(),mode))error.setText("This viewer or window is no longer available.");});
            Ui.place(this,rows,row,8);
            appSearch.add(row,choice.label,choice.component,choice.explanation(),viewers);
        }
        TextView all=Ui.label(this,"Other installed apps",15,palette.text);
        Ui.place(this,rows,all,12);
        PickerAppSearch.Group other=appSearch.group(all);
        for(FilesOpener.InstalledApp app:others){
            android.content.ComponentName identity=new android.content.ComponentName(app.pkg,app.pkg);
            String support="No declared viewer for "+file.mime;
            android.view.View row=PickerViews.appRow(this,palette,identity,app.label,support,app.disabled,
                    ()->android.widget.Toast.makeText(this,app.label+" cannot open "+file.mime+" through Android’s file-view intent.",android.widget.Toast.LENGTH_LONG).show());
            row=windows.row(row,palette,identity,app.label,false,mode->{});
            Ui.place(this,rows,row,8);
            appSearch.add(row,app.label,identity,support,other);
        }
        appSearch.finish();
        if(problem!=null){
            Runnable retry=null;
            for(FilesOpener.Choice candidate:choices)
                if(candidate.component.flattenToString().equals(pendingComponent)&&candidate.mime.equals(pendingMime)){
                    retry=()->{if(!route(file,candidate,pendingRemember))error.setText("This viewer or file is no longer available.");};
                    break;
                }
            HandoffReport.recovery(this,rows,palette,problem,retry,!choices.isEmpty());
        }
        action("Cancel",this::finish);
    }

    private boolean route(FilesOpener.File file,FilesOpener.Choice choice,boolean remember){return route(file,choice,remember,ChooserWindows.NORMAL);}
    private boolean route(FilesOpener.File file,FilesOpener.Choice choice,boolean remember,int mode) {
        if(routing||isFinishing()||isDestroyed()||mode!=ChooserWindows.NORMAL&&(windows==null||!windows.can(mode,choice.component,true)))return false;
        if(mode==ChooserWindows.NORMAL&&windows!=null)windows.clearSelection();
        pendingWindow=mode;restoredWindow=false;
        pendingComponent=choice.component.flattenToString();
        pendingFrozen=choice.disabled;
        pendingMime=choice.mime;
        pendingRemember=remember;
        problem=null;
        try {
            if(choice.disabled||EnableRules.configured(this,choice.component.getPackageName())) {
                if(!FilesOpener.canEnableReceived(this,file,choice)){report(HandoffReport.Outcome.UNAVAILABLE);return false;}
                Intent enable=EnableActivity.forFile(this,file,choice,remember);
                // Keep the original inbound grant owner alive while the private activity
                // handles Android Settings or waits for root/Shizuku authorization.
                enable.setFlags(enable.getFlags()&~Intent.FLAG_ACTIVITY_NEW_TASK);
                pendingComponent=choice.component.flattenToString();
                pendingMime=choice.mime;
                pendingRemember=remember;
                report(HandoffReport.Outcome.WAITING);
                startActivityForResult(enable,ENABLE_FILE);
                routing=true;
                return true;
            }
            return openViewer(file,choice,remember,mode);
        } catch(RuntimeException unavailable){report(HandoffReport.Outcome.UNAVAILABLE);return false;}
    }

    private boolean openViewer(FilesOpener.File file,FilesOpener.Choice choice,boolean remember,int mode){
        if(mode!=ChooserWindows.NORMAL)return windows!=null&&windows.open(mode,choice.component,options->FilesOpener.launchWindow(this,file,choice,options),()->{
            report(HandoffReport.Outcome.OPENED);if(remember)FilesOpener.remember(this,file,choice);finish();
        });
        if(!FilesOpener.launchExternal(this,file,choice,VIEW_FILE)){report(HandoffReport.Outcome.UNAVAILABLE);return false;}
        report(HandoffReport.Outcome.OPENED);
        thawDelivered=false;
        routing=true;
        if(remember)FilesOpener.remember(this,file,choice);
        return true;
    }

    private void deliverAfterThaw(){
        thawDelivered=true;
        final String component=pendingComponent,mime=pendingMime;
        final boolean remember=pendingRemember;
        loader=new Thread(()->{
            FilesOpener.File file=FilesOpener.inspectReceived(this,getIntent(),signal);
            List<FilesOpener.Choice> candidates=file==null?java.util.Collections.emptyList():FilesOpener.choices(this,file);
            FilesOpener.Choice selected=null;
            for(FilesOpener.Choice candidate:candidates)
                if(!candidate.disabled&&candidate.component!=null&&candidate.component.flattenToString().equals(component)
                        &&candidate.mime.equals(mime)){selected=candidate;break;}
            final FilesOpener.Choice ready=selected;
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()||signal.isCanceled())return;
                int mode=pendingWindow;pendingWindow=ChooserWindows.NORMAL;
                if(ready!=null&&!restoredWindow&&openViewer(file,ready,remember,mode))return;
                restoredWindow=false;
                problem=HandoffReport.Outcome.UNAVAILABLE;
                report(problem);
                routing=false;
                thawDelivered=false;
                skipAutomaticDefault=true;
                if(file==null)message("The original file is no longer available. Open it again from its source.");
                else {
                    recreate();
                    android.widget.Toast.makeText(this,"Could not deliver the file to the selected viewer.",android.widget.Toast.LENGTH_LONG).show();
                }
            });
        },"EdgeSwitch deliver thawed viewer");
        loader.start();
    }

    private void message(String reason) {
        rows.removeAllViews();
        header();
        label(reason,15,palette.sub);
        action("Close",this::finish);
    }

    private void header() {
        label("Open with EdgeSwitch",24,palette.text);
        TextView size=Ui.action(this,picker.fullscreen()?"Floating window":"Full screen",false,palette);
        size.setOnClickListener(v->{
            picker.toggle();
            size.setText(picker.fullscreen()?"Floating window":"Full screen");
        });
        Ui.place(this,rows,size,4);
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
        if(request==ENABLE_FILE){
            if(result==RESULT_OK)deliverAfterThaw();
            else {problem=HandoffReport.result(result,data);report(problem);routing=false;skipAutomaticDefault=true;recreate();}
        }else if(request==VIEW_FILE){
            finish();
        }
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        HandoffReport.saveOutcome(state,problem);
        state.putBoolean("enabling",routing);
        state.putString("pendingComponent",pendingComponent);
        state.putString("pendingMime",pendingMime);
        state.putInt("windowMode",pendingWindow);
        state.putBoolean("pendingRemember",pendingRemember);
        state.putBoolean("pendingFrozen",pendingFrozen);
        state.putBoolean("thawDelivered",thawDelivered);
        state.putString("appQuery",appQuery);
        state.putBoolean("rememberSelection",rememberSelection);
        state.putBoolean("skipAutomaticDefault",skipAutomaticDefault);
        state.putBoolean("fullscreen",picker.fullscreen());
    }
    @Override public void onWindowFocusChanged(boolean hasFocus){
        super.onWindowFocusChanged(hasFocus);
        if(!hasFocus&&windows!=null)windows.clearSelection();
    }
    @Override protected void onDestroy() {
        signal.cancel();
        if(windows!=null)windows.close();
        if(loader!=null)loader.interrupt();
        super.onDestroy();
    }
}
