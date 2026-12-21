package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

final class RouteSettings {
    private RouteSettings() {}
    @SuppressWarnings("deprecation")
    static void show(Activity activity) { show(activity,null); }
    static void show(Activity activity,String target) {
        Ui.Palette colors=new Ui.Palette(activity);
        ScrollView scroll=new ScrollView(activity);
        LinearLayout page=new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        int padding=Ui.dp(activity,18);
        page.setPadding(padding,padding,padding,padding);
        scroll.addView(page);
        TextView feedback=Ui.label(activity,"",13,colors.sub);
        Ui.place(activity,page,Ui.label(activity,
            "Route links that Android sends to EdgeSwitch. Links kept inside Chrome are not intercepted. The last handoff result contains no link or message contents.",
            15,colors.text),8);
        TextView tester=Ui.action(activity,"Test a web link",false,colors);
        tester.setOnClickListener(v->WebLinkTester.show(activity));
        Ui.place(activity,page,tester,8);
        TextView last=Ui.action(activity,"Last handoff",false,colors);
        last.setOnClickListener(v->HandoffReport.show(activity));
        Ui.place(activity,page,last,8);
        Switch web=new Switch(activity);
        web.setText("Offer EdgeSwitch for web links");
        web.setTextColor(colors.text);
        web.setChecked(RoutePrefs.enabled(activity,RoutePrefs.WEB));
        Ui.place(activity,page,web,8);
        TextView defaultBrowser=Ui.action(activity,"Set as default browser",true,colors);
        defaultBrowser.setEnabled(web.isChecked());
        defaultBrowser.setOnClickListener(v->{
            try{
                if(Build.VERSION.SDK_INT>=29){
                    RoleManager roles=activity.getSystemService(RoleManager.class);
                    if(roles!=null&&roles.isRoleAvailable(RoleManager.ROLE_BROWSER)&&!roles.isRoleHeld(RoleManager.ROLE_BROWSER)){
                        activity.startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_BROWSER),872);
                        return;
                    }
                }
                activity.startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
            }catch(RuntimeException unavailable){feedback.setText("Open Android Settings → Default apps to choose a browser.");}
        });
        web.setOnCheckedChangeListener((view,on)->{
            try{
                boolean held;
                if(Build.VERSION.SDK_INT>=29){
                    RoleManager roles=activity.getSystemService(RoleManager.class);
                    held=roles!=null&&roles.isRoleHeld(RoleManager.ROLE_BROWSER);
                }else{
                    Intent probe=WebLinkRouting.view(java.net.URI.create("https://example.com/"));
                    android.content.pm.ResolveInfo current=activity.getPackageManager().resolveActivity(probe,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
                    held=current!=null&&current.activityInfo!=null&&activity.getPackageName().equals(current.activityInfo.packageName);
                }
                if(!on&&held){
                    view.setChecked(true);
                    feedback.setText("Choose another default browser in Android first, then turn this off.");
                    return;
                }
                RoutePrefs.set(activity,RoutePrefs.WEB,on);
                defaultBrowser.setEnabled(on);
            }catch(RuntimeException unavailable){feedback.setText("Android couldn’t change the web link setting.");}
        });
        Ui.place(activity,page,defaultBrowser,8);
        TextView clearBrowser=Ui.action(activity,"Clear default link browser",false,colors);
        clearBrowser.setEnabled(RoutePrefs.get(activity,RoutePrefs.FALLBACK)!=null);
        clearBrowser.setOnClickListener(v->{
            RoutePrefs.clear(activity,RoutePrefs.FALLBACK);
            clearBrowser.setEnabled(false);
            feedback.setText("Link browser cleared. Android’s default is unchanged.");
        });
        Ui.place(activity,page,clearBrowser,8);
        Switch direct=new Switch(activity);
        direct.setText("Open remembered link apps directly");
        direct.setTextColor(colors.text);
        direct.setChecked(RoutePrefs.direct(activity));
        direct.setOnCheckedChangeListener((v,on)->RoutePrefs.direct(activity,on));
        Ui.place(activity,page,direct,8);

        Switch autoSite=new Switch(activity);
        autoSite.setText("Open supported sites in apps automatically");
        autoSite.setTextColor(colors.text);
        autoSite.setChecked(RoutePrefs.autoSite(activity));
        autoSite.setOnCheckedChangeListener((v,on)->RoutePrefs.autoSite(activity,on));
        Ui.place(activity,page,autoSite,8);
        Ui.place(activity,page,Ui.label(activity,
            "Skips the chooser for remembered apps and apps Android has verified or you’ve approved for the site. Unverified matches still ask first.",
            14,colors.sub),6);

        TextView exceptions=Ui.action(activity,"Auto links exceptions",false,colors);
        exceptions.setOnClickListener(v->SiteRouteSettings.show(activity));
        Ui.place(activity,page,exceptions,8);

        Switch mail=new Switch(activity);
        mail.setText("Offer EdgeSwitch for email links");
        mail.setTextColor(colors.text);
        mail.setChecked(RoutePrefs.enabled(activity,RoutePrefs.MAIL));
        mail.setOnCheckedChangeListener((view,on)->{
            try{RoutePrefs.set(activity,RoutePrefs.MAIL,on);}
            catch(RuntimeException unavailable){feedback.setText("Android couldn’t change the email link setting.");}
        });
        Ui.place(activity,page,mail,8);
        Ui.place(activity,page,Ui.label(activity,
            "On the first email link, pick EdgeSwitch if Android offers it. The chosen email app opens a draft; EdgeSwitch never sends it.",
            14,colors.sub),6);
        TextView clear=Ui.action(activity,"Clear remembered link apps",false,colors);
        clear.setOnClickListener(v->{
            RoutePrefs.clear(activity);
            clearBrowser.setEnabled(false);
            feedback.setText("Remembered site, browser and email choices cleared.");
        });
        Ui.place(activity,page,clear,8);
        Ui.place(activity,page,feedback,6);
        new AlertDialog.Builder(activity).setTitle("Web and email link routing")
            .setView(scroll).setPositiveButton("Done",null).show();
        SettingsFinder.reveal(scroll,target);
    }
}
