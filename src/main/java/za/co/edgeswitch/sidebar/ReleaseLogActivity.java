package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;
import java.util.Locale;

/** Searchable, offline log of documented releases bundled with the installed APK. */
public final class ReleaseLogActivity extends Activity {
    private Ui.Palette colors;
    private LinearLayout results;
    private List<ReleaseLog.Entry> entries;
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);colors=new Ui.Palette(this);entries=WhatsNew.log(this);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(colors.bg);
        int pad=Ui.dp(this,18);root.setPadding(pad,pad,pad,pad);
        if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            root.setPadding(pad+safe.left,pad+safe.top,pad+safe.right,pad+safe.bottom);return insets;
        });else root.setFitsSystemWindows(true);
        TextView back=Ui.action(this,"Back",false,colors);back.setOnClickListener(v->finish());Ui.place(this,root,back,0);
        TextView header=Ui.label(this,"Update log",26,colors.text);Ui.emphasize(header);header.setAccessibilityHeading(true);
        Ui.place(this,root,header,10);
        Ui.place(this,root,Ui.label(this,"Installed: "+WhatsNew.version(this)+". Documented release history, newest first.",14,colors.sub),4);
        EditText query=new EditText(this);query.setSingleLine(true);query.setHint("Search update log");query.setTextColor(colors.text);
        query.setHintTextColor(colors.sub);Ui.place(this,root,query,6);
        ScrollView scroll=new ScrollView(this);results=new LinearLayout(this);results.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(results);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){render(s.toString());}
            public void afterTextChanged(Editable e){}
        });
        root.setFocusableInTouchMode(true);root.requestFocus();render("");
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                |android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        setContentView(root);root.requestApplyInsets();
    }
    private void render(String query){
        results.removeAllViews();
        for(ReleaseLog.Entry entry:entries){
            String text=(entry.heading+" "+entry.body).toLowerCase(Locale.ROOT);
            boolean match=true;
            for(String part:query.toLowerCase(Locale.ROOT).trim().split("\\s+"))if(!text.contains(part)){match=false;break;}
            if(!match)continue;
            TextView version=Ui.action(this,entry.heading,false,colors);
            TextView notes=Ui.label(this,entry.body,15,colors.text);notes.setTextIsSelectable(true);
            notes.setPadding(Ui.dp(this,6),Ui.dp(this,4),Ui.dp(this,6),Ui.dp(this,8));
            boolean open=entry.version.equals(WhatsNew.version(this));
            notes.setVisibility(open?View.VISIBLE:View.GONE);
            if(Build.VERSION.SDK_INT>=30)version.setStateDescription(open?"Expanded":"Collapsed");
            version.setOnClickListener(v->{
                boolean expand=notes.getVisibility()!=View.VISIBLE;
                notes.setVisibility(expand?View.VISIBLE:View.GONE);
                if(Build.VERSION.SDK_INT>=30)version.setStateDescription(expand?"Expanded":"Collapsed");
            });
            Ui.place(this,results,version,8);Ui.place(this,results,notes,2);
        }
        if(results.getChildCount()==0)Ui.place(this,results,Ui.label(this,entries.isEmpty()?"No local release notes are available.":"No matching documented changes.",15,colors.sub),8);
    }
}
