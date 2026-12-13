package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.text.TextWatcher;
import android.text.Editable;
import com.rosan.dhizuku.api.Dhizuku;
import com.rosan.dhizuku.api.DhizukuRequestPermissionListener;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class DhizukuFreezerActivity extends Activity {
    private Ui.Palette p;
    private TextView status,connect,refresh;
    private ListView list;
    private EditText filter;
    private final ArrayList<Item> rows=new ArrayList<>(), visible=new ArrayList<>();
    private boolean busy, connected;
    private static final class Item{
        final String pkg,label; final boolean frozen;
        Item(String pkg,String label,boolean frozen){this.pkg=pkg;this.label=label;this.frozen=frozen;}
    }
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        p=new Ui.Palette(this);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);body.setBackgroundColor(p.bg);
        int pad=Ui.dp(this,16);
        body.setPadding(pad,pad,pad,pad);
        body.setFitsSystemWindows(true);
        body.setOnApplyWindowInsetsListener((view,insets)->{
            if(android.os.Build.VERSION.SDK_INT>=30){
                android.graphics.Insets safe=insets.getInsets(android.view.WindowInsets.Type.systemBars()
                        |android.view.WindowInsets.Type.displayCutout());
                body.setPadding(pad+safe.left,pad+safe.top,pad+safe.right,pad+safe.bottom);
            }
            return insets;
        });
        TextView back=Ui.action(this,"Back",false,p);back.setOnClickListener(v->finish());Ui.place(this,body,back,0);
        TextView heading=Ui.label(this,"Dhizuku freezer",27,p.text);heading.setAccessibilityHeading(true);
        Ui.place(this,body,heading,8);
        Ui.place(this,body,Ui.label(this,"Freeze or defrost user apps without root. This requires Dhizuku to already be the device owner. Defrost these apps here before removing Dhizuku.",14,p.sub),4);
        connect=Ui.action(this,"Connect Dhizuku",true,p);
        connect.setOnClickListener(v->connect());Ui.place(this,body,connect,8);
        refresh=Ui.action(this,"Refresh app list",false,p);
        refresh.setOnClickListener(v->load(true));Ui.place(this,body,refresh,5);
        status=Ui.label(this,"Checking Dhizuku…",14,p.sub);Ui.place(this,body,status,5);
        filter=new EditText(this);filter.setSingleLine(true);filter.setHint("Find a user app");
        filter.setTextColor(p.text);filter.setHintTextColor(p.sub);Ui.place(this,body,filter,5);
        filter.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int c,int f){}
            public void onTextChanged(CharSequence s,int a,int b,int c){render();}
            public void afterTextChanged(Editable e){}
        });
        list=new ListView(this);list.setDividerHeight(0);
        list.setOnItemClickListener((adapter,view,at,id)->{if(at<visible.size()&&!busy&&connected)pick(visible.get(at));});
        body.addView(list,new LinearLayout.LayoutParams(-1,0,1f));
        body.setFocusableInTouchMode(true);setContentView(body);body.requestFocus();
        load(false);
    }
    private void connect(){
        if(busy)return;
        new AlertDialog.Builder(this).setTitle("Connect to Dhizuku?")
                .setMessage("EdgeSwitch will request permission from the Dhizuku app and use only Android’s package access to freeze and defrost user apps you select. EdgeSwitch won’t change who owns this device.")
                .setNegativeButton("Cancel",null).setPositiveButton("Connect",(d,w)->{
                    setBusy(true);
                    new Thread(()->{
                        boolean available=DhizukuFreezer.initialize(this);
                        runOnUiThread(()->{
                            if(isFinishing()||isDestroyed())return;
                            if(!available){setBusy(false);status.setText("Dhizuku isn’t an active device owner on this phone.");return;}
                            try {
                                if(Dhizuku.isPermissionGranted()){grant();return;}
                                // The Dhizuku manager owns and displays the actual permission prompt.
                                Dhizuku.requestPermission(new DhizukuRequestPermissionListener(){
                                    @Override public void onRequestPermission(int result){
                                        runOnUiThread(()->{
                                            if(isDestroyed()||isFinishing())return;
                                            if(result==PackageManager.PERMISSION_GRANTED)grant();
                                            else{setBusy(false);status.setText("Dhizuku permission wasn’t granted.");}
                                        });
                                    }
                                });
                            }catch(RuntimeException failed){setBusy(false);status.setText("Couldn’t request Dhizuku permission.");}
                        });
                    },"EdgeSwitch Dhizuku connection").start();
                }).show();
    }
    private void grant(){
        new Thread(()->{
            boolean ok=DhizukuFreezer.enable(this);
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                setBusy(false);
                if(ok)load(true);else status.setText("Dhizuku didn’t grant package access.");
            });
        },"EdgeSwitch Dhizuku grant").start();
    }
    private void setBusy(boolean working){
        busy=working;connect.setEnabled(!working);refresh.setEnabled(!working);
    }
    private void load(boolean manual){
        if(busy)return;
        setBusy(true);
        new Thread(()->{
            boolean available=DhizukuFreezer.ready(this);
            ArrayList<Item> data=new ArrayList<>();
            if(available){
                PackageManager pm=getPackageManager();
                Set<String> saved=DhizukuFreezer.owned(this), protectedApps=FreezerSystemTargets.active(this);
                for(String pkg:saved)data.add(new Item(pkg,DhizukuFreezer.label(this,pkg),true));
                for(ApplicationInfo app:pm.getInstalledApplications(0)){
                    if(saved.contains(app.packageName)||!DhizukuFreezer.eligible(this,app,protectedApps)
                            ||AppLaunch.isDisabled(pm,app)||pm.getLaunchIntentForPackage(app.packageName)==null)continue;
                    data.add(new Item(app.packageName,String.valueOf(app.loadLabel(pm)),false));
                }
                data.sort(Comparator.<Item,Boolean>comparing(i->!i.frozen)
                        .thenComparing(i->i.label,String.CASE_INSENSITIVE_ORDER));
            }
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing())return;
                setBusy(false);connected=available;
                status.setText(available?"Dhizuku connected · "+data.size()+" user apps":"Connect Dhizuku to manage user apps.");
                rows.clear();rows.addAll(data);render();
            });
        },"EdgeSwitch Dhizuku listing").start();
    }
    private void render(){
        if(list==null)return;
        String query=filter.getText().toString().trim().toLowerCase(Locale.ROOT);
        visible.clear();
        ArrayList<String> labels=new ArrayList<>();
        for(Item i:rows){
            if(!i.pkg.toLowerCase(Locale.ROOT).contains(query)&&!i.label.toLowerCase(Locale.ROOT).contains(query))continue;
            visible.add(i);labels.add(i.label+(i.frozen?" · Frozen":"")+"\n"+i.pkg);
        }
        list.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,labels){
            @Override public android.view.View getView(int pos,android.view.View old,android.view.ViewGroup parent){
                TextView row=(TextView)super.getView(pos,old,parent);
                row.setTextColor(visible.get(pos).frozen?p.sub:p.text);
                row.setMinHeight(Ui.dp(DhizukuFreezerActivity.this,60));
                return row;
            }
        });
    }
    private void pick(Item item){
        AlertDialog.Builder d=new AlertDialog.Builder(this).setTitle(item.label)
                .setNegativeButton("Cancel",null);
        if(item.frozen)d.setItems(new String[]{"Defrost","Defrost and open"},(dialog,which)->act(item,false,which==1));
        else d.setMessage("Android will make this app unavailable until you defrost it. Its data won’t be erased.")
                .setPositiveButton("Freeze",(dialog,which)->act(item,true,false));
        d.show();
    }
    private void act(Item item,boolean freeze,boolean open){
        setBusy(true);
        new Thread(()->{
            boolean ok=DhizukuFreezer.change(this,item.pkg,item.label,freeze);
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing())return;
                setBusy(false);
                if(!ok){
                    status.setText("Couldn’t "+(freeze?"freeze":"defrost")+" this app. Check Dhizuku access.");
                    return;
                }
                if(open){
                    Intent launch=getPackageManager().getLaunchIntentForPackage(item.pkg);
                    try{if(launch!=null)startActivity(launch);}catch(RuntimeException unavailable){}
                }
                load(true);
            });
        },"EdgeSwitch Dhizuku app action").start();
    }
}
