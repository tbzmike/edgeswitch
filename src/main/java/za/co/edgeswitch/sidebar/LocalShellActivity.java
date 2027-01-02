package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;
import org.json.JSONArray;

/** User-initiated local shell, never an exported execution endpoint or background automation. */
public final class LocalShellActivity extends Activity {
    private static final String BOOKMARKS="bookmarks", HISTORY="history";
    private static final int EXPORT=8751;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final LocalShellOutput output=new LocalShellOutput();
    private Ui.Palette colors;
    private EditText command,filter;
    private TextView status,connection,terminal,run,stop;
    private ScrollView scroll;
    private Session active;
    private String lastDrawn="",exportText;
    private boolean visible,disposed;
    private final Runnable refresh=new Runnable(){
        public void run(){
            if(disposed||!visible)return;
            draw();
            if(active!=null)main.postDelayed(this,250);
        }
    };
    private final Shizuku.OnBinderDeadListener death=()->main.post(()->{
        if(disposed)return;
        if(active!=null)cancel("Shizuku disconnected");
        connection();
    });
    private final Shizuku.OnBinderReceivedListener received=()->main.post(()->{if(!disposed)connection();});

    @Override protected void attachBaseContext(Context c){super.attachBaseContext(Ui.themedContext(c));}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        colors=new Ui.Palette(this);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setBackgroundColor(colors.bg);
        int pad=Ui.dp(this,12);body.setPadding(pad,pad,pad,pad);
        if(android.os.Build.VERSION.SDK_INT>=30)body.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            body.setPadding(pad+safe.left,pad+safe.top,pad+safe.right,pad+safe.bottom);return insets;
        });else body.setFitsSystemWindows(true);
        setContentView(body);
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                |android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        LinearLayout header=row(body);
        button(header,"‹ Back",false,this::finish);
        header.addView(Ui.label(this,"ADB Shell",24,colors.text),new LinearLayout.LayoutParams(0,-2,2));
        connection=Ui.label(this,"",13,colors.accent);Ui.place(this,body,connection,8);
        LinearLayout setup=row(body);
        button(setup,"Engine setup",false,()->EmbeddedEngineEntry.open(this));
        button(setup,"Refresh",false,this::connection);
        command=new EditText(this);
        command.setHint("Enter an Android shell command");
        command.setTextColor(colors.text);command.setHintTextColor(colors.sub);
        command.setTypeface(Typeface.MONOSPACE);command.setTextSize(14);
        command.setInputType(android.text.InputType.TYPE_CLASS_TEXT|
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        command.setMinLines(2);command.setMaxLines(4);
        command.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(LocalShellOutput.MAX_COMMAND)});
        Ui.place(this,body,command,5);
        LinearLayout commands=row(body);
        run=button(commands,"Run",true,this::runCommand);
        stop=button(commands,"Stop",false,()->cancel("Stopped by you"));
        button(commands,"Clear",false,()->{output.clear();draw();});
        LinearLayout catalog=row(body);
        button(catalog,"Examples",false,this::examples);
        button(catalog,"History",false,()->chooseSaved(HISTORY,"Command history"));
        button(catalog,"Bookmarks",false,()->chooseSaved(BOOKMARKS,"Saved commands"));
        LinearLayout tools=row(body);
        button(tools,"Logcat",false,this::logs);
        button(tools,"Save command",false,()->{
            String s=command.getText().toString().trim();
            if(LocalShellOutput.valid(s)){remember(BOOKMARKS,s);toast("Command bookmarked");}
        });
        button(tools,"Options",false,this::options);
        filter=new EditText(this);filter.setSingleLine(true);filter.setTextSize(14);
        filter.setHint("Find in output");filter.setTextColor(colors.text);filter.setHintTextColor(colors.sub);
        Ui.place(this,body,filter,3);
        filter.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){draw();}
            public void afterTextChanged(Editable e){}
        });
        status=Ui.label(this,"Ready · commands run only when you tap Run",12,colors.sub);
        Ui.place(this,body,status,5);
        scroll=new ScrollView(this);scroll.setFillViewport(true);
        terminal=new TextView(this);terminal.setTextSize(13);terminal.setTypeface(Typeface.MONOSPACE);
        terminal.setTextColor(colors.text);terminal.setTextIsSelectable(true);
        terminal.setPadding(pad,pad,pad,pad);terminal.setBackground(Ui.shape(this,colors.surface,12));
        scroll.addView(terminal,new ScrollView.LayoutParams(-1,-2));
        body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=row(body);
        button(actions,"Copy output",false,()->{
            ClipboardManager cb=getSystemService(ClipboardManager.class);
            cb.setPrimaryClip(ClipData.newPlainText("Shell output",output.snapshot()));toast("Output copied");
        });
        button(actions,"Export .txt",false,this::exportOutput);
        body.setFocusableInTouchMode(true);body.requestFocus();
        Shizuku.addBinderDeadListener(death);Shizuku.addBinderReceivedListener(received);
        connection();controls();
    }
    private LinearLayout row(LinearLayout parent){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        parent.addView(row,new LinearLayout.LayoutParams(-1,-2));return row;
    }
    private TextView button(LinearLayout row,String label,boolean accent,Runnable action){
        TextView view=Ui.action(this,label,accent,colors);view.setTextSize(12);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        lp.setMargins(0,Ui.dp(this,2),Ui.dp(this,3),Ui.dp(this,2));
        row.addView(view,lp);view.setOnClickListener(v->action.run());return view;
    }
    private void connection(){
        if(connection==null)return;
        try{
            if(!ShizukuEnable.available())connection.setText("Shizuku not connected · start the engine");
            else if(!ShizukuEnable.allowed())connection.setText("Shizuku connected · authorize EdgeSwitch in engine settings");
            else connection.setText((EmbeddedShizukuProvider.isEmbedded()?"Built-in Shizuku":"External Shizuku")
                    +" · UID "+Shizuku.getUid()+" · local device");
        }catch(RuntimeException e){connection.setText("Shizuku connection unavailable");}
        controls();
    }
    private void controls(){
        if(run==null)return;
        run.setEnabled(active==null);
        run.setAlpha(active==null?1f:.55f);
        stop.setEnabled(active!=null);stop.setAlpha(active!=null?1f:.55f);
    }
    private void runCommand(){
        if(active!=null||!visible)return;
        final String input=command.getText().toString();
        if(!LocalShellOutput.valid(input)){toast("Enter a local Android shell command");return;}
        if(!ShizukuEnable.allowed()){connection();toast("Connect and authorize Shizuku first");return;}
        final IBinder binder=Shizuku.getBinder();
        final String exact=LocalShellOutput.command(input);
        // Confirmation binds the actual command and current identity, never a pasted intent.
        new AlertDialog.Builder(this).setTitle("Run on this device?")
                .setMessage(exact+"\n\nRuns with the currently authorized Shizuku identity. Review commands before running them.")
                .setNegativeButton("Cancel",null).setPositiveButton("Run",(d,w)->{
                    if(!visible||active!=null||!ShizukuEnable.allowed()||binder!=Shizuku.getBinder()){
                        toast("Connection changed. Review and run again.");return;
                    }
                    if(prefs().getBoolean("keep_history",false))remember(HISTORY,input.trim());
                    command.clearFocus();
                    InputMethodManager imm=getSystemService(InputMethodManager.class);
                    if(imm!=null)imm.hideSoftInputFromWindow(command.getWindowToken(),0);
                    filter.setText("");
                    output.append("\n$ "+exact+"\n");
                    Session session=new Session(binder,exact);
                    active=session;status.setText("Running…");controls();draw();
                    new Thread(session,"EdgeSwitch local shell").start();
                    main.removeCallbacks(refresh);main.post(refresh);
                }).show();
    }
    private final class Session implements Runnable{
        final IBinder binder;final String command;
        final AtomicBoolean cancelled=new AtomicBoolean();
        volatile IRemoteProcess process;
        volatile ParcelFileDescriptor readFd;
        Session(IBinder binder,String command){this.binder=binder;this.command=command;}
        public void run(){
            String result="Shell failed";
            try{
                if(cancelled.get()||!ShizukuEnable.allowed()||binder!=Shizuku.getBinder())
                    throw new IllegalStateException("Shizuku disconnected");
                IShizukuService service=IShizukuService.Stub.asInterface(binder);
                process=service.newProcess(LocalShellOutput.argv(command),null,null);
                if(process==null)throw new IllegalStateException("Shizuku did not start a process");
                if(cancelled.get())return;
                // Noninteractive input: close stdin so commands never hang waiting for input.
                ParcelFileDescriptor stdin=process.getOutputStream();
                if(stdin!=null)stdin.close();
                readFd=process.getInputStream();
                if(readFd==null)throw new IllegalStateException("No terminal output stream");
                try(InputStreamReader in=new InputStreamReader(new ParcelFileDescriptor.AutoCloseInputStream(readFd),StandardCharsets.UTF_8)){
                    char[] block=new char[4096];int n;
                    while(!cancelled.get()&&(n=in.read(block))!=-1){
                        if(!cancelled.get())output.append(new String(block,0,n));
                    }
                }
                if(!cancelled.get()){
                    if(process.waitForTimeout(5000,"MILLISECONDS"))result="Exit code "+process.exitValue();
                    else result="Process did not exit after closing output";
                }
            }catch(Exception ex){
                if(!cancelled.get())result="Shell unavailable · "+ex.getClass().getSimpleName();
            }finally{
                cleanup();
                final String message=result;
                main.post(()->{
                    if(active!=this||disposed)return;
                    active=null;
                    if(!cancelled.get())output.append("\n["+message+"]\n");
                    status.setText(cancelled.get()?"Stopped":message);
                    if(!disposed){controls();draw();}
                });
            }
        }
        void cleanup(){
            IRemoteProcess remote=process;
            if(remote!=null)try{remote.destroy();}catch(Exception ignored){}
            ParcelFileDescriptor p=readFd;if(p!=null)try{p.close();}catch(Exception ignored){}
        }
        void stop(){
            cancelled.set(true);
            new Thread(this::cleanup,"Stop local shell").start();
        }
    }
    private void cancel(String reason){
        Session s=active;if(s==null)return;
        s.stop();status.setText(reason+" · stopping…");
    }
    private void draw(){
        if(terminal==null||filter==null)return;
        String next=LocalShellOutput.filter(output.snapshot(),filter.getText().toString());
        if(!lastDrawn.equals(next)){
            boolean atEnd=scroll.getScrollY()+scroll.getHeight()>=terminal.getHeight()-Ui.dp(this,32);
            terminal.setText(next);lastDrawn=next;
            if(atEnd&&filter.length()==0)scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
        }
    }
    private android.content.SharedPreferences prefs(){return getSharedPreferences("local_shell",MODE_PRIVATE);}
    private ArrayList<String> saved(String key){
        ArrayList<String> list=new ArrayList<>();
        try{
            JSONArray arr=new JSONArray(prefs().getString(key,"[]"));
            for(int i=0;i<arr.length()&&i<60;i++)list.add(arr.getString(i));
        }catch(Exception ignored){}
        return list;
    }
    private void remember(String key,String value){
        ArrayList<String> list=saved(key);list.remove(value);list.add(0,value);
        while(list.size()>60)list.remove(list.size()-1);
        prefs().edit().putString(key,new JSONArray(list).toString()).apply();
    }
    private void chooseSaved(String key,String title){
        ArrayList<String> items=saved(key);
        new AlertDialog.Builder(this).setTitle(title)
                .setItems(items.toArray(new String[0]),(d,i)->{command.setText(items.get(i));command.setSelection(command.length());})
                .setNeutralButton("Clear all",(d,w)->new AlertDialog.Builder(this).setTitle("Clear "+title.toLowerCase()+"?")
                        .setNegativeButton("Cancel",null).setPositiveButton("Clear",(a,b)->prefs().edit().remove(key).apply()).show())
                .setNegativeButton("Close",null).show();
    }
    private void examples(){
        String[] labels={"Shell identity","Android version","Device model","Battery","Storage usage","Memory","Packages","Running processes","CPU snapshot","Network status"};
        String[] values={"id","getprop ro.build.version.release","getprop ro.product.model","dumpsys battery","df -h","free -m","pm list packages","ps -A","top -b -n 1","ip addr"};
        new AlertDialog.Builder(this).setTitle("Command examples").setItems(labels,(d,i)->command.setText(values[i])).setNegativeButton("Cancel",null).show();
    }
    private void logs(){
        String[] labels={"Recent system log","Warnings and errors","Live system log","Live warnings and errors"};
        String[] values={"logcat -d -t 300","logcat -d -t 300 '*:W'","logcat","logcat '*:W'"};
        new AlertDialog.Builder(this).setTitle("Logcat · local device").setItems(labels,(d,i)->command.setText(values[i])).setNegativeButton("Close",null).show();
    }
    private void options(){
        boolean keep=prefs().getBoolean("keep_history",false);
        new AlertDialog.Builder(this).setTitle("Shell options")
                .setMultiChoiceItems(new String[]{"Save command history on this phone (commands can contain secrets)"},new boolean[]{keep},
                        (d,i,on)->{android.content.SharedPreferences.Editor e=prefs().edit().putBoolean("keep_history",on);if(!on)e.remove(HISTORY);e.apply();})
                .setPositiveButton("Done",null).show();
    }
    private void exportOutput(){
        if(active!=null){toast("Stop the current command before exporting");return;}
        exportText=output.snapshot();
        Intent file=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain").putExtra(Intent.EXTRA_TITLE,"EdgeSwitch-shell.txt");
        try{startActivityForResult(file,EXPORT);}catch(RuntimeException ex){exportText=null;toast("File picker unavailable");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=EXPORT)return;
        String content=exportText;exportText=null;
        if(result!=RESULT_OK||data==null||data.getData()==null||content==null)return;
        try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
            if(out==null)throw new java.io.IOException();
            out.write(content.getBytes(StandardCharsets.UTF_8));toast("Output saved");
        }catch(Exception ex){toast("Could not save output");}
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override protected void onStart(){super.onStart();visible=true;connection();main.post(refresh);}
    @Override protected void onStop(){visible=false;main.removeCallbacks(refresh);cancel("Shell closed");super.onStop();}
    @Override protected void onDestroy(){
        disposed=true;main.removeCallbacks(refresh);if(active!=null)active.stop();
        Shizuku.removeBinderDeadListener(death);Shizuku.removeBinderReceivedListener(received);
        super.onDestroy();
    }
}
