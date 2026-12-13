package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;

/** One-shot native pop-up request, or a deliberate compatibility test selected in Settings. */
public final class PopupLaunchActivity extends Activity {
    private final ArrayList<Item> items=new ArrayList<>(),visible=new ArrayList<>();
    private EditText filter;
    private ListView list;
    private TextView status;
    private boolean opening,split;
    private Item first;
    private boolean bridge;
    private TextView yes,no;
    private static final class Item{
        final String title;final ComponentName component;
        Item(String title,ComponentName component){this.title=title;this.component=component;}
    }
    static Intent intent(Context context,ComponentName target,boolean test){
        return new Intent(context,PopupLaunchActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("popup_target",target).putExtra("popup_test",test);
    }
    static Intent splitTest(Context c){return intent(c,null,true).putExtra("split_test",true);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        split=getIntent().getBooleanExtra("split_test",false);
        Ui.Palette p=new Ui.Palette(this);
        LinearLayout screen=new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);screen.setBackgroundColor(p.bg);screen.setFitsSystemWindows(true);
        int pad=Ui.dp(this,16);screen.setPadding(pad,pad,pad,pad);
        TextView close=Ui.action(this,"Back",false,p);
        close.setOnClickListener(v->finish());Ui.place(this,screen,close,0);
        TextView header=Ui.label(this,split?"Test split screen":"Native pop-up",25,p.text);Ui.place(this,screen,header,10);
        status=Ui.label(this,"Checking access…",15,p.sub);Ui.place(this,screen,status,6);
        setContentView(screen);
        bridge=split&&!WindowControls.canCheckSplit()&&WindowControls.pixelReady(this);
        if(!WindowControls.canCheckSplit()&&!bridge){
            status.setText(split?"Start Shizuku or connect Pixel Swipe Bridge first.":"Set up and start Shizuku before trying a native pop-up.");
            return;
        }
        ComponentName requested=getIntent().getParcelableExtra("popup_target");
        boolean test=getIntent().getBooleanExtra("popup_test",false);
        if(requested!=null&&!test){open(requested,false);return;}
        if(!test){finish();return;}
        status.setText(split?"Choose the first of two apps.":"Choose an app to check. If your phone declines the window request, it may open fullscreen. EdgeSwitch will report that as a failure.");
        if(bridge){
            yes=Ui.action(this,"Yes, both apps opened side by side",true,p);
            no=Ui.action(this,"No, try another pair",false,p);
            yes.setVisibility(android.view.View.GONE);no.setVisibility(android.view.View.GONE);
            yes.setOnClickListener(v->{
                WindowControls.confirmPixelSplit(this);
                Ui.prefs(this).edit().putLong(WindowControls.LAST_SCAN,System.currentTimeMillis()).apply();
                finish();
            });
            no.setOnClickListener(v->{
                first=null;opening=false;
                yes.setVisibility(android.view.View.GONE);no.setVisibility(android.view.View.GONE);
                list.setEnabled(true);status.setText("Choose the first of two apps.");refresh();
            });
            Ui.place(this,screen,yes,5);Ui.place(this,screen,no,5);
        }
        filter=new EditText(this);filter.setSingleLine(true);filter.setHint("Find an app to test");
        filter.setTextColor(p.text);filter.setHintTextColor(p.sub);Ui.place(this,screen,filter,8);
        list=new ListView(this);screen.addView(list,new LinearLayout.LayoutParams(-1,0,1f));
        list.setOnItemClickListener((a,row,at,id)->{
            if(at<visible.size()){
                Item chosen=visible.get(at);
                if(split){
                    if(first==null){
                        first=chosen;status.setText("First: "+chosen.title+" · choose the second app");
                        filter.setText("");refresh();return;
                    }
                    new android.app.AlertDialog.Builder(this).setTitle("Try split screen?")
                            .setMessage("Open "+first.title+" and "+chosen.title+" side by side.")
                            .setNegativeButton("Cancel",null).setPositiveButton("Test",(d,w)->open(chosen.component,true)).show();
                    return;
                }
                new android.app.AlertDialog.Builder(this).setTitle("Try a native pop-up?")
                        .setMessage("Try opening "+chosen.title+" in your phone’s floating window.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Test",(d,w)->open(chosen.component,true)).show();
            }
        });
        filter.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){refresh();}
            public void afterTextChanged(android.text.Editable e){}
        });
        screen.setFocusableInTouchMode(true);screen.requestFocus();
        new Thread(()->{
            ArrayList<Item> found=new ArrayList<>();
            HashSet<String> seen=new HashSet<>();
            Intent query=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            try{
                for(ResolveInfo info:getPackageManager().queryIntentActivities(query,0)){
                    if(info.activityInfo==null)continue;
                    String pkg=info.activityInfo.packageName;
                    ComponentName c=new ComponentName(pkg,info.activityInfo.name);
                    if(!seen.add(pkg)||!SavedAppPairs.activeLauncher(this,c))continue;
                    found.add(new Item(info.loadLabel(getPackageManager()).toString(),c));
                }
            }catch(RuntimeException ignored){}
            found.sort(java.util.Comparator.comparing(x->x.title,String.CASE_INSENSITIVE_ORDER));
            runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){items.addAll(found);refresh();}});
        },"EdgeSwitch native popup list").start();
    }
    private void refresh(){
        if(list==null)return;
        String text=filter.getText().toString().trim().toLowerCase(Locale.ROOT);
        ArrayList<String> labels=new ArrayList<>(); visible.clear();
        for(Item row:items)if((!split||first==null||!first.component.getPackageName().equals(row.component.getPackageName()))
                &&(row.title.toLowerCase(Locale.ROOT).contains(text)
                ||row.component.getPackageName().toLowerCase(Locale.ROOT).contains(text))){
            visible.add(row);labels.add(row.title);
        }
        list.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,labels));
    }
    private void open(ComponentName target,boolean test){
        if(opening||!SavedAppPairs.activeLauncher(this,target)){
            status.setText("This app no longer has an enabled launcher screen.");return;
        }
        opening=true;
        final ComponentName top=first==null?null:first.component;
        status.setText(split?"Checking the actual split layout…":"Asking Android to open a pop-up…");
        if(bridge){
            NativeSplitRequest.send(this,new android.os.Handler(android.os.Looper.getMainLooper()),top,target,result->{
                if(isDestroyed()||isFinishing())return;
                opening=false;
                if(result==RESULT_OK){
                    list.setEnabled(false);
                    status.setText("Did both apps open side by side? Confirm only if you saw both windows.");
                    yes.setVisibility(android.view.View.VISIBLE);no.setVisibility(android.view.View.VISIBLE);
                }else{
                    first=null;
                    status.setText("Pixel Swipe Bridge did not open this pair. Choose two apps to try again.");
                    refresh();
                }
            });
            return;
        }
        new Thread(()->{
            int result=PlatformSplitPair.UNAVAILABLE;
            try(ShizukuRecents access=new ShizukuRecents(this,"popup")){
                result=split?access.openSplit(top,target,3500):access.openPopup(target,2700);
            }catch(InterruptedException cancelled){Thread.currentThread().interrupt();}
            final int checked=result;
            if(split)WindowControls.saveSplitTest(this,checked==PlatformSplitPair.OPEN);
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                opening=false;
                if(split){
                    boolean success=checked==PlatformSplitPair.OPEN;
                    first=null;
                    if(success){
                        Toast.makeText(this,"Verified: both apps opened side by side.",Toast.LENGTH_LONG).show();
                        finish();
                    }else{
                        status.setText("That pair was not verified. Try a different pair.");
                        Toast.makeText(this,"Split screen not verified.",Toast.LENGTH_LONG).show();
                        refresh();
                    }
                    return;
                }
                WindowControls.recordPopup(this,target,checked);
                if(checked==PlatformSplitPair.OPEN){
                    AppLaunch.remember(this,target);
                    if(test)Toast.makeText(this,"Verified: Android opened a native pop-up.",Toast.LENGTH_LONG).show();
                    finish();
                }else{
                    String detail=checked==PlatformSplitPair.FAILED
                            ?"Android didn’t open a pop-up for this app. A fullscreen launch doesn’t count."
                            :"This phone didn’t accept the native pop-up request through Shizuku.";
                    status.setText(detail);Toast.makeText(this,detail,Toast.LENGTH_LONG).show();
                    if(!test)finish();
                }
            });
        },"EdgeSwitch verify native popup").start();
    }
}
