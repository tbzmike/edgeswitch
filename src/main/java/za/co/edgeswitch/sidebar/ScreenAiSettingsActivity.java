package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** User-facing opt-in, permission explanation and capture allowlist. */
public final class ScreenAiSettingsActivity extends Activity {
    private Ui.Palette colors;private LinearLayout body;
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);ScreenAiPrefs.applyScreenshotProtection(this,getWindow());
    }
    @Override protected void onResume(){
        super.onResume();ScreenAiPrefs.applyScreenshotProtection(this,getWindow());if(!ScreenAiController.unlocked(this)){finish();return;}render();
    }
    private void render(){
        colors=new Ui.Palette(this);
        ScrollView scroll=new ScrollView(this);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setBackgroundColor(colors.bg);body.setPadding(Ui.dp(this,18),Ui.dp(this,18),Ui.dp(this,18),Ui.dp(this,20));
        scroll.addView(body);setContentView(scroll);getWindow().setStatusBarColor(colors.bg);getWindow().setNavigationBarColor(colors.bg);
        TextView title=Ui.label(this,"Screen AI",27,colors.text);Ui.emphasize(title);Ui.place(this,body,title,4);
        line("A separate optional assistant for the text you're viewing. The AI semantic phone-search button and app-launch rules are unchanged.");
        Switch enabled=toggle("Show Screen AI tools in the sidebar",ScreenAiPrefs.enabled(this));
        enabled.setOnCheckedChangeListener((v,on)->{
            ScreenAiPrefs.enable(this,on);render();
        });
        Switch screenshot=toggle("Protect Screen AI from screenshots",ScreenAiPrefs.screenshotProtected(this));
        screenshot.setOnCheckedChangeListener((v,on)->{
            ScreenAiPrefs.screenshotProtected(this,on);
            ScreenAiPrefs.applyScreenshotProtection(this,getWindow());
        });
        line("Off by default. Turn on to block screenshots of Screen AI settings, popups and library. This does not change protection on other apps.");
        if(ScreenAiPrefs.enabled(this)){
            action("Open manual text tools",()->{ScreenAiController.manual(this);finish();});
            action("Saved library and read later",()->startActivity(new Intent(this,ScreenAiLibraryActivity.class)));
            action("Cloud AI settings",()->ScreenAiCloudSheet.settings(this));
            if(Build.VERSION.SDK_INT>=34){
                action("Enable screen reading for supported apps",()->requestSupportedApps(this));
                Switch capture=toggle("Read permitted foreground screens",ScreenAiPrefs.captureAllowed(this));
                capture.setOnCheckedChangeListener((v,on)->{
                    if(!on){ScreenAiPrefs.capture(this,false);render();return;}
                    new AlertDialog.Builder(this).setTitle("Optional screen-reading permission")
                        .setMessage("Only a tap on Screen AI requests visible text from the current, explicitly allowed app. To reject Android-protected windows, Android 14+ takes a transient window screenshot as a protection check: EdgeSwitch discards the hardware buffer immediately, without reading pixels, saving or uploading it. If the protection check fails, no text is read. Password fields, identified sensitive apps, the keyboard and lock screen are excluded. The separate Accessibility service receives no screen events. It performs no app control or background reading. You may turn it off any time.")
                        .setPositiveButton("Allow protection check",(d,w)->{
                            ScreenAiPrefs.capture(this,true);openAccessibility();
                        }).setNegativeButton("Cancel",(d,w)->render())
                        .setOnCancelListener(d->render()).show();
                });
                line(ScreenAiPrefs.captureAllowed(this)
                        ?(ScreenAiAccessService.current()!=null?"Screen-reading permission connected. Nothing is read until you tap Screen AI.":"Enable EdgeSwitch Screen AI separately in Android Accessibility.")
                        :"Off. The service is disabled and no protection check runs.");
                if(ScreenAiPrefs.captureAllowed(this))action("Android Accessibility authorization",this::openAccessibility);
                if(ScreenAiPrefs.captureAllowed(this)){
                    Switch all=toggle("Read supported apps when I tap Screen AI",ScreenAiPrefs.allSupported(this));
                    all.setOnCheckedChangeListener((v,on)->{
                        if(on)requestSupportedApps(this);else {ScreenAiPrefs.allSupported(this,false);render();}
                    });
                }
                action("Choose apps allowed to be read ("+ScreenAiPrefs.allowed(this).size()+")",this::chooseApps);
                line("Choose individual apps, or explicitly allow supported apps for one-tap capture. Protected, identified sensitive and system apps are still excluded. No reading until you tap Screen AI.");
            }else line("Android 11–13: manual and Android selected/shared text are supported. On-screen reading is unavailable because this Android version cannot reliably verify protected windows.");
            line("Only explicit user actions may copy or save. Saved text is private and excluded from Android backup. OTP and identified credentials are refused. Free Cloud AI uses Groq through Supabase with no account or code. Review and explicitly confirm each cloud request; the shared free allowance is limited. No background inference. The optional screen-reading service still requires Android permission.");
        }else line("Screen AI is off. No Screen AI service, capture worker, speech engine, or background operation is started.");
        action("Clear Screen AI saved library",()->new AlertDialog.Builder(this).setTitle("Delete all saved Screen AI text?")
                .setMessage("This clears only the Screen AI library and read-later queue. Other EdgeSwitch history and files remain unchanged.")
                .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{
                    new ScreenAiLibrary(this).clear();android.widget.Toast.makeText(this,"Screen AI library cleared",android.widget.Toast.LENGTH_SHORT).show();
                }).show());
        action("Clear Cloud AI prompts and flashcards",()->new AlertDialog.Builder(this)
                .setTitle("Delete local prompts and flashcards?")
                .setMessage("Only the separately saved AI prompt templates and flashcards are deleted. Other EdgeSwitch data and the local read-later library remain unchanged.")
                .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{
                    ScreenAiCloudLibrary library=new ScreenAiCloudLibrary(this);
                    library.clearTemplates();library.clearCards();
                    android.widget.Toast.makeText(this,"AI prompts and flashcards cleared.",android.widget.Toast.LENGTH_SHORT).show();
                }).show());
        action("Clear My Info Vault",()->new AlertDialog.Builder(this).setTitle("Clear all private vault items?")
                .setMessage("Only local reusable context is deleted. No cloud data or other app data is affected.")
                .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{new ScreenAiCloudLibrary(this).clearVault();android.widget.Toast.makeText(this,"Vault cleared.",android.widget.Toast.LENGTH_SHORT).show();}).show());
        action("Clear saved conversations",()->new AlertDialog.Builder(this).setTitle("Clear saved Screen AI conversations?")
                .setMessage("Deletes only explicitly saved local conversations.")
                .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{new ScreenAiCloudLibrary(this).clearChats();android.widget.Toast.makeText(this,"Saved conversations cleared.",android.widget.Toast.LENGTH_SHORT).show();}).show());
        action("Back",this::finish);
    }
    private Switch toggle(String title,boolean on){
        Switch v=new Switch(this);v.setText(title);v.setTextColor(colors.text);v.setMinHeight(Ui.dp(this,48));
        v.setChecked(on);Ui.place(this,body,v,8);return v;
    }
    private void line(String s){Ui.place(this,body,Ui.label(this,s,14,colors.sub),6);}
    private void action(String title,Runnable run){
        TextView v=Ui.action(this,title,false,colors);v.setOnClickListener(w->run.run());Ui.place(this,body,v,6);
    }
    static void requestSupportedApps(Activity owner){
        if(Build.VERSION.SDK_INT<34||!ScreenAiController.unlocked(owner))return;
        new AlertDialog.Builder(owner).setTitle("Read the current screen")
                .setMessage("When you explicitly tap Screen AI, EdgeSwitch can read visible text from a supported foreground app. Android requires you to turn on the separate Screen AI accessibility permission. Protected windows, password fields, identified sensitive apps, keyboards and lock screens remain excluded. Screen text stays local unless you review and confirm a cloud action. No screen events, background reading or logging.")
                .setNegativeButton("Cancel",(d,w)->{if(owner instanceof ScreenAiSettingsActivity)((ScreenAiSettingsActivity)owner).render();})
                .setOnCancelListener(d->{if(owner instanceof ScreenAiSettingsActivity)((ScreenAiSettingsActivity)owner).render();})
                .setPositiveButton("Allow supported apps",(d,w)->{
                    ScreenAiPrefs.capture(owner,true);
                    ScreenAiPrefs.allSupported(owner,true);
                    if(ScreenAiAccessService.current()==null)openAccessibility(owner);
                    else if(owner instanceof ScreenAiSettingsActivity)((ScreenAiSettingsActivity)owner).render();
                    else owner.finish();
                }).show();
    }
    static void openAccessibility(Activity owner){
        try{owner.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}
        catch(RuntimeException blocked){android.widget.Toast.makeText(owner,"Open Android Accessibility settings manually.",android.widget.Toast.LENGTH_SHORT).show();}
    }
    private void openAccessibility(){openAccessibility(this);}

    private void chooseApps(){
        Map<String,String> byPackage=new TreeMap<>();
        try{
            PackageManager pm=getPackageManager();
            for(ResolveInfo app:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
                if(app.activityInfo==null)continue;
                String pkg=app.activityInfo.packageName;
                String label=ScreenAiPrefs.eligibleLabel(this,pkg);
                if(label!=null)byPackage.put(pkg,label);
            }
        }catch(RuntimeException unavailable){}
        List<String> packages=new ArrayList<>(byPackage.keySet());
        Collator order=Collator.getInstance();
        packages.sort((a,b)->order.compare(byPackage.get(a),byPackage.get(b)));
        String[] titles=new String[packages.size()];
        boolean[] checked=new boolean[packages.size()];
        Set<String> chosen=ScreenAiPrefs.allowed(this);
        for(int i=0;i<packages.size();i++){
            String pkg=packages.get(i);titles[i]=byPackage.get(pkg)+"\n"+pkg;checked[i]=chosen.contains(pkg);
        }
        new AlertDialog.Builder(this).setTitle("Allowed apps · tap Screen AI to read")
                .setMultiChoiceItems(titles,checked,(d,i,on)->checked[i]=on)
                .setNegativeButton("Cancel",null).setNeutralButton("Remove all",(d,w)->{ScreenAiPrefs.apps(this,new HashSet<>());ScreenAiPrefs.allSupported(this,false);render();})
                .setPositiveButton("Save choices",(d,w)->{
                    Set<String> result=new HashSet<>();for(int i=0;i<checked.length;i++)if(checked[i])result.add(packages.get(i));
                    ScreenAiPrefs.apps(this,result);ScreenAiPrefs.allSupported(this,false);render();
                }).show();
    }
}
