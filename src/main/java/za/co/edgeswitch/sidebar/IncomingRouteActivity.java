package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.net.URI;
import java.util.List;

/** Only runs for a foreground link handoff. No network fetches or browsing log. */
public class IncomingRouteActivity extends Activity {
    private int sequence=313, awaiting;
    private URI uri;
    private String originalLink;
    private String attemptedPackage;
    private String appQuery="";
    private boolean attemptedFrozen,retryApproval;
    private String retryComponent,retryKey;
    private HandoffReport.Outcome problem;

    private HandoffReport.Kind kind(){return mail?HandoffReport.Kind.EMAIL:HandoffReport.Kind.WEB;}
    private void report(HandoffReport.Outcome outcome){
        HandoffReport.record(this,kind(),outcome,attemptedPackage,attemptedFrozen);
    }
    private boolean mail,waiting,auto,quiet,scannerAuto;
    private volatile boolean stopped;
    private Thread lookup;
    private CheckBox remember;
    private TextView status;
    private LinearLayout rows;
    private ScrollView scroll;
    private Ui.Palette colors;
    private ChooserWindows windows;
    private int windowMode=ChooserWindows.NORMAL;private boolean restoredWindow;private Runnable windowResume;

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        present(getIntent(),saved);
    }

    @Override protected void onNewIntent(Intent next){
        super.onNewIntent(next);
        setIntent(next);
        present(next,null);
        // Android calls onResume again after delivering the replacement intent.
    }

    private void present(Intent source,Bundle saved){
        if(lookup!=null){lookup.interrupt();lookup=null;}
        if(windows!=null){windows.close();windows=null;}
        windowMode=saved==null?ChooserWindows.NORMAL:saved.getInt("windowMode",ChooserWindows.NORMAL);
        restoredWindow=saved!=null&&windowMode!=ChooserWindows.NORMAL;
        remember=null;
        appQuery=saved==null?"":saved.getString("appQuery","");
        attemptedPackage=saved==null?null:saved.getString("attemptedPackage");
        attemptedFrozen=saved!=null&&saved.getBoolean("attemptedFrozen");
        retryComponent=saved==null?null:saved.getString("retryComponent");
        retryKey=saved==null?null:saved.getString("retryKey");
        retryApproval=saved!=null&&saved.getBoolean("retryApproval");
        problem=HandoffReport.savedOutcome(saved);
        awaiting=0;
        waiting=false;
        String action=source.getAction(),raw=source.getDataString();
        mail=raw!=null&&raw.regionMatches(true,0,"mailto:",0,7);
        boolean allowed=Intent.ACTION_VIEW.equals(action)||mail&&Intent.ACTION_SENDTO.equals(action);
        uri=!allowed?null:mail?RouteInput.mail(raw):SharedWebLinks.parse(raw,false);
        if(uri==null||!available()){finish();return;}
        originalLink=raw;
        if(fromScanner()){
            String scanned=source.getStringExtra(ScannedRouteActivity.ORIGINAL_LINK);
            URI checked=scanned==null?null:ScanDecoder.route(scanned);
            if(checked!=null&&uri.toASCIIString().equals(checked.toASCIIString()))originalLink=scanned;
        }
        auto=saved==null&&externalRouteEnabled();
        if(saved!=null&&saved.getBoolean("waiting")){
            waiting=true;
            awaiting=saved.getInt("awaiting");
            sequence=Math.max(sequence,awaiting);
            waiting=awaiting!=0;
        }
        scannerAuto=saved==null&&!mail&&fromScanner()&&source.getBooleanExtra(ScannedRouteActivity.AUTO,false);
        quiet=scannerAuto||!mail&&auto&&RoutePrefs.autoSite(this);
        if(!quiet)windows=new ChooserWindows(this);
        int dim=android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND;
        if(quiet)getWindow().clearFlags(dim);
        else getWindow().addFlags(dim);
        colors=new Ui.Palette(this);
        scroll=new ScrollView(this);
        rows=new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,18);
        rows.setPadding(pad,pad,pad,pad);
        rows.setBackgroundColor(colors.bg);
        scroll.addView(rows);
        rows.setFocusableInTouchMode(true);
        setContentView(scroll);
        rows.requestFocus();
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                |android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if(quiet)scroll.setVisibility(android.view.View.INVISIBLE);
        status=Ui.label(this,"Finding compatible apps…",14,colors.sub);
        Ui.place(this,rows,Ui.label(this,mail?"Compose email":"Open "+uri.getHost(),20,colors.text),10);
        Ui.place(this,rows,status,8);
    }

    // This is a class property, not any extra supplied by an external caller.
    boolean fromScanner(){return false;}
    private boolean externalRouteEnabled(){return RoutePrefs.enabled(this,mail?RoutePrefs.MAIL:RoutePrefs.WEB);}
    private boolean oneOff(){return fromScanner()&&!externalRouteEnabled();}

    private boolean available(){
        try{
            KeyguardManager keyguard=getSystemService(KeyguardManager.class);
            return ManualData.interactive(this)&&(keyguard==null||!keyguard.isKeyguardLocked())
                &&(fromScanner()||externalRouteEnabled());
        }catch(RuntimeException unavailable){return false;}
    }

    @Override protected void onResume(){
        super.onResume();
        stopped=false;
        if(windowResume!=null){Runnable resume=windowResume;windowResume=null;resume.run();return;}
        if(uri!=null&&!waiting&&remember==null)load();
    }
    @Override protected void onStop(){
        stopped=true;
        if(lookup!=null){lookup.interrupt();lookup=null;}
        super.onStop();
    }
    @Override protected void onDestroy(){if(windows!=null)windows.close();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        out.putBoolean("waiting",waiting);
        out.putInt("windowMode",windowMode);
        out.putString("appQuery",appQuery);
        out.putString("attemptedPackage",attemptedPackage);
        out.putBoolean("attemptedFrozen",attemptedFrozen);
        out.putString("retryComponent",retryComponent);
        out.putString("retryKey",retryKey);
        out.putBoolean("retryApproval",retryApproval);
        HandoffReport.saveOutcome(out,problem);
        if(waiting){
            out.putInt("awaiting",awaiting);
        }
    }

    private void load(){
        if(lookup!=null)return;
        final URI requested=uri;
        final boolean compose=mail;
        Thread task=new Thread(()->{
            List<WebLinkRouting.Choice> items=compose?MailLinkRouting.choices(this,requested,null):WebLinkRouting.choices(this,requested);
            Thread finished=Thread.currentThread();
            runOnUiThread(()->{
                if(lookup!=finished||stopped||isFinishing()||isDestroyed())return;
                lookup=null;
                if(!available()){finish();return;}
                show(items);
            });
        },"EdgeSwitch link lookup");
        lookup=task;
        task.start();
    }

    private void show(List<WebLinkRouting.Choice> items){
        final boolean scan=scannerAuto;
        scannerAuto=false;
        boolean oneOff=oneOff();
        IncomingRoutePlan plan=scan?IncomingRoutePlan.automaticScan(this,uri,items)
                :IncomingRoutePlan.read(this,uri,items,mail,auto&&!oneOff,oneOff);
        if(attemptedPackage==null)report(plan.reason==IncomingRoutePlan.Reason.NO_HANDLER?HandoffReport.Outcome.NO_MATCH:HandoffReport.Outcome.CHOOSER);
        auto=false;
        String siteKey=mail?RoutePrefs.COMPOSE:RouteInput.webKey(uri);
        if((scan||plan.autoSite)&&plan.automatic!=null&&open(plan.automatic,null,plan.requireApproval))return;
        if(quiet){
            quiet=false;
            scroll.setVisibility(android.view.View.VISIBLE);
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        if(windows==null)windows=new ChooserWindows(this);else windows.clearRows();
        if(rows.getChildCount()>2)rows.removeViews(2,rows.getChildCount()-2);
        ChooserLinkPreview.add(this,rows,colors,originalLink);
        Ui.place(this,rows,windows.status(colors),4);
        remember=new CheckBox(this);
        remember.setTextColor(colors.text);
        remember.setText(mail?"Remember email app":"Remember app for this site (or browser fallback)");
        if(!oneOff)Ui.place(this,rows,remember,6);
        if(mail){
            status.setText(plan.apps.isEmpty()?"No compatible email app found.":"Opens a draft. EdgeSwitch doesn’t send email.");
        }else if(plan.siteMode==SiteRoutePolicy.Mode.BROWSER){
            status.setText(plan.browsers.isEmpty()?"This site is set to open in a browser, but no compatible browser was found."
                    :"This site is set to open in a browser.");
        }else{
            status.setText(plan.apps.isEmpty()?(plan.browsers.isEmpty()?"No compatible browser or app found.":"No site app found. Choose a browser.")
                :"Choose an app that supports this exact link.");
        }
        if(!oneOff){
            if(plan.savedApp!=null)clearChoice(mail?"Clear default email app":"Clear default for this site",siteKey,true,items);
            if(!mail)clearChoice("Clear default browser",RoutePrefs.FALLBACK,plan.savedBrowser!=null,items);
            else if(plan.savedApp==null)clearChoice("Clear default email app",siteKey,false,items);
        }
        // Filter the same verified candidates, not arbitrary apps that cannot
        // open the link. Remember and Clear default remain outside the filter.
        PickerAppSearch search=new PickerAppSearch(rows,colors,appQuery,q->appQuery=q,"");
        if(!mail){
            java.util.Set<String> matched=new java.util.HashSet<>();
            for(WebLinkRouting.Choice item:items)matched.add(item.component.getPackageName());
            new ChooserOtherApps(this,rows,colors,windows,matched);
        }
        PickerAppSearch.Group site=null,browsers=null;
        if(!mail&&!plan.apps.isEmpty()){
            TextView heading=Ui.label(this,"Site apps",14,colors.sub);
            Ui.place(this,rows,heading,6);site=search.group(heading);
        }
        for(WebLinkRouting.Choice item:plan.apps){
            android.view.View button=choice(item,siteKey,item==plan.preferred);
            search.add(button,item.label,item.component,item.frozen?"Frozen":"Enabled",site);
        }
        if(!plan.browsers.isEmpty()){
            TextView heading=Ui.label(this,"Browsers",14,colors.sub);
            Ui.place(this,rows,heading,6);browsers=search.group(heading);
        }
        for(WebLinkRouting.Choice item:plan.browsers){
            android.view.View button=choice(item,RoutePrefs.FALLBACK,item==plan.fallback);
            search.add(button,item.label,item.component,item.frozen?"Frozen":"Enabled",browsers);
        }
        search.finish();
        TextView cancel=Ui.action(this,"Cancel",false,colors);
        cancel.setOnClickListener(v->finish());Ui.place(this,rows,cancel,8);
        if(!scan&&!plan.autoSite&&plan.automatic!=null)open(plan.automatic,null,false);
        if(problem!=null&&!waiting)showRecovery();
    }

    private void showRecovery(){
        ComponentName target=retryComponent==null?null:ComponentName.unflattenFromString(retryComponent);
        Runnable retry=target==null?null:()->{
            WebLinkRouting.Choice live=mail?MailLinkRouting.find(this,uri,target):WebLinkRouting.find(this,uri,target);
            if(live==null){status.setText("That app no longer handles this action.");return;}
            open(WebLinkRouting.deferred(target)?new WebLinkRouting.Choice(target,live.label,live.website,live.frozen):live,retryKey,retryApproval);
        };
        HandoffReport.recovery(this,rows,colors,problem,retry,true);
    }

    private void clearChoice(String label,String key,boolean hasDefault,List<WebLinkRouting.Choice> items){
        TextView clear=Ui.action(this,label,false,colors);
        clear.setEnabled(hasDefault);
        clear.setOnClickListener(v->{
            RoutePrefs.clear(this,key);
            show(items);
            status.setText("Default cleared. Choose an app.");
        });
        Ui.place(this,rows,clear,7);
    }

    private android.view.View choice(WebLinkRouting.Choice item,String key,boolean saved){
        String detail=item.frozen?" · Frozen":"";
        if(item.frozen&&WebLinkRouting.deferred(item.component))detail+=" · Check link after enabling";
        TextView button=Ui.action(this,item.label+detail+(saved?" · Default":""),saved||item.website,colors);
        button.setContentDescription(item.label+(item.frozen?", frozen":"")+(saved?", default":"")+(item.frozen&&WebLinkRouting.deferred(item.component)?", check exact link after enabling":""));
        button.setOnClickListener(v->open(item,remember.isChecked()?key:null,false));
        android.view.View row=windows.row(button,colors,item.component,item.label,true,
                mode->open(item,remember.isChecked()?key:null,false,mode,false));
        Ui.place(this,rows,row,7);
        return row;
    }

    private boolean open(WebLinkRouting.Choice item,String key,boolean requireApproval){
        return open(item,key,requireApproval,ChooserWindows.NORMAL,false);
    }
    private boolean open(WebLinkRouting.Choice item,String key,boolean requireApproval,int mode,boolean prepared){
        if(waiting||stopped||isFinishing()||!available())return false;
        if(mode!=ChooserWindows.NORMAL&&!windows.can(mode,item.component,true))return false;
        HandoffReport.removeRecovery(rows);
        problem=null;
        retryComponent=item.component.flattenToString();
        retryKey=key;
        retryApproval=requireApproval;
        attemptedPackage=item.component.getPackageName();
        attemptedFrozen=item.frozen;
        WebLinkRouting.Choice live=mail?MailLinkRouting.find(this,uri,item.component):
                WebLinkRouting.revalidated(this,uri,item,requireApproval);
        if(live==null||live.website!=item.website){
            report(HandoffReport.Outcome.UNAVAILABLE);
            status.setText("That app no longer handles this action.");problem=HandoffReport.Outcome.UNAVAILABLE;
            if(remember!=null)showRecovery();
            return false;
        }
        // Remember the compatible selection before asking Android to thaw it.
        // A declined or failed enable is separate from the user's explicit default choice.
        if(!oneOff())RoutePrefs.save(this,key,WebLinkRouting.deferred(item.component)?item.component:live.component);
        try{
            if(prepared&&live.frozen)return false;
            if(live.frozen||!prepared&&EnableRules.configured(this,live.component.getPackageName())){
                Intent enable=mail?MailLinkRouting.request(uri,getIntent())
                        .putExtra(MailLinkRouting.PRIVATE_REQUEST,true):
                        WebLinkRouting.view(uri).putExtra(WebLinkRouting.PRIVATE_REQUEST,true)
                                .putExtra(WebLinkRouting.BROWSABLE_REQUEST,getIntent().hasCategory(Intent.CATEGORY_BROWSABLE));
                enable.setClass(this,EnableActivity.class).putExtra(EnableActivity.TARGET,(WebLinkRouting.deferred(item.component)?item.component:live.component).flattenToString())
                        .putExtra(WebLinkRouting.REQUIRE_SITE_APPROVAL,requireApproval)
                        .putExtra(WebLinkRouting.REQUIRE_SITE_MATCH,!mail&&live.website);
                if(!fromScanner())enable.putExtra("incoming_route_entry",mail?RoutePrefs.MAIL:RoutePrefs.WEB);
                if(mode!=ChooserWindows.NORMAL)enable.putExtra(EnableActivity.WINDOW_THAW,true);
                windowMode=mode;restoredWindow=false;
                if(sequence==65535)sequence=313;
                awaiting=++sequence;
                waiting=true;
                report(HandoffReport.Outcome.WAITING);
                startActivityForResult(enable,awaiting);
                return true;
            }
            final URI expectedUri=uri;
            if(mode!=ChooserWindows.NORMAL){
                return windows.open(mode,live.component,options->expectedUri.equals(uri)&&available()
                        &&(mail?MailLinkRouting.openWindow(this,uri,getIntent(),live.component,options):
                        WebLinkRouting.openWindow(this,uri,item.component,live.website,getIntent().hasCategory(Intent.CATEGORY_BROWSABLE),options)),
                        ()->{report(HandoffReport.Outcome.OPENED);finish();});
            }
            if(AppLockController.intercept(this,live.component.getPackageName(),live.component.getClassName(),()->{
                if(isFinishing()||isDestroyed()||!expectedUri.equals(uri)||!available())return;
                WebLinkRouting.Choice current=mail?MailLinkRouting.find(this,uri,live.component):
                        WebLinkRouting.revalidated(this,uri,item,requireApproval);
                if(current==null||!current.component.equals(live.component)||current.website!=live.website
                        ||current.frozen||EnableRules.configured(this,current.component.getPackageName()))return;
                boolean launched=mail?MailLinkRouting.open(this,uri,getIntent(),current.component):
                        WebLinkRouting.open(this,uri,item.component,current.website,getIntent().hasCategory(Intent.CATEGORY_BROWSABLE));
                if(launched){report(HandoffReport.Outcome.OPENED);finish();}
            }))return true;
            boolean ok=mail?MailLinkRouting.open(this,uri,getIntent(),live.component):
                    WebLinkRouting.open(this,uri,item.component,live.website,getIntent().hasCategory(Intent.CATEGORY_BROWSABLE));
            if(ok){report(HandoffReport.Outcome.OPENED);finish();return true;}
            report(HandoffReport.Outcome.UNAVAILABLE);
            status.setText("Couldn’t open in "+live.label+". Choose another app.");
        }catch(RuntimeException unavailable){
            waiting=false;awaiting=0;
            report(HandoffReport.Outcome.UNAVAILABLE);
            status.setText("Couldn’t open in "+live.label+". Choose another app.");
        }
        problem=HandoffReport.Outcome.UNAVAILABLE;
        if(remember!=null)showRecovery();
        return false;
    }

    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(!waiting||code!=awaiting)return;
        waiting=false;awaiting=0;
        problem=result==RESULT_OK?null:HandoffReport.result(result,data);
        report(HandoffReport.result(result,data));
        if(result==RESULT_OK&&windowMode!=ChooserWindows.NORMAL){
            int mode=windowMode;windowMode=ChooserWindows.NORMAL;
            Runnable reopen=()->{if(!restoredWindow){
                ComponentName target=retryComponent==null?null:ComponentName.unflattenFromString(retryComponent);
                WebLinkRouting.Choice current=target==null?null:mail?MailLinkRouting.find(this,uri,target):WebLinkRouting.find(this,uri,target);
                if(current!=null&&open(WebLinkRouting.deferred(target)?new WebLinkRouting.Choice(target,current.label,current.website,current.frozen):current,
                        retryKey,retryApproval,mode,true))return;
            }
            restoredWindow=false;
            status.setText("App enabled. Choose its window action again.");
            remember=null;if(!stopped)load();};
            if(stopped)windowResume=reopen;else reopen.run();return;
        }
        if(result==RESULT_OK)finish();
        else{windowMode=ChooserWindows.NORMAL;
                if(rows.getChildCount()>2)rows.removeViews(2,rows.getChildCount()-2);
            status.setText("Finding compatible apps…");
            remember=null;
            if(!stopped)load();
        }
    }
}
