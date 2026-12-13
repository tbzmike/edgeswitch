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
    private boolean opening;
    private static final class Item{
        final String title;final ComponentName component;
        Item(String title,ComponentName component){this.title=title;this.component=component;}
    }
    static Intent intent(Context context,ComponentName target,boolean test){
        return new Intent(context,PopupLaunchActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("popup_target",target).putExtra("popup_test",test);
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        Ui.Palette p=new Ui.Palette(this);
        LinearLayout screen=new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);screen.setBackgroundColor(p.bg);screen.setFitsSystemWindows(true);
        int pad=Ui.dp(this,16);screen.setPadding(pad,pad,pad,pad);
        TextView close=Ui.action(this,"Back",false,p);
        close.setOnClickListener(v->finish());Ui.place(this,screen,close,0);
        TextView header=Ui.label(this,"Native pop-up",25,p.text);Ui.place(this,screen,header,10);
        status=Ui.label(this,"Checking access…",15,p.sub);Ui.place(this,screen,status,6);
        setContentView(screen);
        if(!WindowControls.canCheckSplit()){
            status.setText("Set up and start Shizuku before trying a native pop-up.");
            return;
        }
        ComponentName requested=getIntent().getParcelableExtra("popup_target");
        boolean test=getIntent().getBooleanExtra("popup_test",false);
        if(requested!=null&&!test){open(requested,false);return;}
        if(!test){finish();return;}
        status.setText("Choose an app to check. If your phone declines the window request, it may open fullscreen. EdgeSwitch will report that as a failure.");
        filter=new EditText(this);filter.setSingleLine(true);filter.setHint("Find an app to test");
        filter.setTextColor(p.text);filter.setHintTextColor(p.sub);Ui.place(this,screen,filter,8);
        list=new ListView(this);screen.addView(list,new LinearLayout.LayoutParams(-1,0,1f));
        list.setOnItemClickListener((a,row,at,id)->{
            if(at<visible.size()){
                Item chosen=visible.get(at);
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
        for(Item row:items)if(row.title.toLowerCase(Locale.ROOT).contains(text)
                ||row.component.getPackageName().toLowerCase(Locale.ROOT).contains(text)){
            visible.add(row);labels.add(row.title);
        }
        list.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,labels));
    }
    private void open(ComponentName target,boolean test){
        if(opening||!SavedAppPairs.activeLauncher(this,target)){
            status.setText("This app no longer has an enabled launcher screen.");return;
        }
        opening=true;
        status.setText("Asking Android to open a pop-up…");
        new Thread(()->{
            int result=PlatformSplitPair.UNAVAILABLE;
            try(ShizukuRecents access=new ShizukuRecents(this,"popup")){
                result=access.openPopup(target,2700);
            }catch(InterruptedException cancelled){Thread.currentThread().interrupt();}
            final int checked=result;
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                opening=false;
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
