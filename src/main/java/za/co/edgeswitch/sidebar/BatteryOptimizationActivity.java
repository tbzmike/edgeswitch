package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.concurrent.atomic.AtomicBoolean;

/** Two immediate, reversible bulk choices, invoked only by the user's tap. */
public final class BatteryOptimizationActivity extends Activity {
    private static final AtomicBoolean busy=new AtomicBoolean();
    private TextView optimize,exempt,status,undo;
    private Thread worker;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        Ui.Palette palette=new Ui.Palette(this);
        ScrollView scroll=new ScrollView(this);
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,20);
        page.setPadding(pad,pad,pad,pad);
        scroll.addView(page);
        page.setBackgroundColor(palette.bg);
        setContentView(scroll);
        Ui.place(this,page,Ui.label(this,"Battery optimization",26,palette.text),12);
        Ui.place(this,page,Ui.label(this,
                "Changes Android’s battery optimization for installed user apps, including frozen apps. System apps and app freezing are unchanged.",
                15,palette.text),8);
        Ui.place(this,page,Ui.label(this,
                "Exempting apps can use more battery. This does not change your phone maker’s separate background limits.",
                14,palette.sub),8);
        Ui.place(this,page,Ui.label(this,
                "EdgeSwitch tries Android access first, then authorized Shizuku, then root if allowed in EdgeSwitch.",
                14,palette.sub),8);
        optimize=Ui.action(this,"Optimize all user apps",true,palette);
        optimize.setOnClickListener(v->apply(false));
        Ui.place(this,page,optimize,8);
        exempt=Ui.action(this,"Don’t optimize any user apps",false,palette);
        exempt.setOnClickListener(v->apply(true));
        Ui.place(this,page,exempt,8);
        status=Ui.label(this,state==null?"":state.getString("result",""),14,palette.text);
        status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Ui.place(this,page,status,10);
        undo=Ui.action(this,"Undo last battery change",false,palette);
        undo.setOnClickListener(v->apply(null));
        Ui.place(this,page,undo,8);
        updateUndo();
        if(!BatteryOptimization.owner()){
            controls(false);
            status.setText("Open this from the device’s primary Android user to manage battery optimization.");
        }
    }

    @Override protected void onResume(){
        super.onResume();
        if(undo!=null)updateUndo();
    }

    private void updateUndo(){
        undo.setVisibility(BatteryOptimization.canUndo(this)?android.view.View.VISIBLE:android.view.View.GONE);
    }

    private void apply(Boolean ignore){
        if(!BatteryOptimization.owner())return;
        if(!busy.compareAndSet(false,true)){status.setText("Another battery optimization change is still finishing. Try again shortly.");return;}
        controls(false);
        status.setText(ignore==null?"Checking the saved battery changes…":"Checking installed user apps…");
        worker=new Thread(()->{
            String text;
            try{
                if(ignore==null){
                    BatteryOptimization.UndoResult r=BatteryOptimization.undo(getApplicationContext());
                    if(r.total==0)text="No battery change to undo.";
                    else{
                        text="Restored: "+r.restored+" of "+r.total+" apps.";
                        if(r.skipped>0)text+=" "+r.skipped+" skipped because the app or setting changed.";
                        int unconfirmed=r.total-r.restored-r.skipped;
                        if(unconfirmed>0)text+=" "+unconfirmed+" couldn’t be confirmed. Check Shizuku or root access and try Undo again.";
                    }
                }else{
                    BatteryOptimization.Result r=BatteryOptimization.run(getApplicationContext(),ignore);
                    if(r.total==0)text="No installed user apps found.";
                    else{
                        text=(ignore?"Exempt: ":"Optimized: ")+r.verified+" of "+r.total+" user apps. Changed: "+r.changed+".";
                        if(r.total!=r.verified)text+="\n"+(r.total-r.verified)+" couldn’t be confirmed. Check Shizuku or root access. Android may protect some apps.";
                    }
                }
            }catch(RuntimeException failed){text="Couldn’t read or verify Android’s battery optimization settings.";}
            finally{busy.set(false);}
            String result=text;
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                worker=null;
                status.setText(result);
                controls(BatteryOptimization.owner());
                updateUndo();
            });
        },"EdgeSwitch battery optimization");
        worker.start();
    }
    private void controls(boolean available){optimize.setEnabled(available);exempt.setEnabled(available);undo.setEnabled(available);}
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        if(worker==null)state.putString("result",status.getText().toString());
    }
    @Override protected void onDestroy(){
        if(worker!=null)worker.interrupt();
        super.onDestroy();
    }
}
