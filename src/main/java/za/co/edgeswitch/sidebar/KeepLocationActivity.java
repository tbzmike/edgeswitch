package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.*;
import android.os.Bundle;
import android.widget.*;

/** User-visible, default-off explicit master Location preference. */
public final class KeepLocationActivity extends Activity {
    private Switch toggle;private TextView state;private boolean rendering;
    private final SharedPreferences.OnSharedPreferenceChangeListener change=(p,key)->runOnUiThread(this::refresh);
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        Ui.Palette colors=new Ui.Palette(this);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setFitsSystemWindows(true);scroll.setBackgroundColor(colors.bg);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);int pad=Ui.dp(this,20);body.setPadding(pad,pad,pad,pad);scroll.addView(body);
        if(android.os.Build.VERSION.SDK_INT>=30)scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets safe=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());
            body.setPadding(pad+safe.left,pad+safe.top,pad+safe.right,pad+safe.bottom);return insets;
        });
        Ui.place(this,body,Ui.label(this,"Keep GPS on",24,colors.text),10);
        Ui.place(this,body,Ui.label(this,"While enabled, EdgeSwitch turns Android’s master Location switch back on if you turn Location off in Settings or Quick Settings. Switch this off first to keep Location off. Uses the already-authorized built-in Shizuku only. EdgeSwitch does not request or read GPS fixes, and does not change other settings.",15,colors.text),8);
        toggle=new Switch(this);toggle.setText("Keep GPS on");toggle.setTextColor(colors.text);toggle.setMinHeight(Ui.dp(this,48));
        toggle.setOnCheckedChangeListener((b,value)->{
            if(rendering)return;
            if(!KeepLocationService.setEnabled(this,value)){
                Toast.makeText(this,"Could not start or save Location control. See status.",Toast.LENGTH_SHORT).show();
            }
            refresh();
        });Ui.place(this,body,toggle,8);
        state=Ui.label(this,"",14,colors.sub);Ui.place(this,body,state,8);
        Ui.place(this,body,Ui.label(this,"Works without polling while its notification is running. The notification's Turn off action also disables this guard. Android may defer startup until the built-in engine is authorized; managed devices, OEM restrictions, deliberate force-stop and system restrictions can prevent it. Turning this guard off leaves the current Android Location setting unchanged.",13,colors.sub),8);
        TextView engine=Ui.action(this,"Built-in privileged engine",false,colors);engine.setOnClickListener(v->EmbeddedEngineEntry.open(this));Ui.place(this,body,engine,8);
        TextView back=Ui.action(this,"Back",false,colors);back.setOnClickListener(v->finish());Ui.place(this,body,back,8);
        setContentView(scroll);refresh();
    }
    private void refresh(){
        if(toggle==null)return;rendering=true;
        toggle.setChecked(KeepLocationService.enabled(this));toggle.setEnabled(KeepLocationService.canStart()&&!KeepLocationService.changing(this));
        state.setText(KeepLocationService.canStart()?KeepLocationService.status(this):"Requires Android 11+ and the primary user.");
        rendering=false;
    }
    @Override public void onStart(){super.onStart();KeepLocationService.prefs(this).registerOnSharedPreferenceChangeListener(change);KeepLocationService.startIfEnabled(this);refresh();}
    @Override public void onStop(){KeepLocationService.prefs(this).unregisterOnSharedPreferenceChangeListener(change);super.onStop();}
}
