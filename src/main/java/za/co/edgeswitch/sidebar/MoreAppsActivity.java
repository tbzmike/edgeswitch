package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** A local, user-opened directory. Only an explicit tap hands an HTTPS link to Android. */
public final class MoreAppsActivity extends Activity {
    static final String TITLE="More apps by Tebza";
    private static final String[][] APPS={
        {"Tebza IR","Universal infrared and compatible Android TV remote.",
                "https://github.com/tbzmike/PulseIR/releases/latest"},
        {"Tebza Toolbox","Everyday tools, measurements, camera work and calculations.",
                "https://github.com/tbzmike/TebzaToolbox/releases/latest"},
        {"Smart S Launcher","Fast, search-focused Android home launcher.",
                "https://github.com/tbzmike/smart-s-launcher/releases/latest"}
    };
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        Ui.Palette colors=new Ui.Palette(this);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(colors.bg);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,20);body.setPadding(pad,pad,pad,pad);
        if(Build.VERSION.SDK_INT>=30)scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            body.setPadding(pad+safe.left,pad+safe.top,pad+safe.right,pad+safe.bottom);return insets;
        });else scroll.setFitsSystemWindows(true);
        scroll.addView(body);
        TextView back=Ui.action(this,"Back",false,colors);back.setOnClickListener(v->finish());Ui.place(this,body,back,0);
        TextView title=Ui.label(this,TITLE,26,colors.text);Ui.emphasize(title);title.setAccessibilityHeading(true);
        Ui.place(this,body,title,16);
        Ui.place(this,body,Ui.label(this,"Discover other Android apps by the same developer. Links open the official GitHub release page.",15,colors.sub),8);
        for(String[] app:APPS){
            TextView card=Ui.action(this,app[0]+"\n"+app[1]+"\nView latest release",false,colors);
            card.setOnClickListener(v->open(app[2]));
            card.setFocusable(true);
            Ui.place(this,body,card,12);
        }
        setContentView(scroll);scroll.requestApplyInsets();
    }
    private void open(String url){
        try{
            startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));
        }catch(RuntimeException unavailable){
            Toast.makeText(this,"No browser or compatible app is available.",Toast.LENGTH_LONG).show();
        }
    }
}
