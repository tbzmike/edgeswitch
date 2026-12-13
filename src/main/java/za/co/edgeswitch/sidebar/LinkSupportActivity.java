package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Read-only settings view of installed applications' declared supported links. */
public final class LinkSupportActivity extends Activity {
    private CancellationSignal pending;
    private Ui.Palette colors;
    private TextView status,refresh;
    private EditText filter;
    private ListView list;
    private List<LinkSupportIndex.Row> rows=new ArrayList<>();

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        colors=new Ui.Palette(this);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,16);root.setPadding(pad,pad,pad,pad);
        root.setFitsSystemWindows(true);root.setBackgroundColor(colors.bg);
        TextView back=Ui.action(this,"‹ Back",false,colors);
        back.setOnClickListener(v->finish());Ui.place(this,root,back,6);
        Ui.place(this,root,Ui.label(this,"Supported links",28,colors.text),6);
        status=Ui.label(this,"Loading the saved list…",14,colors.sub);
        Ui.place(this,root,status,6);
        refresh=Ui.action(this,"Refresh supported links",true,colors);
        refresh.setOnClickListener(v->load(true));Ui.place(this,root,refresh,6);
        filter=new EditText(this);
        filter.setTextColor(colors.text);filter.setHintTextColor(colors.sub);
        filter.setSingleLine(true);
        filter.setHint("Search apps or domains");
        filter.setInputType(android.text.InputType.TYPE_CLASS_TEXT
            |android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        filter.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        Ui.place(this,root,filter,6);
        list=new ListView(this);list.setDividerHeight(0);
        root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        list.setOnItemClickListener((parent,v,pos,id)->detail((LinkSupportIndex.Row)parent.getItemAtPosition(pos)));
        filter.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){render();}
            @Override public void afterTextChanged(Editable e){}
        });
        setContentView(root);
        SettingsFinder.reveal(this,root);
    }

    @Override protected void onStart(){super.onStart();load(false);}
    @Override protected void onStop(){
        if(pending!=null){pending.cancel();pending=null;}
        super.onStop();
    }

    private void load(boolean explicit){
        if(pending!=null||!ManualData.interactive(this))return;
        CancellationSignal token=new CancellationSignal();pending=token;
        refresh.setEnabled(false);
        if(explicit)status.setText("Checking for new, updated and removed apps…");
        new Thread(()->{
            LinkSupportIndex.Snapshot prior=LinkSupportIndex.read(this);
            if(!explicit&&prior.when>0){postSnapshot(token,prior,true,null);return;}
            postSnapshot(token,prior,false,null);
            try{
                token.throwIfCanceled();
                LinkSupportIndex.Snapshot updated=LinkSupportIndex.refresh(getApplicationContext(),token);
                postSnapshot(token,updated,true,null);
            }catch(android.os.OperationCanceledException stop){/* View closed. */}
            catch(RuntimeException unavailable){postSnapshot(token,prior,true,"Couldn’t refresh. Kept the previous list.");}
        },"EdgeSwitch supported links").start();
    }
    private void postSnapshot(CancellationSignal token,LinkSupportIndex.Snapshot snapshot,boolean done,String error){
        runOnUiThread(()->{
            if(pending!=token||token.isCanceled()||isDestroyed()||isFinishing())return;
            rows=snapshot.alphabetic();render();
            if(!done)return;
            pending=null;refresh.setEnabled(true);
            String summary=snapshot.rows.size()+" installed apps · "+snapshot.rescanned+" checked";
            if(snapshot.unknown>0)summary+=" · "+snapshot.unknown+" partially read";
            if(snapshot.when>0)summary+="\nUpdated "+DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT)
                    .format(new Date(snapshot.when));
            status.setText(error==null?summary:error+"\n"+summary);
        });
    }

    private void render(){
        if(list==null)return;
        String query=filter.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<LinkSupportIndex.Row> shown=new ArrayList<>();
        for(LinkSupportIndex.Row row:rows){
            boolean hit=query.isEmpty()||row.label.toLowerCase(Locale.ROOT).contains(query)||row.pkg.contains(query);
            if(!hit)for(String h:row.links.domains)if(h.contains(query)){hit=true;break;}
            if(hit)shown.add(row);
        }
        list.setAdapter(new BaseAdapter(){
            @Override public int getCount(){return shown.size();}
            @Override public LinkSupportIndex.Row getItem(int i){return shown.get(i);}
            @Override public long getItemId(int i){return i;}
            @Override public View getView(int i,View recycled,ViewGroup parent){
                LinearLayout row;
                if(recycled==null){
                    row=new LinearLayout(LinkSupportActivity.this);row.setOrientation(LinearLayout.VERTICAL);
                    int pad=Ui.dp(LinkSupportActivity.this,10);row.setPadding(pad,pad,pad,pad);
                    row.addView(Ui.label(LinkSupportActivity.this,"",17,colors.text));
                    row.addView(Ui.label(LinkSupportActivity.this,"",13,colors.sub));
                }else row=(LinearLayout)recycled;
                LinkSupportIndex.Row item=getItem(i);
                ((TextView)row.getChildAt(0)).setText(item.label+(item.frozen?" · Frozen":""));
                ((TextView)row.getChildAt(1)).setText(summary(item));
                return row;
            }
        });
    }
    private String summary(LinkSupportIndex.Row row){
        List<String> info=new ArrayList<>();
        if(!row.links.domains.isEmpty())info.add(row.links.domains.size()+" declared link patterns");
        if(row.links.generic)info.add("General web links");
        if(row.links.mail)info.add("Email links");
        if(!row.links.complete)info.add("Some declarations couldn’t be read");
        return info.isEmpty()?"No web or email links declared":android.text.TextUtils.join(" · ",info);
    }
    private void detail(LinkSupportIndex.Row row){
        StringBuilder body=new StringBuilder(row.pkg).append("\n\n").append(summary(row));
        int shown=0;
        for(String h:row.links.domains){
            if(shown++>=250){body.append("\nMore declarations are available by searching for a domain.");break;}
            body.append('\n').append(h);
        }
        body.append("\n\nThese are app declarations, not a guarantee for every URL. EdgeSwitch checks Android’s exact match before opening a link.");
        new AlertDialog.Builder(this).setTitle(row.label).setMessage(body).setPositiveButton("Done",null).show();
    }
}
