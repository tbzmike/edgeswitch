package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.Date;

public final class LiveArchiveSettingsActivity extends Activity {
    private TextView state,toggle,permission;
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        Ui.Palette p=new Ui.Palette(this);
        android.widget.ScrollView page=new android.widget.ScrollView(this);
        page.setFillViewport(true);
        page.setBackgroundColor(p.bg);
        page.setFitsSystemWindows(true);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,20);
        body.setPadding(pad,pad,pad,pad);
        page.setOnApplyWindowInsetsListener((v,wi)->{
            if(android.os.Build.VERSION.SDK_INT>=30){
                android.graphics.Insets i=wi.getInsets(android.view.WindowInsets.Type.systemBars()
                        |android.view.WindowInsets.Type.displayCutout());
                body.setPadding(pad+i.left,pad+i.top,pad+i.right,pad+i.bottom);
            }
            return wi;
        });
        page.addView(body);
        TextView back=Ui.action(this,"Back",false,p);back.setOnClickListener(v->finish());Ui.place(this,body,back,0);
        TextView title=Ui.label(this,"Live notification capture",25,p.text);title.setAccessibilityHeading(true);
        Ui.place(this,body,title,10);
        Ui.place(this,body,Ui.label(this,"Save new notifications in the local archive for 30 days without root or Shizuku. This doesn’t read past notifications. Android may hide sensitive content.",15,p.sub),6);
        state=Ui.label(this,"",14,p.text);Ui.place(this,body,state,12);
        toggle=Ui.action(this,"",true,p);toggle.setOnClickListener(v->toggle());Ui.place(this,body,toggle,8);
        permission=Ui.action(this,"Open Android Notification Access",false,p);
        permission.setOnClickListener(v->openPermission());Ui.place(this,body,permission,8);
        Ui.place(this,body,Ui.label(this,"Notification text stays on this phone unless you copy, share, or export a backup. Turning capture off keeps the existing archive.",14,p.sub),8);
        setContentView(page);
    }
    @Override protected void onResume(){super.onResume();update();}
    private void update(){
        if(state==null)return;
        boolean enabled=NotificationArchiveStore.liveEnabled(this);
        boolean granted=LiveNotificationArchive.granted(this);
        long last=NotificationArchiveStore.lastLive(this);
        state.setText((!enabled?"Live capture is off.":granted?"Live capture is on.":"Waiting for Notification Access.")
                +(last>0?"\nLast saved: "+DateFormat.getDateTimeInstance().format(new Date(last)):""));
        toggle.setText(enabled?"Turn off live capture":"Turn on live capture");
        permission.setEnabled(enabled);
    }
    private void toggle(){
        if(NotificationArchiveStore.liveEnabled(this)){
            if(!LiveNotificationArchive.set(this,false))note("Couldn’t update the listener. Revoke Notification Access in Android Settings.");
            update();return;
        }
        new AlertDialog.Builder(this).setTitle("Save new notifications locally?")
                .setMessage("Android will ask whether EdgeSwitch may receive notifications. This can include private message previews. It does not expose notifications that were already dismissed.")
                .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->{
                    if(LiveNotificationArchive.set(this,true)){update();openPermission();}
                    else note("Live capture isn’t available in this Android profile.");
                }).show();
    }
    private void openPermission(){
        try{startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}
        catch(RuntimeException unavailable){note("Open Android Settings and search for Notification Access.");}
    }
    private void note(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}
