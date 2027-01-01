package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;

/** Explicit user-facing cloud preview, native action/result views, and private local study/template tools.
 * No persistence of session credentials or automatic screen/chat history saves; only reviewed, explicit local saves. */
final class ScreenAiCloudSheet implements Application.ActivityLifecycleCallbacks {
    /** Callers may supply only a separately verified focused-field replacement.
     * No Send, keyboard submit, auto-publish, or broad accessibility operation. */
    interface Insertion {boolean insert(String reviewedDraft);}
    private static final WeakHashMap<Activity,ScreenAiCloudSheet> OPEN=new WeakHashMap<>();
    private static final String PREFS="screen_ai_cloud_controls",ENABLE="allow_cloud";
    private final Activity owner;
    private final Ui.Palette colors;
    private final Dialog dialog;
    private final LinearLayout root;
    private final ScrollView scroll;
    private final LinearLayout body;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ScreenAiCloudClient client;
    private final ScreenAiCloudLibrary library;
    private final Insertion insertion;
    private final List<EditText> editors=new ArrayList<>();
    private final List<ScreenAiCloudPolicy.Turn> history=new ArrayList<>();
    private final SharedPreferences prefs;
    // Process-local capability only. No invitation or token saved to disk.
    // Accessed exclusively by the main/UI thread; the client synchronizes token access.
    private static ScreenAiCloudClient.Session session;
    private static Context authContext;
    private static BroadcastReceiver lockReceiver;
    private static final Handler AUTH_MAIN=new Handler(Looper.getMainLooper());
    private static Runnable authExpiry;
    static void clearAuthentication(){
        if(authExpiry!=null){AUTH_MAIN.removeCallbacks(authExpiry);authExpiry=null;}
        if(lockReceiver!=null&&authContext!=null)try{authContext.unregisterReceiver(lockReceiver);}catch(RuntimeException ignored){}
        lockReceiver=null;authContext=null;
        if(session!=null){session.close();session=null;}
    }
    static void rememberAuthentication(Context context,ScreenAiCloudClient.Session value){
        clearAuthentication();
        session=value;authContext=context.getApplicationContext();
        authExpiry=ScreenAiCloudSheet::clearAuthentication;
        AUTH_MAIN.postDelayed(authExpiry,value.remainingMs());
        lockReceiver=new BroadcastReceiver(){
            @Override public void onReceive(Context c,Intent i){if(Intent.ACTION_SCREEN_OFF.equals(i.getAction()))clearAuthentication();}
        };
        try{
            IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            if(Build.VERSION.SDK_INT>=33)authContext.registerReceiver(lockReceiver,filter,Context.RECEIVER_NOT_EXPORTED);
            else authContext.registerReceiver(lockReceiver,filter);
        }catch(RuntimeException unavailable){clearAuthentication();}
    }
    static boolean signedIn(){
        if(session==null)return false;
        if(!session.ready()){clearAuthentication();return false;}
        return true;
    }
    private ScreenAiCloudClient.Control operation;
    private Thread worker,cancelWorker;
    private ScreenAiCloudClient.Control cancellationNotice;
    private Runnable deadline;
    private boolean closed,includeHistory;
    private String savedChatId,savedChatTitle;
    private String mode="summary",selected="",prompt="",language="";
    private TextView status;
    private ScreenAiCloudProtocol.Result response;

    static boolean allowed(Context c){return ScreenAiPrefs.enabled(c)&&ScreenAiController.unlocked(c);}
    static void open(Activity owner,String selectedText,String mode,Insertion insertion){
        openWithClient(owner,selectedText,mode,insertion,new ScreenAiCloudClient());
    }
    // Package-private fixture seam: production entry above always supplies the fixed HTTPS client.
    static void openWithClient(Activity owner,String selectedText,String mode,Insertion insertion,ScreenAiCloudClient client){
        if(owner==null||owner.isFinishing()||owner.isDestroyed()||!allowed(owner))return;
        if(selectedText==null||!ScreenAiCloudPolicy.string(selectedText,ScreenAiCloudPolicy.INPUT)||!ScreenAiCloudPolicy.safe(selectedText)){
            Toast.makeText(owner,"Sensitive or oversized selection cannot be processed.",Toast.LENGTH_SHORT).show();return;
        }
        close(owner);
        ScreenAiCloudSheet sheet=new ScreenAiCloudSheet(owner,selectedText,insertion,client);
        OPEN.put(owner,sheet);
        if("writer-menu".equals(mode))sheet.writerMenu();
        else if("custom-menu".equals(mode))sheet.templatePage();
        else if("vault".equals(mode))sheet.vaultPage();
        else if("study".equals(mode))sheet.reviewCard(0,false,false);
        else if("saved-chats".equals(mode))sheet.chatLibrary();
        else if("explain-screen".equals(mode)){sheet.mode="custom";sheet.prompt="Explain this screen clearly in plain language. Distinguish facts from uncertainty.";sheet.edit();}
        else if(mode!=null&&ScreenAiCloudPolicy.MODES.contains(mode)&&!"visual".equals(mode)&&!"transcribe".equals(mode)){
            sheet.mode=mode;sheet.edit();
        }else sheet.menu();
        sheet.show();
    }
    static void settings(Activity owner){
        if(owner==null||owner.isFinishing()||owner.isDestroyed()||!allowed(owner))return;
        close(owner);
        ScreenAiCloudSheet sheet=new ScreenAiCloudSheet(owner,"",null,new ScreenAiCloudClient());OPEN.put(owner,sheet);
        sheet.settingsPage();sheet.show();
    }
    static void close(Activity owner){
        ScreenAiCloudSheet s=OPEN.remove(owner);
        if(s!=null)s.dispose();
    }
    private ScreenAiCloudSheet(Activity owner,String selected,Insertion insertion,ScreenAiCloudClient client){
        this.client=client;
        this.owner=owner;this.selected=selected;this.insertion=insertion;
        colors=new Ui.Palette(owner,true);library=new ScreenAiCloudLibrary(owner);
        prefs=owner.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        dialog=new Dialog(owner);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(false);
        root=new LinearLayout(owner);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Ui.dp(owner,14),Ui.dp(owner,12),Ui.dp(owner,14),Ui.dp(owner,12));
        root.setBackground(Ui.bordered(owner,colors.bg,24,colors.outline));
        scroll=new ScrollView(owner);scroll.setFillViewport(false);
        body=new LinearLayout(owner);body.setOrientation(LinearLayout.VERTICAL);scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView close=Ui.action(owner,"Close Screen AI",false,colors);
        close.setOnClickListener(v->dispose());Ui.place(owner,root,close,8);
        dialog.setContentView(root);
        dialog.setOnDismissListener(d->dispose());
        owner.getApplication().registerActivityLifecycleCallbacks(this);
    }
    private boolean alive(){return !closed&&!owner.isFinishing()&&!owner.isDestroyed()&&allowed(owner);}
    private boolean enabled(){return client.configured()&&prefs.getBoolean(ENABLE,true);}
    private void show(){
        if(!alive()){dispose();return;}
        Window window=dialog.getWindow();
        if(window!=null){
            ScreenAiPrefs.applyScreenshotProtection(owner,window);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        try{
            dialog.show();
            if(window!=null){
                int w=Math.min(owner.getResources().getDisplayMetrics().widthPixels-Ui.dp(owner,20),Ui.dp(owner,420));
                int h=Math.min(owner.getResources().getDisplayMetrics().heightPixels-Ui.dp(owner,40),Ui.dp(owner,650));
                window.setLayout(Math.max(Ui.dp(owner,190),w),Math.max(Ui.dp(owner,230),h));
            }
        }catch(RuntimeException unavailable){dispose();}
    }
    private void wipeEditors(){
        for(EditText field:editors){field.setText("");field.clearFocus();}
        editors.clear();
    }
    private void page(String title,String note){
        wipeEditors();body.removeAllViews();scroll.scrollTo(0,0);
        TextView header=Ui.label(owner,title,21,colors.text);Ui.emphasize(header);Ui.place(owner,body,header,0);
        if(note!=null&&!note.isEmpty())label(note,13,colors.sub);
        status=Ui.label(owner,"",13,colors.accent);Ui.place(owner,body,status,5);
        root.setFocusableInTouchMode(true);root.requestFocus();
    }
    private void say(String message){if(status!=null)status.setText(message);}
    private TextView label(String text,int size,int color){
        TextView v=Ui.label(owner,text,size,color);v.setAutoLinkMask(0);
        v.setLinksClickable(false);Ui.place(owner,body,v,7);return v;
    }
    private TextView plain(String text){
        TextView v=label(text,15,colors.text);v.setTextIsSelectable(true);return v;
    }
    private void button(String text,boolean primary,Runnable click){
        TextView v=Ui.action(owner,text,primary,colors);
        v.setOnClickListener(view->{if(alive())click.run();else dispose();});
        Ui.place(owner,body,v,6);
    }
    private void two(String a,Runnable left,String b,Runnable right){
        LinearLayout row=new LinearLayout(owner);
        TextView x=Ui.action(owner,a,false,colors),y=Ui.action(owner,b,false,colors);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMarginEnd(Ui.dp(owner,6));
        row.addView(x,p);row.addView(y,new LinearLayout.LayoutParams(0,-2,1));
        x.setOnClickListener(v->{if(alive())left.run();else dispose();});
        y.setOnClickListener(v->{if(alive())right.run();else dispose();});
        Ui.place(owner,body,row,6);
    }
    private EditText field(String heading,String value,int bytes,boolean multiline,boolean secret){
        label(heading,13,colors.sub);
        EditText e=new EditText(owner);
        e.setTextColor(colors.text);e.setHintTextColor(colors.sub);e.setBackground(Ui.bordered(owner,colors.panel,14,colors.outline));
        e.setTextSize(15);e.setPadding(Ui.dp(owner,10),Ui.dp(owner,8),Ui.dp(owner,10),Ui.dp(owner,8));
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                |(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:(multiline?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0)));
        e.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        e.setSaveEnabled(false);
        e.setSingleLine(!multiline);
        if(multiline){e.setGravity(Gravity.TOP|Gravity.START);e.setMinLines(3);e.setMaxLines(7);}
        // Reject an oversized edit as a whole instead of silently truncating a request.
        e.setFilters(new InputFilter[]{(source,start,end,dest,dstart,dend)->{
            if(source.length()>bytes||dest.length()-(dend-dstart)+end-start>bytes)return dest.subSequence(dstart,dend);
            String candidate=dest.subSequence(0,dstart).toString()+source.subSequence(start,end)+dest.subSequence(dend,dest.length());
            if(!ScreenAiCloudPolicy.string(candidate,bytes)){
                say("Text is too large or contains unsupported characters; edit was not accepted.");
                return dest.subSequence(dstart,dend);
            }
            return null;
        }});
        e.setText(value);editors.add(e);Ui.place(owner,body,e,5);return e;
    }
    private void menu(){
        response=null;
        page("Screen AI · Cloud tools",client.configured()
                ?"Free shared cloud AI · no account or invitation required. Review exactly what leaves your phone for Groq via Supabase. Cloud AI is optional and never runs on its own."
                :"Cloud provider is not configured. No network requests are possible. Offline prompt and flashcard libraries are available.");
        two("Summary",()->choose("summary"),"Write",()->choose("writer"));
        two("Grammar / rewrite",()->choose("grammar"),"Reply",()->choose("reply"));
        two("Create post",()->choose("post"),"Translate",()->choose("translate"));
        two("Chat",()->choose("chat"),"Smart extract",()->choose("extract"));
        two("Create flashcards",()->choose("flashcards"),"Custom prompt",()->choose("custom"));
        two("Prompt library",this::templatePage,"Review flashcards",()->reviewCard(0,false,false));
        two("My Info Vault",this::vaultPage,"Saved chats",this::chatLibrary);
        label("Visual assistance and audio transcription are unavailable until separately configured and verified, with a safe media preview.",13,colors.sub);
        button("Cloud AI settings",false,this::settingsPage);
    }
    private void saveConversation(){
        page("Save conversation locally?","Only these reviewed recent turns are stored on your phone. No account or automatic cloud backup.");
        EditText title=field("Conversation title",savedChatTitle==null?"Screen discussion":savedChatTitle,96,false,false);
        for(ScreenAiCloudPolicy.Turn turn:history){label(turn.role.equals("user")?"You":"AI",13,colors.accent);plain(turn.text);}
        button("Save conversation",true,()->{
            String name=title.getText().toString().trim();
            boolean ok=library.saveChat(savedChatId,name,history);
            if(ok){savedChatTitle=name;List<ScreenAiCloudLibrary.SavedChat> list=library.chats();
                if(savedChatId==null&&!list.isEmpty())savedChatId=list.get(0).id;}
            resultPage("");say(ok?"Conversation saved locally.":"Could not save this conversation.");
        });button("Cancel",false,()->resultPage(""));
    }
    private void chatLibrary(){
        page("Saved conversations","Only conversations you explicitly saved. Resume them or delete the local record.");
        List<ScreenAiCloudLibrary.SavedChat> saved=library.chats();
        if(saved.isEmpty())label("No saved conversations.",14,colors.sub);
        for(ScreenAiCloudLibrary.SavedChat chat:saved){
            label(chat.title,15,colors.accent);label(java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(chat.when)),12,colors.sub);
            two("Open",()->viewConversation(chat),"Delete",()->{
                page("Delete conversation?","Only this saved local record will be deleted.");plain(chat.title);
                button("Delete",true,()->{library.deleteChat(chat.id);if(chat.id.equals(savedChatId)){savedChatId=null;savedChatTitle=null;}chatLibrary();});
                button("Cancel",false,this::chatLibrary);
            });
        }
        button("All actions",false,this::menu);
    }
    private void viewConversation(ScreenAiCloudLibrary.SavedChat chat){
        page(chat.title,"Saved locally. Resume to ask another question; reviewed prior turns can be included.");
        for(ScreenAiCloudPolicy.Turn turn:chat.turns){label(turn.role.equals("user")?"You":"AI",13,colors.accent);plain(turn.text);}
        button("Resume chat",true,()->{
            history.clear();history.addAll(chat.turns);savedChatId=chat.id;savedChatTitle=chat.title;
            mode="chat";selected="";prompt="";includeHistory=true;edit();
        });button("Back",false,this::chatLibrary);
    }
    private void writerMenu(){
        page("AI Writer","Use the current screen as context. Review the actual text and instructions before sending.");
        two("Write / draft",()->choose("writer"),"Rewrite / fix grammar",()->choose("grammar"));
        two("Contextual reply",()->choose("reply"),"Create post",()->choose("post"));
        two("Translate",()->choose("translate"),"My Info Vault",this::vaultPage);
        button("All actions",false,this::menu);
    }
    private void vaultPage(){
        page("My Info Vault","Save reusable context privately on this phone. No automatic sharing. Avoid private credentials and sensitive account data.");
        List<ScreenAiCloudLibrary.VaultEntry> items=library.vault();
        if(items.isEmpty())label("Nothing saved. Add your role, preferred tone, project details or sign-off.",14,colors.sub);
        for(ScreenAiCloudLibrary.VaultEntry item:items){
            label(item.label,14,colors.accent);plain(item.value);
            two("Edit",()->editVault(item),"Delete",()->{
                page("Delete vault item?","This removes the selected private item.");
                plain(item.label);button("Delete",true,()->{library.deleteVault(item.id);vaultPage();});button("Cancel",false,this::vaultPage);
            });
        }
        button("Add vault item",true,()->editVault(null));button("All actions",false,this::menu);
    }
    private void editVault(ScreenAiCloudLibrary.VaultEntry item){
        page(item==null?"New vault item":"Edit vault item","Only you decide what is stored and included in a writing request.");
        EditText name=field("Label",item==null?"":item.label,96,false,false);
        EditText value=field("Reusable context",item==null?"":item.value,1024,true,false);
        button("Save locally",true,()->{
            if(library.editVault(item==null?null:item.id,name.getText().toString().trim(),value.getText().toString().trim()))vaultPage();
            else say("Could not save. Check content and length.");
        });button("Cancel",false,this::vaultPage);
    }
    private void includeVault(EditText instructions){
        List<ScreenAiCloudLibrary.VaultEntry> items=library.vault();
        if(items.isEmpty()){say("No vault items. Add them in My Info Vault.");return;}
        String[] titles=new String[items.size()];boolean[] checked=new boolean[items.size()];
        for(int i=0;i<items.size();i++)titles[i]=items.get(i).label;
        new android.app.AlertDialog.Builder(owner).setTitle("Include selected context in this draft")
                .setMultiChoiceItems(titles,checked,(d,i,on)->checked[i]=on)
                .setNegativeButton("Cancel",null).setPositiveButton("Insert into review",(d,w)->{
                    for(int i=0;i<items.size();i++)if(checked[i])append(instructions,items.get(i).label+": "+items.get(i).value);
                }).show();
    }
    private void choose(String next){mode=next;prompt="";language="";edit();}
    private void edit(){
        response=null;
        page("Cloud · "+title(mode),"Edit or redact the content. Nothing is sent until a separate confirmation.");
        EditText input=field("Selected text",selected,ScreenAiCloudPolicy.INPUT,true,false);
        EditText instructions=field("Instructions"+("reply".equals(mode)?" · reply intent and tone":""),prompt,ScreenAiCloudPolicy.PROMPT,true,false);
        EditText lang="translate".equals(mode)?field("Translate to language",language,64,false,false):null;
        if("reply".equals(mode)||"writer".equals(mode)||"post".equals(mode)||"grammar".equals(mode)){
            two("Friendly tone",()->append(instructions,"Friendly tone."),"Professional tone",()->append(instructions,"Professional tone."));
            two("Short and direct",()->append(instructions,"Short and direct."),"Formal tone",()->append(instructions,"Formal tone."));
            button("Include My Info Vault",false,()->includeVault(instructions));
        }
        CheckBox carry=new CheckBox(owner);
        carry.setText("Include previous chat turns");carry.setTextColor(colors.text);
        carry.setChecked(includeHistory&&!history.isEmpty());carry.setEnabled(!history.isEmpty());
        if("chat".equals(mode)){
            Ui.place(owner,body,carry,5);
            label(history.size()+" local turns. Every included turn will be shown in the request preview. No server-side chat history.",13,colors.sub);
            button("Saved conversations",false,()->{remember(input,instructions,lang,carry.isChecked());chatLibrary();});
            button("Clear local chat history",false,()->{
                remember(input,instructions,lang,false);history.clear();savedChatId=null;savedChatTitle=null;includeHistory=false;edit();
            });
        }
        if(!client.configured())say("No approved cloud endpoint. This action cannot submit.");
        else if(!enabled())say("Cloud AI is off. Enable it in Cloud AI settings first.");
        else if(!signedIn())say("Ready · authorization happens automatically when you send.");
        else say("Signed in · review your request before sending.");
        button("Review cloud request",true,()->{
            remember(input,instructions,lang,"chat".equals(mode)&&carry.isChecked());
            ScreenAiCloudPolicy.Draft d=new ScreenAiCloudPolicy.Draft(mode,selected,prompt,language,
                    includeHistory?history:java.util.Collections.emptyList());
            if(!d.valid()){say("Check text, instructions, language and history. Sensitive or oversized content is refused.");return;}
            consent(d);
        });
        button("Use saved prompt",false,()->{remember(input,instructions,lang,carry.isChecked());templatePage();});
        two("Cloud settings",()->{remember(input,instructions,lang,carry.isChecked());settingsPage();},"Back to actions",this::menu);
    }
    private static String title(String mode){
        if("summary".equals(mode))return "Summary";
        if("writer".equals(mode))return "Writing assistant";
        if("grammar".equals(mode))return "Grammar and rewrite";
        if("reply".equals(mode))return "Reply draft";
        if("post".equals(mode))return "Post draft";
        if("translate".equals(mode))return "Translation";
        if("chat".equals(mode))return "Chat";
        if("extract".equals(mode))return "Smart extract";
        if("flashcards".equals(mode))return "Flashcards";
        return "Custom prompt";
    }
    private void remember(EditText input,EditText instructions,EditText lang,boolean carry){
        selected=input.getText().toString();prompt=instructions.getText().toString();
        language=lang==null?"":lang.getText().toString();includeHistory="chat".equals(mode)&&carry;
    }
    private void append(EditText e,String value){e.append((e.length()==0?"":"\n")+value);}
    private void consent(ScreenAiCloudPolicy.Draft request){
        page("Review before sending","This exact text and instructions will leave your phone for Groq inference through the EdgeSwitch Supabase function. Private or sensitive content must not be submitted. Cloud inference may count toward a shared allowance, even if cancelled.");
        plain(request.preview());
        if(!client.configured())say("Unavailable: no operator-approved provider is configured.");
        else if(!enabled())say("Cloud AI is off.");
        else if(!signedIn())say("No account needed. Sending also authorizes a short-lived free session.");
        if(client.configured()&&enabled())
            button("Send to cloud AI",true,()->sendReviewed(request));
        button("Edit or redact",false,this::edit);
        button("Cancel request",false,this::menu);
    }
    private void sendReviewed(ScreenAiCloudPolicy.Draft request){
        if(!alive()||!enabled()||!request.valid()){say("Request no longer authorized.");return;}
        if(!signedIn()){
            // Only this already-confirmed Send action activates the public session.
            // No content is sent by the session exchange, no background retry.
            busy("Connecting to free AI",null,control->client.publicSession(true,control),value->{
                rememberAuthentication(owner,value);
                if(!signedIn()){error("Authorization could not be retained. Review a new request to try again.");return;}
                if(alive()&&enabled())sendReviewed(request);
            });
            return;
        }
        final String id=request.requestId();
        final ScreenAiCloudClient.Session auth=session;
        busy("Cloud request",id,control->client.assist(auth,request,id,true,control),value->{
            if(!ScreenAiCloudPolicy.safe(value.plain())){error("The result contains sensitive information and was withheld.");return;}
            if("chat".equals(request.mode)&&"text".equals(value.kind)){
                boolean kept=ScreenAiCloudPolicy.addTurn(history,request,value.text);
                response=value;resultPage(kept?"Chat turn saved only in this open session.":"This turn was too large for carry-forward history.");
            }else{response=value;resultPage("");}
        });
    }
    private void settingsPage(){
        page("Cloud AI settings",client.configured()?"The operator-approved HTTPS endpoint is "+ScreenAiCloudConfig.origin()
                :"Not configured. There is no active provider or endpoint in this build.");
        label("No automatic capture, upload, provider fallback, polling or background refresh. Selected requests only. Groq receives only content explicitly reviewed and sent through Supabase. Inference Zero Data Retention is enabled for the pilot; normal network metadata such as IP, approximate location, device user agent, request timing and status can be retained. Account-free shared allowance, not an unlimited free service. No credentials or account setup needed.",14,colors.sub);
        CheckBox screenshot=new CheckBox(owner);screenshot.setText("Protect Screen AI from screenshots");
        screenshot.setTextColor(colors.text);screenshot.setChecked(ScreenAiPrefs.screenshotProtected(owner));
        screenshot.setOnCheckedChangeListener((v,on)->{
            ScreenAiPrefs.screenshotProtected(owner,on);
            ScreenAiPrefs.applyScreenshotProtection(owner,owner.getWindow());
            ScreenAiPrefs.applyScreenshotProtection(owner,dialog.getWindow());
        });Ui.place(owner,body,screenshot,5);
        CheckBox cloud=new CheckBox(owner);cloud.setText("Allow cloud AI");
        cloud.setTextColor(colors.text);cloud.setChecked(enabled());cloud.setEnabled(client.configured());
        cloud.setOnCheckedChangeListener((v,on)->{
            if(on&&!client.configured()){cloud.setChecked(false);return;}
            prefs.edit().putBoolean(ENABLE,on).apply();
            if(!on){stopNotice();forgetSession();history.clear();includeHistory=false;}
            settingsPage();
        });Ui.place(owner,body,cloud,5);
        if(enabled()){
            label(signedIn()?"Cloud session active.":"Ready · public authorization starts only when you send.",13,colors.sub);
            button("Private invitation (optional)",false,this::login);
            if(signedIn())button("Sign out and clear chat",false,()->{stopNotice();forgetSession();history.clear();includeHistory=false;settingsPage();});
        }
        label("Visual and audio modes remain disabled. They require separately verified provider capability plus an authorized, reviewed media selection; no microphone or screen recording is started here.",13,colors.sub);
        two("Manage prompts",this::templatePage,"Saved flashcards",()->reviewCard(0,false,false));
        button("Return to actions",false,this::menu);
    }
    private void login(){
        if(!enabled()){settingsPage();return;}
        page("Optional private test sign in","The invitation is exchanged only with the approved operator over HTTPS. Session lasts up to 15 minutes in memory, including across popup closures. Private invitations are not required for free public use. Sign out, turn off Screen AI or turn off the screen to clear this session. No previous request will be sent automatically.");
        EditText code=field("Invitation", "",128,false,true);
        button("Exchange invitation",true,()->{
            String invitation=code.getText().toString().trim();
            if(!ScreenAiCloudPolicy.invite(invitation)){say("Invitation format is invalid.");return;}
            if(!enabled()||!alive())return;
            forgetSession();
            busy("Sign in",null,control->client.signIn(invitation,true,control),value->{rememberAuthentication(owner,value);if(!signedIn()){error("Could not retain the invitation session. Sign in again.");return;}edit();say("Private session active. Review and confirm a new request when ready.");});
        });
        button("Back",false,this::settingsPage);
    }
    private interface Work<T>{T run(ScreenAiCloudClient.Control c)throws Exception;}
    private <T> void busy(String title,String requestId,Work<T> task,java.util.function.Consumer<T> received){
        if(operation!=null||!alive()||!enabled())return;
        ScreenAiCloudClient.Control control=new ScreenAiCloudClient.Control();operation=control;
        page(title,"Waiting for the approved provider. You may stop now; an already dispatched inference may still count against quota.");
        button("Stop",true,()->{
            ScreenAiCloudClient.Session auth=session;
            stop();
            // Only an explicit Stop may notify the server with the same opaque ID.
            // No content, retries, polling or background scheduling.
            if(requestId!=null&&auth!=null&&auth.ready()&&alive()&&enabled()){
                stopNotice();
                final ScreenAiCloudClient.Control once=new ScreenAiCloudClient.Control();
                cancellationNotice=once;
                cancelWorker=new Thread(()->{
                    try{client.cancel(auth,requestId,once);}catch(Exception ignored){}
                    finally{
                        once.cancel();
                        main.post(()->{if(cancellationNotice==once){cancellationNotice=null;cancelWorker=null;}});
                    }
                },"Screen AI cancel notice");
                cancelWorker.setDaemon(true);cancelWorker.start();
            }
            edit();say("Stopped. Any late result was discarded.");
        });
        // A newly confirmed request is independent of any prior stop.
        stopNotice();
        worker=new Thread(()->{
            T result=null;String failure=null;int failureStatus=0;
            try{result=task.run(control);}
            catch(ScreenAiCloudClient.Failure denied){failure=denied.getMessage();failureStatus=denied.status;}
            catch(org.json.JSONException invalid){failure="Cloud response or request was invalid. No action was taken.";}
            catch(Exception unavailable){failure="Cloud request did not complete. No automatic retry.";}
            T value=result;String message=failure;int statusCode=failureStatus;
            main.post(()->{
                if(!alive()||!enabled()||operation!=control){
                    if(value instanceof ScreenAiCloudClient.Session)((ScreenAiCloudClient.Session)value).close();
                    if(!alive())dispose();
                    return;
                }
                operation=null;worker=null;
                if(deadline!=null){main.removeCallbacks(deadline);deadline=null;}
                if(statusCode==401)forgetSession();
                if(message!=null)error(message);else if(value!=null)received.accept(value);else error("No usable response.");
            });
        },"Screen AI explicit request");
        worker.setDaemon(true);
        // Absolute UI call deadline, even if a slow server drips bytes faster
        // than the per-read timeout. Exists only while a user request is active.
        deadline=()->{
            if(operation!=control)return;
            stop();
            if(alive())error("Cloud request timed out. No automatic retry.");else dispose();
        };
        main.postDelayed(deadline,requestId==null?25000:75000);
        worker.start();
    }
    private void stopNotice(){
        if(cancellationNotice!=null){cancellationNotice.cancel();cancellationNotice=null;}
        if(cancelWorker!=null){cancelWorker.interrupt();cancelWorker=null;}
    }
    private void stop(){
        if(deadline!=null){main.removeCallbacks(deadline);deadline=null;}
        ScreenAiCloudClient.Control current=operation;operation=null;
        if(current!=null)current.cancel();
        if(worker!=null){worker.interrupt();worker=null;}
    }
    private void forgetSession(){clearAuthentication();}
    private void error(String message){page("Cloud AI",message);button("Back to editor",false,this::edit);button("Cloud settings",false,this::settingsPage);}
    private void resultPage(String note){
        final ScreenAiCloudProtocol.Result r=response;
        if(r==null){menu();return;}
        page("Review AI result","AI can be wrong. Review before copying, saving, or inserting. Nothing is sent or posted. "+
                "Cloud request counts toward the shared free allowance. Token usage and pricing are not reported by the app."+(note.isEmpty()?"":" · "+note));
        if("text".equals(r.kind)){
            plain(r.text);
            button("Copy reviewed draft",true,()->copy(r.text));
            button("Save reviewed result",false,()->{
                page("Save AI result locally?","Only the reviewed answer is saved. No cloud backup or automatic storage.");
                plain(r.text);button("Save result",true,()->{
                    boolean saved=new ScreenAiLibrary(owner).save(r.text,"Screen AI · "+title(mode),false,true);
                    resultPage("");say(saved?"Saved to Read later.":"Could not save.");
                });button("Cancel",false,()->resultPage(""));
            });
            if(insertion!=null&&("reply".equals(mode)||"writer".equals(mode)||"grammar".equals(mode)||"translate".equals(mode)||"post".equals(mode)))
                button("Insert draft in verified field (never Send)",false,()->{
                    page("Confirm insertion","This replaces text only in the same independently verified field; no Send or publish action.");
                    plain(r.text);button("Insert text",true,()->{
                        if(!alive()||!ScreenAiCloudPolicy.safe(r.text))return;
                        boolean inserted=false;
                        try{inserted=insertion.insert(r.text);}catch(RuntimeException unavailable){}
                        if(inserted)dispose();else {resultPage("");say("Field is no longer verified. Copy the draft instead.");}
                    });
                    button("Cancel insertion",false,()->resultPage(""));
                });
            if("chat".equals(mode)){
                button("Continue chat",false,()->{selected="";prompt="";includeHistory=true;edit();});
                if(!history.isEmpty())button("Save conversation",false,this::saveConversation);
            }
        }else if("extract".equals(r.kind)){
            if(r.pairs.isEmpty())label("No structured items.",14,colors.sub);
            for(ScreenAiCloudProtocol.Pair p:r.pairs){
                label(p.first,13,colors.accent);plain(p.second);
                button("Copy value",false,()->copy(p.second));
            }
            button("Copy entire reviewed list",true,()->copy(r.plain()));
        }else if("flashcards".equals(r.kind)){
            if(r.pairs.isEmpty())label("No flashcards returned.",14,colors.sub);
            for(int i=0;i<r.pairs.size();i++){
                ScreenAiCloudProtocol.Pair p=r.pairs.get(i);
                label("Question "+(i+1),13,colors.accent);plain(p.first);
                TextView answer=label("Answer hidden",14,colors.sub);
                two("Reveal hint",()->answer.setText(ScreenAiCloudLibrary.hint(p.second)),"Reveal answer",()->answer.setText(p.second));
            }
            if(!r.pairs.isEmpty())button("Review and save set",true,()->{
                page("Save flashcards privately?","Reviewed cards are stored only on this phone. You may delete them at any time.");
                for(ScreenAiCloudProtocol.Pair p:r.pairs){label(p.first,14,colors.accent);plain(p.second);}
                button("Save "+r.pairs.size()+" flashcards",true,()->{
                    boolean saved=library.saveCards(r.pairs);resultPage("");say(saved?"Saved privately.":"Could not save; check card limit or content.");
                });
                button("Cancel save",false,()->resultPage(""));
            });
        }
        two("Back to editor",this::edit,"All actions",this::menu);
    }
    private void copy(String text){
        if(!ScreenAiCloudPolicy.safe(text)){say("Sensitive content cannot be copied.");return;}
        ScreenAiActivity.copy(owner,text,status);
    }
    private void templatePage(){
        page("Prompt library","Private reusable instructions only. Manage icon, order and content; export/import JSON by explicit copy and paste.");
        EditText search=field("Search prompts","",96,false,false);
        LinearLayout rows=new LinearLayout(owner);rows.setOrientation(LinearLayout.VERTICAL);Ui.place(owner,body,rows,5);
        Runnable render=()->{
            rows.removeAllViews();String q=search.getText().toString().toLowerCase(Locale.ROOT);
            for(ScreenAiCloudLibrary.Template t:library.templates()){
                if(!(t.name+" "+t.prompt).toLowerCase(Locale.ROOT).contains(q))continue;
                TextView use=Ui.action(owner,t.icon+" "+t.name,false,colors);
                use.setOnClickListener(v->{mode="custom";prompt=t.prompt;language="";edit();});
                Ui.place(owner,rows,use,5);
                LinearLayout controls=new LinearLayout(owner);
                for(String a:new String[]{"Edit","↑","↓","Delete"}){
                    TextView item=Ui.action(owner,a,false,colors);
                    item.setContentDescription(a+" "+t.name);
                    item.setOnClickListener(v->{
                        if(!alive())return;
                        if("Edit".equals(a)){editTemplate(t);return;}
                        if("Delete".equals(a)){confirmDeleteTemplate(t);return;}
                        if(library.moveTemplate(t.id,"↑".equals(a)?-1:1))renderPrompts(search,rows);
                    });
                    controls.addView(item,new LinearLayout.LayoutParams(0,-2,1));
                }
                Ui.place(owner,rows,controls,3);
            }
        };
        // Rebuild using the shared listing callback; explicitly preserve search query.
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){render.run();}
            public void afterTextChanged(Editable e){}
        });render.run();
        button("Starter actions",false,this::starterActions);
        button("New prompt",true,()->editTemplate(null));
        two("Export JSON",this::exportPage,"Import JSON",this::importPage);
        button("Back to actions",false,this::menu);
    }
    private void renderPrompts(EditText search,LinearLayout rows){
        // Trigger the same bounded filter/list renderer after changing order.
        search.setText(search.getText().toString());
    }
    private void starterActions(){
        page("Starter actions","Original, editable instructions. Tap an action to review its prompt or save it to your own prompt library.");
        String[][] recipes={
            {"Explain simply","Explain the content in plain language. Define unfamiliar terms and preserve the meaning."},
            {"Key takeaways","Give the most important points in a concise list, then one useful takeaway."},
            {"Action items","Extract tasks, deadlines and owners that are explicitly supported by the text."},
            {"Study guide","Create a short study outline, key terms and three practice questions."},
            {"Compare options","Identify the options, tradeoffs and missing evidence. Do not invent facts."},
            {"Check claims","List important claims and indicate which need independent verification. Do not claim to have searched the web."},
            {"Extract dates","Find dates and times and include their context. Mark any uncertain relative dates."},
            {"Explain an error","Describe the error in simple terms and suggest safe next steps."},
            {"Professional rewrite","Rewrite the selected text professionally without changing facts."},
            {"Shorten text","Remove repetition and preserve the important information."},
            {"Friendly reply","Draft a considerate reply grounded in the visible context. Do not send it."},
            {"Translate to English","Translate faithfully into English, preserving names and formatting."},
            {"Translate to Sepedi","Translate faithfully into Sepedi, preserving names and formatting."},
            {"Reading questions","Generate thoughtful questions a reader could ask about the content."},
            {"Summarize a document","Give a brief overview and list any decisions, requirements or deadlines."},
            {"Spot suspicious claims","Point out possible scam or misleading claims. Do not make definitive allegations without evidence."}
        };
        for(String[] recipe:recipes){
            label(recipe[0],14,colors.accent);
            two("Use",()->{mode="custom";prompt=recipe[1];language="";edit();},"Save action",()->{
                boolean saved=library.editTemplate(null,recipe[0],"✦",recipe[1]);say(saved?"Saved to your actions.":"Could not save.");
            });
        }
        button("Back to prompt library",false,this::templatePage);
    }
    private void confirmDeleteTemplate(ScreenAiCloudLibrary.Template t){
        page("Delete prompt?","Only this saved reusable instruction is removed.");
        plain(t.name);button("Delete",true,()->{library.deleteTemplate(t.id);templatePage();});
        button("Cancel",false,this::templatePage);
    }
    private void editTemplate(ScreenAiCloudLibrary.Template existing){
        page(existing==null?"New reusable prompt":"Edit reusable prompt","Avoid secrets or personal screen content in reusable templates.");
        EditText name=field("Name",existing==null?"":existing.name,96,false,false);
        EditText instructions=field("Prompt",existing==null?"":existing.prompt,ScreenAiCloudPolicy.PROMPT,true,false);
        String[] chosen={existing==null?"✦":existing.icon};
        TextView icon=label("Icon: "+chosen[0],15,colors.accent);
        for(int i=0;i<ScreenAiCloudLibrary.ICONS.size();i+=2){
            String a=ScreenAiCloudLibrary.ICONS.get(i),b=ScreenAiCloudLibrary.ICONS.get(i+1);
            two(a,()->{chosen[0]=a;icon.setText("Icon: "+a);},b,()->{chosen[0]=b;icon.setText("Icon: "+b);});
        }
        button("Save prompt",true,()->{
            if(library.editTemplate(existing==null?null:existing.id,name.getText().toString().trim(),
                    chosen[0],instructions.getText().toString().trim()))templatePage();
            else say("Could not save. Check name, instructions or prompt limit.");
        });
        button("Cancel",false,this::templatePage);
    }
    private void exportPage(){
        page("Export prompt JSON","Only your saved reusable instructions and icons are included. Copy this JSON and save it where you choose; no network request.");
        String exported=library.exportTemplates();
        if(exported!=null){plain(exported);button("Copy export JSON",true,()->copy(exported));}
        else say("Prompt export unavailable.");
        button("Back",false,this::templatePage);
    }
    private void importPage(){
        page("Import prompt JSON","Paste a previously exported JSON document. The validated import replaces only your prompt library, not apps or settings.");
        EditText field=field("Template JSON","",ScreenAiCloudLibrary.IMPORT_MAX,true,false);
        button("Review replacement",true,()->{
            String json=field.getText().toString();
            page("Replace current prompts?","Only local reusable prompts will be replaced if the complete JSON is valid. No cloud request.");
            plain(json);
            button("Replace prompts",true,()->{
                if(library.importTemplates(json))templatePage();else say("Invalid or oversized import. Existing prompts unchanged.");
            });
            button("Cancel import",false,this::templatePage);
        });
        button("Back",false,this::templatePage);
    }
    private void reviewCard(int index,boolean hint,boolean reveal){
        List<ScreenAiCloudProtocol.Pair> cards=library.cards();
        page("Review flashcards","Cards are local only. Hints reveal a small part of a saved answer.");
        if(cards.isEmpty()){label("No saved flashcards yet.",14,colors.sub);button("Back",false,this::menu);return;}
        int at=Math.max(0,Math.min(index,cards.size()-1));ScreenAiCloudProtocol.Pair card=cards.get(at);
        label("Card "+(at+1)+" / "+cards.size(),13,colors.accent);plain(card.first);
        if(reveal)plain(card.second);else if(hint)plain(ScreenAiCloudLibrary.hint(card.second));
        two("Hint",()->reviewCard(at,true,false),"Answer",()->reviewCard(at,false,true));
        two("Previous",()->reviewCard(Math.max(0,at-1),false,false),"Next",()->reviewCard(Math.min(cards.size()-1,at+1),false,false));
        button("Delete this card",false,()->{
            page("Delete flashcard?","Delete only this card from the local library.");plain(card.first);
            button("Delete",true,()->{library.deleteCard(card);reviewCard(at,false,false);});
            button("Cancel",false,()->reviewCard(at,false,false));
        });
        button("Back",false,this::menu);
    }
    private void dispose(){
        if(closed)return;closed=true;
        stop();stopNotice();history.clear();savedChatId=null;savedChatTitle=null;selected="";prompt="";language="";response=null;wipeEditors();
        body.removeAllViews();
        if(OPEN.get(owner)==this)OPEN.remove(owner);
        owner.getApplication().unregisterActivityLifecycleCallbacks(this);
        if(dialog.isShowing())dialog.dismiss();
    }
    // A dialog does not pause its owning Activity. Leaving the app, locking,
    // or destroying the owner revokes the in-memory operation immediately.
    // Only the expiring cloud authentication capability survives popup dismissal.
    public void onActivityPaused(Activity a){if(a==owner)dispose();}
    public void onActivityStopped(Activity a){if(a==owner)dispose();}
    public void onActivityDestroyed(Activity a){if(a==owner)dispose();}
    public void onActivityCreated(Activity a,Bundle b){}
    public void onActivityStarted(Activity a){}
    public void onActivityResumed(Activity a){}
    public void onActivitySaveInstanceState(Activity a,Bundle b){}
}
