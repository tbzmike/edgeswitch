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
public final class ShareWithActivity extends Activity {
    private static final int ENABLE=804;
    private Ui.Palette palette;
    private LinearLayout screen,rows;
    private PickerWindow picker;
    private boolean enabling, showBroad;
    private Thread loader;
    private ShareRouting.Payload payload;
    private List<ShareRouting.Choice> options;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        palette=new Ui.Palette(this);
        ScrollView body=new ScrollView(this);
        screen=new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(palette.bg);
        int padding=Ui.dp(this,16);
        screen.setPadding(padding,padding,padding,padding);
        body.addView(screen,new ScrollView.LayoutParams(-1,-2));
        picker=PickerWindow.attach(this,body);
        if(state!=null&&state.getBoolean("fullscreen")&&!picker.fullscreen())picker.toggle();
        enabling=state!=null&&state.getBoolean("enabling");
        header();
        label(enabling?"Waiting for the selected app…":"Finding compatible apps…",15,palette.sub,screen);
        button("Cancel",this::finish,screen);
        if(!enabling)load();
    }

    private void load(){
        loader=new Thread(()->{
            ShareRouting.Payload p=ShareRouting.inspect(this,getIntent());
            List<ShareRouting.Choice> matches=p==null?null:ShareRouting.choices(this,p);
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()||enabling)return;
                payload=p;
                options=matches;
                render();
            });
        },"EdgeSwitch share picker");
        loader.start();
    }

    private void header(){
        screen.removeAllViews();
        label("Share with EdgeSwitch",24,palette.text,screen);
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
        int shown=0;
        for(ShareRouting.Choice choice:sorted){
            if(choice.match<2&&!showBroad)continue;
            shown++;
            String support=PickerMatch.explanation(true,payload.type,payload.isLink(),choice.match);
            View row=PickerViews.appRow(this,palette,choice.component,choice.label,support,choice.disabled,
                    ()->{if(!route(choice,remember.isChecked()))status.setText("That app or share is no longer available.");});
            Ui.place(this,rows,row,6);
        }
        if(shown==0)label("No installed app specifically declares support for this share.",15,palette.sub,rows);
        button("Cancel",this::finish,screen);
    }

    private boolean route(ShareRouting.Choice choice,boolean remember){
        if(enabling||isFinishing())return false;
        ShareRouting.Choice live=ShareRouting.find(this,payload,choice.component);
        if(live==null||live.match<2&&!showBroad)return false;
        boolean save=remember&&live.match>=2;
        try{
            if(live.disabled){
                Intent keep=payload.intent().setClass(this,EnableActivity.class)
                        .putExtra(ShareRouting.PRIVATE_REQUEST,true)
                        .putExtra(EnableActivity.TARGET,live.component.flattenToString())
                        .putExtra("keep_share_app",save);
                startActivityForResult(keep,ENABLE);
                enabling=true;
                return true;
            }
            if(!ShareRouting.launch(this,payload,live.component))return false;
            if(save)ShareRouting.remember(this,payload,live.component);
            finish();
            return true;
        }catch(RuntimeException unavailable){return false;}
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
        if(result==RESULT_OK){finish();return;}
        if(payload!=null)render();else load();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putBoolean("enabling",enabling);
        state.putBoolean("fullscreen",picker.fullscreen());
    }
    @Override protected void onDestroy(){
        if(loader!=null)loader.interrupt();
        super.onDestroy();
    }
}
