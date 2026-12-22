package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.text.InputType;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.net.URI;
import java.util.List;

/** Local read-only test. No URL is saved, opened, sent to another app, or fetched. */
final class WebLinkTester {
    private final Activity activity;
    private final EditText input;
    private final TextView output;
    private final AlertDialog dialog;
    private Thread lookup;

    static void show(Activity activity){new WebLinkTester(activity).dialog.show();}

    private WebLinkTester(Activity activity){
        this.activity=activity;
        Ui.Palette colors=new Ui.Palette(activity);
        ScrollView scroll=new ScrollView(activity);
        scroll.setSaveFromParentEnabled(false);
        LinearLayout page=new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(activity,18);
        page.setPadding(pad,pad,pad,pad);
        scroll.addView(page);
        Ui.place(activity,page,Ui.label(activity,
                "See what EdgeSwitch would do if Android sends it this exact link. The test never opens, fetches or saves the URL.",
                14,colors.sub),6);
        input=new EditText(activity);
        input.setSaveEnabled(false);
        input.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        if(android.os.Build.VERSION.SDK_INT>=29)
            input.setImportantForContentCapture(android.view.View.IMPORTANT_FOR_CONTENT_CAPTURE_NO);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setTextColor(colors.text);
        input.setHintTextColor(colors.sub);
        input.setHint("Paste an http:// or https:// link");
        input.setContentDescription("Web link to test");
        Ui.place(activity,page,input,6);
        TextView test=Ui.action(activity,"Check link",true,colors);
        test.setOnClickListener(v->start());
        Ui.place(activity,page,test,8);
        output=Ui.label(activity,"",14,colors.text);
        output.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Ui.place(activity,page,output,8);
        dialog=new AlertDialog.Builder(activity).setTitle("Test a web link").setView(scroll)
                .setPositiveButton("Done",null).create();
        if(dialog.getWindow()!=null)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnDismissListener(d->{
            cancel();
            input.setText("");
            output.setText("");
        });
        input.setOnEditorActionListener((v,action,event)->{
            if(action!=EditorInfo.IME_ACTION_DONE)return false;
            start();return true;
        });
        input.addTextChangedListener(new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                cancel();
                output.setText("");
            }
            @Override public void afterTextChanged(android.text.Editable value){}
        });
        page.setFocusableInTouchMode(true);page.requestFocus();
    }

    private void cancel(){
        if(lookup!=null){lookup.interrupt();lookup=null;}
    }

    private void start(){
        cancel();
        URI url=SharedWebLinks.parse(input.getText().toString().trim(),false);
        if(url==null){output.setText("Enter one complete HTTP or HTTPS URL.");return;}
        android.view.inputmethod.InputMethodManager keyboard=
                activity.getSystemService(android.view.inputmethod.InputMethodManager.class);
        if(keyboard!=null)keyboard.hideSoftInputFromWindow(input.getWindowToken(),0);
        output.setText("Checking installed apps…");
        Context app=activity.getApplicationContext();
        Thread task=new Thread(()->{
            String report;
            try{report=describe(app,url);}
            catch(RuntimeException unavailable){report="Could not check link handlers on this phone.";}
            if(Thread.currentThread().isInterrupted())return;
            Thread owner=Thread.currentThread();
            final String result=report;
            activity.runOnUiThread(()->{
                if(lookup!=owner||activity.isDestroyed()||activity.isFinishing()||!dialog.isShowing())return;
                lookup=null;output.setText(result);
            });
        },"EdgeSwitch local link tester");
        lookup=task;
        task.start();
    }

    private static String describe(Context c,URI url){
        IncomingRoutePlan plan=IncomingRoutePlan.read(c,url,WebLinkRouting.choices(c,url),false,true);
        String prefix=RoutePrefs.enabled(c,RoutePrefs.WEB)?""
                :"EdgeSwitch web link handling is off. If it were on:\n\n";
        if(plan.reason==IncomingRoutePlan.Reason.NO_HANDLER)
            return prefix+(plan.siteMode==SiteRoutePolicy.Mode.BROWSER?
                    "This site is set to open in a browser, but no compatible browser was found.":
                    "No compatible app or browser was found for this exact link.");
        if(plan.automatic!=null){
            WebLinkRouting.Choice choice=WebLinkRouting.revalidated(c,url,plan.automatic,plan.requireApproval);
            if(choice==null)return prefix+"The preferred handler changed during the check. Try again.";
            String why=plan.reason==IncomingRoutePlan.Reason.REMEMBERED_SITE?"You remembered it for this site."
                    :plan.reason==IncomingRoutePlan.Reason.SITE_BROWSER?"This site is set to use your remembered browser."
                    :plan.reason==IncomingRoutePlan.Reason.REMEMBERED_BROWSER?
                    "No site app matched this exact link, so EdgeSwitch would use your remembered browser."
                    :"Auto links is on and Android approves this app for the site.";
            return prefix+(WebLinkRouting.deferred(choice.component)?
                    "Would enable and check the exact link in ":"Would open in ")+appLabel(choice)+"\n"+why;
        }
        StringBuilder message=new StringBuilder(prefix);
        if(plan.siteMode==SiteRoutePolicy.Mode.BROWSER)message.append("Would ask you to choose a browser. This site is set to open in a browser.");
        else if(plan.siteMode==SiteRoutePolicy.Mode.ASK)message.append("Would ask which app to open. This site is set to Always ask.");
        else if(plan.apps.isEmpty())message.append("Would ask you to choose a browser. No site app matched this exact link.");
        else{
            message.append("Would ask which app to open.");
            if(plan.autoSite)message.append(" No exact match was remembered or approved by Android for this site.");
            else message.append(" No automatic choice applies with your current settings.");
        }
        if(plan.savedApp!=null&&plan.preferred==null)
            message.append("\nYour remembered site app no longer matches this exact link.");
        entries(message,"Site apps",plan.apps,plan.preferred);
        entries(message,"Browsers",plan.browsers,plan.fallback);
        return message.toString();
    }

    private static void entries(StringBuilder message,String label,List<WebLinkRouting.Choice> choices,
                                WebLinkRouting.Choice remembered){
        if(choices.isEmpty())return;
        message.append("\n\n").append(label).append(':');
        int limit=Math.min(choices.size(),30);
        for(int i=0;i<limit;i++){
            WebLinkRouting.Choice choice=choices.get(i);
            message.append("\n• ").append(appLabel(choice));
            if(choice==remembered)message.append(" · Remembered");
        }
        if(choices.size()>limit)message.append("\nMore choices would appear in the picker.");
    }

    private static String appLabel(WebLinkRouting.Choice choice){
        return choice.label+" ("+choice.component.getPackageName()+")"
                +(choice.frozen?" · Frozen; requires waking":"");
    }
}
