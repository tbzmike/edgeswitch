package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

/** Compact, native-themed preview and explicit local action grid. */
public final class ScreenAiActivity extends Activity {
    private Ui.Palette colors;
    private EditText text;
    private TextView status;
    private LinearLayout results;
    private ScreenAiSpeech speech;
    private String source;
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        if(!ScreenAiPrefs.enabled(this)||!ScreenAiController.unlocked(this)){finish();return;}
        ScreenAiPrefs.applyScreenshotProtection(this,getWindow());
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        setFinishOnTouchOutside(true);
        colors=new Ui.Palette(this,true);
        speech=new ScreenAiSpeech(this);
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(this,14),Ui.dp(this,10),Ui.dp(this,14),Ui.dp(this,12));
        card.setBackground(Ui.bordered(this,colors.bg,24,colors.outline));
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=Ui.label(this,"Screen AI",21,colors.text);Ui.emphasize(title);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView close=Ui.action(this,"×",false,colors);close.setContentDescription("Close Screen AI");close.setOnClickListener(v->finish());
        header.addView(close);card.addView(header);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);scroll.addView(body);
        // A bounded preview, scrollable on small phones/keyboard. Not a persistent overlay.
        card.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        String initial="",message="Tap Read screen to capture the current permitted app, or paste selected text.";
        ScreenAiController.Handoff captured=ScreenAiController.take(getIntent().getStringExtra(ScreenAiController.TOKEN));
        if(captured!=null){
            initial=captured.text==null?"":captured.text;source=captured.source;message=captured.message;
        }else{
            String action=getIntent().getAction();
            CharSequence shared=null;
            try{
                if(Intent.ACTION_PROCESS_TEXT.equals(action)&&"text/plain".equals(getIntent().getType()))shared=getIntent().getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
                else if(Intent.ACTION_SEND.equals(action)&&"text/plain".equals(getIntent().getType()))shared=getIntent().getCharSequenceExtra(Intent.EXTRA_TEXT);
            }catch(RuntimeException malformed){message="Could not read the selected plain text."; }
            if(shared!=null){
                if(shared.length()>ScreenAiPrivacy.MAX_TEXT)message="Selected text was too large; choose a smaller portion.";
                else if(ScreenAiPrivacy.sensitiveText(shared.toString()))message="Verification codes and sensitive credentials aren't processed.";
                else {initial=ScreenAiPrivacy.clean(shared.toString());message="Selected text · Review before using local actions.";}
            }
        }
        TextView context=Ui.label(this,source==null?"On-device tools":"Source: "+source,14,colors.accent);
        Ui.emphasize(context);Ui.place(this,body,context,4);
        status=Ui.label(this,message,13,colors.sub);Ui.place(this,body,status,4);
        if(Build.VERSION.SDK_INT>=34&&initial.isEmpty()){
            TextView read=Ui.action(this,ScreenAiPrefs.captureAllowed(this)&&ScreenAiAccessService.current()!=null?"Read screen again":"Enable screen reading",true,colors);
            read.setOnClickListener(v->readScreen());
            Ui.place(this,body,read,6);
            if(ScreenAiPrefs.captureAllowed(this)&&!ScreenAiPrefs.allSupported(this)){
                TextView broad=Ui.action(this,"Allow supported apps",false,colors);
                broad.setOnClickListener(v->ScreenAiSettingsActivity.requestSupportedApps(this));
                Ui.place(this,body,broad,4);
            }
        }
        text=new EditText(this);
        text.setTextColor(colors.text);text.setHintTextColor(colors.sub);text.setTextSize(15);
        text.setBackground(Ui.bordered(this,colors.panel,14,colors.outline));
        text.setPadding(Ui.dp(this,10),Ui.dp(this,8),Ui.dp(this,10),Ui.dp(this,8));
        text.setHint("Screen text preview (or enter text manually)");
        text.setContentDescription("Screen AI text preview");
        text.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        text.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        text.setSaveEnabled(false);text.setFilters(new InputFilter[]{new InputFilter.LengthFilter(ScreenAiPrivacy.MAX_TEXT)});
        text.setMinLines(3);text.setMaxLines(7);text.setGravity(Gravity.TOP|Gravity.START);
        text.setText(initial);
        final boolean capturedScreen=!initial.isEmpty()&&source!=null;
        if(capturedScreen){
            TextView preview=Ui.action(this,"View / edit captured screen text",false,colors);
            preview.setOnClickListener(v->{
                boolean visible=text.getVisibility()==View.VISIBLE;
                text.setVisibility(visible?View.GONE:View.VISIBLE);
                preview.setText(visible?"View / edit captured screen text":"Hide captured screen text");
            });
            Ui.place(this,body,preview,4);
            text.setVisibility(View.GONE);
            Ui.place(this,body,text,5);
            grid(body,"AI Summary",()->cloudAction("summary"),"AI Writer",()->cloudAction("writer-menu"));
            grid(body,"Chat Screen",()->cloudAction("chat"),"Read aloud",()->withText(value->speech.speak(value,status::setText)));
            grid(body,"Smart extract",()->withText(this::extract),"Save content",()->save(false));
            grid(body,"Create flashcards",()->cloudAction("flashcards"),"Custom actions",()->cloudAction("custom-menu"));
            grid(body,"Stop audio",()->{speech.close();status.setText("Playback stopped.");},"Copy text",()->withText(value->copy(this,value,status)));
            grid(body,"Library",()->open(ScreenAiLibraryActivity.class),"Settings",()->open(ScreenAiSettingsActivity.class));
        }else {
            Ui.place(this,body,text,8);
            grid(body,"Read aloud",()->withText(value->speech.speak(value,status::setText)),"Stop audio",()->{speech.close();status.setText("Playback stopped.");});
            grid(body,"Smart extract",()->withText(this::extract),"Copy text",()->withText(value->copy(this,value,status)));
            grid(body,"Save",()->save(false),"Read later",()->save(true));
            grid(body,"Library",()->open(ScreenAiLibraryActivity.class),"Settings",()->open(ScreenAiSettingsActivity.class));
        }
        LinearLayout more=new LinearLayout(this);more.setOrientation(LinearLayout.VERTICAL);
        more.setVisibility(capturedScreen?View.GONE:View.VISIBLE);
        if(capturedScreen){
            TextView expand=Ui.action(this,"More Screen AI tools",false,colors);
            expand.setOnClickListener(v->{boolean shown=more.getVisibility()==View.VISIBLE;
                more.setVisibility(shown?View.GONE:View.VISIBLE);expand.setText(shown?"More Screen AI tools":"Hide extra tools");});
            Ui.place(this,body,expand,5);
            grid(more,"AI Smart Extract",()->cloudAction("extract"),"Translate screen",()->cloudAction("translate"));
            grid(more,"Explain screen",()->cloudAction("explain-screen"),"Read later",()->save(true));
        }
        grid(more,"My Info Vault",()->ScreenAiCloudSheet.open(this,"","vault",null),"Review flashcards",()->ScreenAiCloudSheet.open(this,"","study",null));
        TextView chats=Ui.action(this,"Saved conversations",false,colors);chats.setOnClickListener(v->ScreenAiCloudSheet.open(this,"","saved-chats",null));Ui.place(this,more,chats,5);
        TextView cloud=Ui.action(this,"Cloud AI · optional",false,colors);
        cloud.setOnClickListener(v->{
            if(speech!=null)speech.close();
            ScreenAiCloudSheet.open(this,text.getText().toString(),null,null);
        });
        Ui.place(this,more,cloud,6);
        Ui.place(this,body,more,4);
        results=new LinearLayout(this);results.setOrientation(LinearLayout.VERTICAL);Ui.place(this,body,results,4);
        TextView note=Ui.label(this,"Local actions remain on-device. Optional Cloud AI is separate and requires explicit review before any request.",12,colors.sub);
        Ui.place(this,body,note,8);
        card.setFocusableInTouchMode(true);card.requestFocus();
        setContentView(card);
        int width=Math.min(getResources().getDisplayMetrics().widthPixels-Ui.dp(this,22),Ui.dp(this,390));
        int height=Math.min(getResources().getDisplayMetrics().heightPixels-Ui.dp(this,44),Ui.dp(this,590));
        getWindow().setLayout(Math.max(Ui.dp(this,200),width),Math.max(Ui.dp(this,210),height));
    }
    private void cloudAction(String action){
        if(speech!=null)speech.close();
        withText(value->ScreenAiCloudSheet.open(this,value,action,null));
    }
    private void readScreen(){
        if(!ScreenAiController.unlocked(this)||!ScreenAiPrefs.enabled(this)){finish();return;}
        if(!ScreenAiPrefs.captureAllowed(this)){
            ScreenAiSettingsActivity.requestSupportedApps(this);
            return;
        }
        if(ScreenAiAccessService.current()==null){
            ScreenAiSettingsActivity.openAccessibility(this);finish();return;
        }
        Context app=getApplicationContext();
        finish();
        // The explicit tap closes the preview before sampling the focused application.
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->ScreenAiController.open(app),350);
    }
    private void grid(LinearLayout body,String first,Runnable a,String second,Runnable b){
        LinearLayout row=new LinearLayout(this);
        TextView left=Ui.action(this,first,false,colors),right=Ui.action(this,second,false,colors);
        left.setOnClickListener(v->a.run());right.setOnClickListener(v->b.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMarginEnd(Ui.dp(this,6));
        row.addView(left,lp);row.addView(right,new LinearLayout.LayoutParams(0,-2,1));
        Ui.place(this,body,row,6);
    }
    private void withText(java.util.function.Consumer<String> action){
        if(!ScreenAiController.unlocked(this)||!ScreenAiPrefs.enabled(this)){finish();return;}
        String value=ScreenAiPrivacy.clean(text.getText().toString());
        if(value.isEmpty()){status.setText("Read the screen or enter selected text first.");return;}
        if(ScreenAiPrivacy.sensitiveText(value)){status.setText("Verification codes and sensitive credentials aren't processed.");return;}
        action.accept(value);
    }
    private void extract(String value){
        results.removeAllViews();
        List<ScreenAiEntities.Item> items=ScreenAiEntities.extract(value);
        status.setText(items.isEmpty()?"No validated dates, email addresses, links, formatted phone numbers or labelled tasks.":items.size()+" validated items · tap Copy to use");
        for(ScreenAiEntities.Item item:items){
            LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(Ui.dp(this,8),Ui.dp(this,6),Ui.dp(this,8),Ui.dp(this,6));
            card.setBackground(Ui.shape(this,colors.panel,13));
            TextView label=Ui.label(this,item.type,12,colors.accent);Ui.emphasize(label);card.addView(label);
            TextView valueView=Ui.label(this,item.value,14,colors.text);card.addView(valueView);
            TextView copy=Ui.action(this,"Copy "+item.type,false,colors);
            copy.setOnClickListener(v->copy(this,item.value,status));Ui.place(this,card,copy,4);
            Ui.place(this,results,card,5);
        }
    }
    static void copy(Context c,String value,TextView status){
        if(!ScreenAiController.unlocked(c)||!ScreenAiPrefs.enabled(c)||ScreenAiPrivacy.sensitiveText(value))return;
        ClipboardManager clipboard=c.getSystemService(ClipboardManager.class);
        if(clipboard==null){status.setText("Clipboard unavailable.");return;}
        // Explicit button only; never getPrimaryClip or auto-copy.
        ClipData clip=ClipData.newPlainText("Screen AI text",value);
        if(Build.VERSION.SDK_INT>=24){
            PersistableBundle privacy=new PersistableBundle();
            privacy.putBoolean("android.content.extra.IS_SENSITIVE",true);clip.getDescription().setExtras(privacy);
        }
        clipboard.setPrimaryClip(clip);status.setText("Copied.");
    }
    private void save(boolean unread){
        withText(value->{
            CheckBox metadata=new CheckBox(this);metadata.setText("Include source and date/time");metadata.setChecked(false);
            metadata.setPadding(Ui.dp(this,18),Ui.dp(this,8),Ui.dp(this,18),Ui.dp(this,8));
            new AlertDialog.Builder(this).setTitle(unread?"Save to read later?":"Save to private library?")
                    .setMessage("Only the reviewed text is saved on this device. Source and timestamp are optional. Nothing is uploaded.")
                    .setView(metadata).setNegativeButton("Cancel",null)
                    .setPositiveButton("Save",(d,w)->{
                        if(!ScreenAiController.unlocked(this)||!ScreenAiPrefs.enabled(this))return;
                        status.setText(new ScreenAiLibrary(this).save(value,source,metadata.isChecked(),unread)
                                ?(unread?"Saved to read later.":"Saved privately."):"Could not save; library may be full or unavailable.");
                    }).show();
        });
    }
    private void open(Class<?> activity){speech.close();startActivity(new Intent(this,activity));finish();}
    @Override protected void onPause(){if(speech!=null)speech.close();super.onPause();}
    @Override protected void onResume(){super.onResume();ScreenAiPrefs.applyScreenshotProtection(this,getWindow());if(!ScreenAiPrefs.enabled(this)||!ScreenAiController.unlocked(this))finish();}
    @Override protected void onStop(){super.onStop();if(!isChangingConfigurations())finish();}
    @Override protected void onDestroy(){
        ScreenAiCloudSheet.close(this);
        if(speech!=null){speech.close();speech=null;}
        if(text!=null){text.setText("");text=null;}
        if(results!=null)results.removeAllViews();
        source=null;super.onDestroy();
    }
}
