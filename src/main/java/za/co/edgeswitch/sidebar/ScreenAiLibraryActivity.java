package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Searchable explicit saved text/read-later queue. No background indexing or sync. */
public final class ScreenAiLibraryActivity extends Activity {
    private ScreenAiLibrary library;
    private Ui.Palette colors;
    private LinearLayout rows;
    private EditText search;
    private Switch unread;
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(!ScreenAiController.unlocked(this)||!ScreenAiPrefs.enabled(this)){finish();return;}
        ScreenAiPrefs.applyScreenshotProtection(this,getWindow());
        colors=new Ui.Palette(this);library=new ScreenAiLibrary(this);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Ui.dp(this,16),Ui.dp(this,14),Ui.dp(this,16),Ui.dp(this,12));body.setBackgroundColor(colors.bg);
        TextView title=Ui.label(this,"Screen AI library",24,colors.text);Ui.emphasize(title);Ui.place(this,body,title,2);
        search=new EditText(this);search.setHint("Search saved text");search.setSingleLine(true);search.setSaveEnabled(false);
        search.setTextColor(colors.text);search.setHintTextColor(colors.sub);search.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        Ui.place(this,body,search,6);
        unread=new Switch(this);unread.setText("Read later only");unread.setTextColor(colors.text);Ui.place(this,body,unread,4);
        ScrollView scroller=new ScrollView(this);rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);scroller.addView(rows);
        body.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));
        TextView close=Ui.action(this,"Back",false,colors);close.setOnClickListener(v->finish());Ui.place(this,body,close,4);
        setContentView(body);body.setFocusableInTouchMode(true);body.requestFocus();
        search.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){render();}
            @Override public void afterTextChanged(Editable ignored){}
        });
        unread.setOnCheckedChangeListener((v,on)->render());render();
    }
    @Override protected void onResume(){
        super.onResume();ScreenAiPrefs.applyScreenshotProtection(this,getWindow());if(!ScreenAiController.unlocked(this)||!ScreenAiPrefs.enabled(this)){finish();return;}
        if(rows!=null)render();
    }
    private void render(){
        if(rows==null)return;
        rows.removeAllViews();String query=search.getText().toString().toLowerCase(Locale.ROOT).trim();
        List<ScreenAiLibrary.Item> items=library.list();int count=0;
        for(ScreenAiLibrary.Item item:items){
            if(unread.isChecked()&&!item.unread)continue;
            if(!query.isEmpty()&&!item.text.toLowerCase(Locale.ROOT).contains(query)
                    &&(item.source==null||!item.source.toLowerCase(Locale.ROOT).contains(query)))continue;
            count++;
            LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(Ui.bordered(this,colors.panel,15,colors.outline));
            row.setPadding(Ui.dp(this,10),Ui.dp(this,8),Ui.dp(this,10),Ui.dp(this,8));
            String preview=item.text.replace('\n',' ');
            if(preview.length()>160)preview=preview.substring(0,160)+"…";
            TextView snippet=Ui.label(this,preview,15,colors.text);Ui.emphasize(snippet);
            row.addView(snippet);
            String metadata=item.unread?"Unread":"Saved";
            if(item.source!=null)metadata+=" · "+item.source;
            if(item.when>0)metadata+=" · "+DateFormat.getDateTimeInstance().format(new Date(item.when));
            Ui.place(this,row,Ui.label(this,metadata,12,colors.sub),3);
            TextView open=Ui.action(this,"Open text",false,colors);open.setOnClickListener(v->{
                if(item.unread)library.mark(item.id,false);
                ScreenAiController.saved(this,item.text,item.source);finish();
            });Ui.place(this,row,open,4);
            LinearLayout actions=new LinearLayout(this);
            TextView mark=Ui.action(this,item.unread?"Mark read":"Read later",false,colors);
            mark.setOnClickListener(v->{library.mark(item.id,!item.unread);render();});
            actions.addView(mark,new LinearLayout.LayoutParams(0,-2,1));
            TextView remove=Ui.action(this,"Delete",false,colors);remove.setOnClickListener(v->new AlertDialog.Builder(this)
                    .setTitle("Delete saved text?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
                        library.delete(item.id);render();
                    }).show());
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMarginStart(Ui.dp(this,5));actions.addView(remove,lp);
            Ui.place(this,row,actions,4);Ui.place(this,rows,row,5);
        }
        if(count==0)Ui.place(this,rows,Ui.label(this,"No saved items matching this view.",14,colors.sub),12);
    }
    @Override protected void onStop(){super.onStop();if(!isChangingConfigurations())finish();}
    @Override protected void onDestroy(){if(rows!=null)rows.removeAllViews();if(search!=null)search.setText("");super.onDestroy();}
}
