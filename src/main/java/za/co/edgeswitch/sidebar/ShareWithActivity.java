package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** User-confirmed share routing; never posts or sends on the user's behalf. */
public class ShareWithActivity extends Activity {
    private static final int ENABLE=804;
    private Ui.Palette palette;
    private LinearLayout screen,rows;
    private PickerWindow picker;
    private ChooserWindows windows;
    private int pendingWindowMode=ChooserWindows.NORMAL;private boolean pendingWindowLink,restoredWindow;
    private boolean enabling, showBroad,shareText,rememberSelection;
    private String appQuery="",attemptedPackage;
    private boolean attemptedFrozen,retryRemember;
    private String retryComponent;
    private HandoffReport.Outcome problem;

    private void report(HandoffReport.Outcome outcome){
        HandoffReport.record(this,HandoffReport.Kind.SHARE,outcome,attemptedPackage,attemptedFrozen);
    }
    private int linkIndex;
    private List<WebLinkRouting.Choice> linkOptions=java.util.Collections.emptyList();
    private ScrollView body;
    private Thread loader;
    private ShareRouting.Payload payload;
    private List<ShareRouting.Choice> options;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        palette=new Ui.Palette(this);
        windows=new ChooserWindows(this);
        body=new ScrollView(this);
        screen=new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setFocusableInTouchMode(true);
        screen.requestFocus();
        screen.setBackgroundColor(palette.bg);
        int padding=Ui.dp(this,16);
        screen.setPadding(padding,padding,padding,padding);
        body.addView(screen,new ScrollView.LayoutParams(-1,-2));
        picker=PickerWindow.attach(this,body);
        if(state!=null&&state.getBoolean("fullscreen")&&!picker.fullscreen())picker.toggle();
        enabling=state!=null&&state.getBoolean("enabling");
        shareText=state!=null&&state.getBoolean("shareText");
        linkIndex=state==null?0:Math.max(0,state.getInt("linkIndex"));
        if(state!=null){
            appQuery=state.getString("appQuery","");
            attemptedPackage=state.getString("attemptedPackage");
            attemptedFrozen=state.getBoolean("attemptedFrozen");
            retryComponent=state.getString("retryComponent");
            retryRemember=state.getBoolean("retryRemember");
            pendingWindowMode=state.getInt("windowMode",ChooserWindows.NORMAL);
            pendingWindowLink=state.getBoolean("windowLink");restoredWindow=pendingWindowMode!=ChooserWindows.NORMAL;
            problem=HandoffReport.savedOutcome(state);
            showBroad=state.getBoolean("showBroad");
            rememberSelection=state.getBoolean("rememberSelection");
        }
        header();
        label(enabling?"Waiting for the selected app…":"Finding compatible apps…",15,palette.sub,screen);
        button("Cancel",this::finish,screen);
        if(!enabling)load();
    }

    protected boolean ownedSelection(){return false;}
    protected String pickerTitle(){return "Share with EdgeSwitch";}

    private void load(){
        loader=new Thread(()->{
            ShareRouting.Payload p=ShareRouting.inspect(this,getIntent(),true,ownedSelection());
            List<ShareRouting.Choice> matches=p==null?null:ShareRouting.choices(this,p);
            int index=p==null||p.links.isEmpty()?0:Math.min(linkIndex,p.links.size()-1);
            List<WebLinkRouting.Choice> web=p==null||p.links.isEmpty()?java.util.Collections.emptyList()
                    :WebLinkRouting.choices(this,p.links.get(index));
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()||enabling)return;
                payload=p;
                options=matches;
                linkIndex=index;
                linkOptions=web;
                if(attemptedPackage==null)report(p==null?HandoffReport.Outcome.UNAVAILABLE:
                        (p.isLink()&&!shareText?web.isEmpty():matches==null||matches.isEmpty())?
                        HandoffReport.Outcome.NO_MATCH:HandoffReport.Outcome.CHOOSER);
                render();
            });
        },"EdgeSwitch share picker");
        loader.start();
    }

    private void header(){
        if(windows!=null)windows.clearRows();
        screen.removeAllViews();
        screen.requestFocus();
        label(pickerTitle(),24,palette.text,screen);
        TextView size=Ui.action(this,picker.fullscreen()?"Floating window":"Full screen",false,palette);
        size.setOnClickListener(v->{
            picker.toggle();
            size.setText(picker.fullscreen()?"Floating window":"Full screen");
        });
        Ui.place(this,screen,size,6);
    }

    private void render(){
        header();
        if(payload==null||options==null){
            label("EdgeSwitch couldn’t read this share. Try sharing plain text or up to 32 attachments with read access.",15,palette.sub,screen);
            button("Close",this::finish,screen);
            return;
        }
        label(payload.description()+" · "+payload.type,14,palette.sub,screen);
        if(windows!=null)Ui.place(this,screen,windows.status(palette),4);
        if(payload.isLink()){
            if(!shareText){renderLinks();return;}
            button("Open a website instead",()->{problem=null;shareText=false;body.scrollTo(0,0);render();},screen);
        }
        ComponentName remembered=ShareRouting.remembered(this,payload);
        ShareRouting.Choice preferred=null;
        for(ShareRouting.Choice item:options)if(item.component.equals(remembered)){preferred=item;break;}
        if(remembered!=null&&preferred==null)ShareRouting.clear(this,payload);
        if(preferred!=null&&preferred.match<2){ShareRouting.clear(this,payload);preferred=null;}
        if(preferred!=null){
            label("Remembered: "+preferred.label,14,palette.sub,screen);
            button("Clear default",()->{ShareRouting.clear(this,payload);render();},screen);
        }else{
            TextView clear=Ui.action(this,"Clear default",false,palette);
            clear.setEnabled(false);
            clear.setAlpha(.5f);
            Ui.place(this,screen,clear,6);
        }
        CheckBox remember=new CheckBox(this);
        remember.setChecked(rememberSelection);
        remember.setOnCheckedChangeListener((button,checked)->rememberSelection=checked);
        remember.setTextColor(palette.text);
        remember.setText("Remember selected app for this share type");
        Ui.place(this,screen,remember,6);
        TextView status=Ui.label(this,"",14,palette.sub);
        Ui.place(this,screen,status,0);
        label("Hold an app for details and optional store lookup.",13,palette.sub,screen);
        if(options.stream().anyMatch(choice->choice.match<2))
            button(showBroad?"Hide unverified matches":"Show unverified matches",
                    ()->{showBroad=!showBroad;render();},screen);
        rows=new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        screen.addView(rows);
        ArrayList<ShareRouting.Choice> sorted=new ArrayList<>(options);
        if(preferred!=null){sorted.remove(preferred);sorted.add(0,preferred);}
        PickerAppSearch appSearch=new PickerAppSearch(rows,palette,appQuery,q->appQuery=q,
                "No installed app specifically declares support for this share.");
        for(ShareRouting.Choice choice:sorted){
            if(choice.match<2&&!showBroad)continue;
            String support=PickerMatch.explanation(true,payload.type,payload.isLink(),choice.match);
            View row=PickerViews.appRow(this,palette,choice.component,choice.label,support,choice.disabled,
                    ()->{if(!route(choice,remember.isChecked()))status.setText("That app or share is no longer available.");});
            row=windows.row(row,palette,choice.component,choice.label,true,mode->{if(!route(choice,remember.isChecked(),mode,false))status.setText("That app or window is unavailable.");});
            Ui.place(this,rows,row,6);
            appSearch.add(row,choice.label,choice.component,support,null);
        }
        appSearch.finish();
        if(problem!=null){
            Runnable retry=null;
            for(ShareRouting.Choice item:options)
                if(item.component.flattenToString().equals(retryComponent)&&(item.match>=2||showBroad)){
                    retry=()->{if(!route(item,retryRemember))status.setText("That app or share is no longer available.");};
                    break;
                }
            HandoffReport.recovery(this,screen,palette,problem,retry,!options.isEmpty());
        }
        button("Cancel",this::finish,screen);
    }

    private void renderLinks(){
        java.net.URI active=payload.links.get(linkIndex);
        String host=active.getHost();
        label("Open link · "+host,17,palette.text,screen);
        ChooserLinkPreview.add(this,screen,palette,SharedWebLinks.original(payload.text,active));
        if(payload.links.size()>1){
            button("Choose link ("+(linkIndex+1)+" of "+payload.links.size()+")",()->{
                String[] display=new String[payload.links.size()];
                for(int i=0;i<display.length;i++){
                    String full=payload.links.get(i).toASCIIString();
                    display[i]=(i+1)+". "+(full.length()<=150?full:full.substring(0,149)+"…");
                }
                new android.app.AlertDialog.Builder(this).setTitle("Choose a link")
                        .setSingleChoiceItems(display,linkIndex,(dialog,which)->{
                            dialog.dismiss();
                            if(which==linkIndex)return;
                            problem=null;linkIndex=which;linkOptions=java.util.Collections.emptyList();
                            header();label("Finding apps for this link…",14,palette.sub,screen);
                            load();
                        }).setNegativeButton("Cancel",null).show();
            },screen);
        }
        button("Share original text",()->{problem=null;shareText=true;body.scrollTo(0,0);render();},screen);
        TextView status=Ui.label(this,"",14,palette.sub);
        Ui.place(this,screen,status,1);
        PickerAppSearch appSearch=new PickerAppSearch(screen,palette,appQuery,q->appQuery=q,
                "No installed app or browser can open this link.");
        java.util.Set<String> matched=new java.util.HashSet<>();
        for(WebLinkRouting.Choice item:linkOptions)matched.add(item.component.getPackageName());
        new ChooserOtherApps(this,screen,palette,windows,matched);
        PickerAppSearch.Group site=null,browser=null;
        for(WebLinkRouting.Choice choice:linkOptions){
            if(choice.website&&site==null)site=appSearch.group(linkHeading("Apps for this website"));
            if(!choice.website&&browser==null)browser=appSearch.group(linkHeading("Web browsers"));
            String support=choice.frozen&&WebLinkRouting.deferred(choice.component)?"Verified site association; check exact link after enabling":choice.website?"Declared support for "+host:"Open this link in a browser";
            View row=PickerViews.appRow(this,palette,choice.component,choice.label,support,
                    choice.frozen,()->{if(!openLink(active,choice))status.setText("That app no longer handles this link.");});
            row=windows.row(row,palette,choice.component,choice.label,true,mode->{if(!openLink(active,choice,mode,false))status.setText("That app or window is unavailable.");});
            Ui.place(this,screen,row,6);
            appSearch.add(row,choice.label,choice.component,support,choice.website?site:browser);
        }
        appSearch.finish();
        if(problem!=null){
            Runnable retry=null;
            for(WebLinkRouting.Choice item:linkOptions)
                if(item.component.flattenToString().equals(retryComponent)){
                    retry=()->{if(!openLink(active,item))status.setText("That app no longer handles this link.");};
                    break;
                }
            HandoffReport.recovery(this,screen,palette,problem,retry,!linkOptions.isEmpty());
        }
        button("Cancel",this::finish,screen);
    }

    private View linkHeading(String text){
        TextView heading=Ui.label(this,text,15,palette.text);
        heading.setAccessibilityHeading(true);
        Ui.place(this,screen,heading,6);
        return heading;
    }

    private boolean openLink(java.net.URI url,WebLinkRouting.Choice choice){return openLink(url,choice,ChooserWindows.NORMAL,false);}
    private boolean openLink(java.net.URI url,WebLinkRouting.Choice choice,int mode,boolean prepared) {
        if(enabling||isFinishing()||isDestroyed()||mode!=ChooserWindows.NORMAL&&!windows.can(mode,choice.component,true))return false;
        problem=null;retryComponent=choice.component.flattenToString();
        attemptedPackage=choice.component.getPackageName();attemptedFrozen=choice.frozen;
        WebLinkRouting.Choice live=WebLinkRouting.find(this,url,choice.component);
        if(live==null){report(HandoffReport.Outcome.UNAVAILABLE);return false;}
        try{
            if(prepared&&live.frozen)return false;
            if(live.frozen||!prepared&&EnableRules.configured(this,live.component.getPackageName())){
                Intent request=WebLinkRouting.view(url).setClass(this,EnableActivity.class)
                        .putExtra(WebLinkRouting.PRIVATE_REQUEST,true)
                        .putExtra(WebLinkRouting.REQUIRE_SITE_MATCH,live.website)
                        .putExtra(EnableActivity.TARGET,(WebLinkRouting.deferred(choice.component)?choice.component:live.component).flattenToString());
                if(mode!=ChooserWindows.NORMAL)request.putExtra(EnableActivity.WINDOW_THAW,true);
                pendingWindowMode=mode;pendingWindowLink=true;restoredWindow=false;
                report(HandoffReport.Outcome.WAITING);
                startActivityForResult(request,ENABLE);
                enabling=true;
                return true;
            }
            if(mode!=ChooserWindows.NORMAL)return windows.open(mode,live.component,options->WebLinkRouting.openWindow(this,url,choice.component,live.website,true,options),
                    ()->{report(HandoffReport.Outcome.OPENED);finish();});
            if(AppLockController.intercept(this,live.component.getPackageName(),live.component.getClassName(),
                    ()->openLink(url,choice)))return true;
            if(!WebLinkRouting.open(this,url,choice.component,live.website)){report(HandoffReport.Outcome.UNAVAILABLE);return false;}
            report(HandoffReport.Outcome.OPENED);
            finish();return true;
        }catch(RuntimeException unavailable){report(HandoffReport.Outcome.UNAVAILABLE);return false;}
    }

    private boolean route(ShareRouting.Choice choice,boolean remember){return route(choice,remember,ChooserWindows.NORMAL,false);}
    private boolean route(ShareRouting.Choice choice,boolean remember,int mode,boolean prepared){
        if(enabling||isFinishing()||mode!=ChooserWindows.NORMAL&&!windows.can(mode,choice.component,true))return false;
        problem=null;retryComponent=choice.component.flattenToString();retryRemember=remember;
        attemptedPackage=choice.component.getPackageName();attemptedFrozen=choice.disabled;
        ShareRouting.Choice live=ShareRouting.find(this,payload,choice.component);
        if(live==null||live.match<2&&!showBroad){report(HandoffReport.Outcome.UNAVAILABLE);return false;}
        boolean save=remember&&live.match>=2;
        try{
            if(prepared&&live.disabled)return false;
            if(live.disabled||!prepared&&EnableRules.configured(this,live.component.getPackageName())){
                Intent keep=payload.intent().setClass(this,EnableActivity.class)
                        .putExtra(ShareRouting.PRIVATE_REQUEST,true)
                        .putExtra(ShareRouting.INTERNAL_BATCH,payload.ownedSelection)
                        .putExtra(EnableActivity.TARGET,live.component.flattenToString())
                        .putExtra("keep_share_app",save);
                if(mode!=ChooserWindows.NORMAL)keep.putExtra(EnableActivity.WINDOW_THAW,true);
                pendingWindowMode=mode;pendingWindowLink=false;restoredWindow=false;
                report(HandoffReport.Outcome.WAITING);
                startActivityForResult(keep,ENABLE);
                enabling=true;
                return true;
            }
            final ShareRouting.Payload original=payload;
            if(mode!=ChooserWindows.NORMAL)return windows.open(mode,live.component,options->payload==original&&ShareRouting.launchWindow(this,original,live.component,options),
                    ()->{report(HandoffReport.Outcome.OPENED);if(save)ShareRouting.remember(this,original,live.component);finish();});
            if(AppLockController.intercept(this,live.component.getPackageName(),live.component.getClassName(),()->{
                if(payload==original)route(choice,remember);
            }))return true;
            if(!ShareRouting.launch(this,payload,live.component)){report(HandoffReport.Outcome.UNAVAILABLE);return false;}
            report(HandoffReport.Outcome.OPENED);
            if(save)ShareRouting.remember(this,payload,live.component);
            finish();
            return true;
        }catch(RuntimeException unavailable){report(HandoffReport.Outcome.UNAVAILABLE);return false;}
    }

    private void button(String title,Runnable action,LinearLayout parent){
        TextView button=Ui.action(this,title,false,palette);
        button.setMinHeight(Ui.dp(this,48));
        button.setOnClickListener(v->action.run());
        Ui.place(this,parent,button,6);
    }
    private void label(String title,int size,int color,LinearLayout parent){
        Ui.place(this,parent,Ui.label(this,title,size,color),6);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=ENABLE)return;
        enabling=false;
        problem=result==RESULT_OK?null:HandoffReport.result(result,data);
        report(HandoffReport.result(result,data));
        if(result==RESULT_OK&&pendingWindowMode!=ChooserWindows.NORMAL){
            final int mode=pendingWindowMode;final boolean link=pendingWindowLink;pendingWindowMode=ChooserWindows.NORMAL;
            screen.post(()->{
                ComponentName component=retryComponent==null?null:ComponentName.unflattenFromString(retryComponent);
                if(!restoredWindow&&payload!=null&&component!=null){
                    if(link&&!payload.links.isEmpty()){
                        java.net.URI url=payload.links.get(Math.min(linkIndex,payload.links.size()-1));
                        WebLinkRouting.Choice current=WebLinkRouting.find(this,url,component);
                        if(current!=null&&openLink(url,WebLinkRouting.deferred(component)?new WebLinkRouting.Choice(component,current.label,current.website,current.frozen):current,mode,true))return;
                    }else{
                        ShareRouting.Choice current=ShareRouting.find(this,payload,component);
                        if(current!=null&&route(current,retryRemember,mode,true))return;
                    }
                }
                restoredWindow=false;
                if(payload!=null)render();else load();
                android.widget.Toast.makeText(this,"App enabled. Choose its window action again.",android.widget.Toast.LENGTH_LONG).show();
            });return;
        }
        pendingWindowMode=ChooserWindows.NORMAL;
        if(result==RESULT_OK){finish();return;}
        if(payload!=null)render();else load();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putBoolean("enabling",enabling);
        state.putInt("windowMode",pendingWindowMode);state.putBoolean("windowLink",pendingWindowLink);
        state.putBoolean("shareText",shareText);
        state.putString("appQuery",appQuery);
        state.putString("attemptedPackage",attemptedPackage);
        state.putBoolean("attemptedFrozen",attemptedFrozen);
        state.putString("retryComponent",retryComponent);
        state.putBoolean("retryRemember",retryRemember);
        HandoffReport.saveOutcome(state,problem);
        state.putBoolean("showBroad",showBroad);
        state.putBoolean("rememberSelection",rememberSelection);
        state.putInt("linkIndex",linkIndex);
        state.putBoolean("fullscreen",picker.fullscreen());
    }
    @Override protected void onDestroy(){
        if(loader!=null)loader.interrupt();
        if(windows!=null)windows.close();
        super.onDestroy();
    }
}
