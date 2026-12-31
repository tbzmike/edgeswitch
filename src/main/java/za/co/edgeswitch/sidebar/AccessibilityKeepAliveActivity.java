package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.*;
import java.util.*;

/** Searchable app/service catalog. Selecting a service is explicit and never grants Android access. */
public final class AccessibilityKeepAliveActivity extends Activity {
    private LinearLayout rows;private TextView summary;private EditText search;
    private Ui.Palette colors;private List<AccessibilityKeepAlive.Choice> choices=Collections.emptyList();
    private AccessibilityKeepAlive.Snapshot snapshot;private Set<String> bound=Collections.emptySet();
    private boolean loading;private int generation;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);colors=new Ui.Palette(this);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(colors.bg);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,20);body.setPadding(pad,pad,pad,pad);scroll.addView(body);setContentView(scroll);
        TextView heading=Ui.label(this,"Accessibility Keep Alive",24,colors.text);Ui.emphasize(heading);Ui.place(this,body,heading,8);
        Switch master=new Switch(this);master.setText("Accessibility Keep Alive");master.setTextColor(colors.text);
        master.setChecked(AccessibilityKeepAlive.enabled(this));Ui.place(this,body,master,8);
        master.setOnCheckedChangeListener((v,on)->{AccessibilityKeepAlive.master(this,on);render();});
        Ui.place(this,body,Ui.label(this,"Choose exact services you want EdgeSwitch to watch. Android must already have authorized them. Keep Alive does not exclude apps from Freezer. Existing independent Auto Freeze exceptions still apply; Copy diagnostics shows the last decision. A frozen app stays frozen. Only a verified loss caused by EdgeSwitch freezing may be restored; intentional or unclear disable, global accessibility off, or policy restrictions require you to resume in Android Settings.",14,colors.sub),8);
        TextView androidSettings=Ui.action(this,"Open Android Accessibility settings",false,colors);
        androidSettings.setOnClickListener(v->openSettings());Ui.place(this,body,androidSettings,6);
        TextView verify=Ui.action(this,"Refresh services and verify now",false,colors);
        verify.setOnClickListener(v->{AccessibilityKeepAlive.verify(this);load();});Ui.place(this,body,verify,6);
        TextView diagnostics=Ui.action(this,"Copy Keep Alive diagnostics",false,colors);
        diagnostics.setOnClickListener(v->{
            diagnostics.setEnabled(false);
            new Thread(()->{
                String text=AccessibilityKeepAlive.diagnostics(this);
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    diagnostics.setEnabled(true);
                    android.content.ClipboardManager manager=getSystemService(android.content.ClipboardManager.class);
                    if(manager==null)return;
                    manager.setPrimaryClip(android.content.ClipData.newPlainText("Accessibility Keep Alive diagnostics",text));
                    Toast.makeText(this,"Keep Alive diagnostics copied",Toast.LENGTH_SHORT).show();
                });
            },"EdgeSwitch selected service diagnostics").start();
        });Ui.place(this,body,diagnostics,6);
        summary=Ui.label(this,"Finding installed and Android-recognized accessibility services…",14,colors.sub);Ui.place(this,body,summary,8);
        search=new EditText(this);search.setHint("Search apps or services");search.setContentDescription("Search apps or services");
        search.setTextColor(colors.text);search.setHintTextColor(colors.sub);search.setSingleLine(true);Ui.place(this,body,search,6);
        rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);body.addView(rows,new LinearLayout.LayoutParams(-1,-2));
        search.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){render();}
            @Override public void afterTextChanged(Editable e){}
        });
        TextView back=Ui.action(this,"Back",false,colors);back.setOnClickListener(v->finish());Ui.place(this,body,back,8);
    }
    @Override protected void onResume(){super.onResume();AccessibilityKeepAlive.verify(this);load();}
    private void load(){
        final int token=++generation;loading=true;summary.setText("Finding installed and Android-recognized accessibility services…");
        new Thread(()->{
            List<AccessibilityKeepAlive.Choice> list=AccessibilityKeepAlive.catalogue(this);
            AccessibilityKeepAlive.Snapshot now=AccessibilityKeepAlive.snapshot(this);Set<String> live=AccessibilityKeepAlive.boundSnapshot(this);
            runOnUiThread(()->{if(token!=generation||isFinishing()||isDestroyed())return;choices=list;snapshot=now;bound=live;loading=false;render();});
        },"EdgeSwitch accessibility catalog").start();
    }
    private void render(){
        if(rows==null||loading)return;
        rows.removeAllViews();
        Map<String,AccessibilityKeepAlive.Selection> chosen=AccessibilityKeepAlive.selected(this);
        long armed=chosen.values().stream().filter(item->item.armed).count();
        summary.setText(choices.size()+" services / authorization entries · "+chosen.size()+" selected · "+armed+" armed · "+(AccessibilityKeepAlive.enabled(this)?"Keep Alive on":"Keep Alive off")
                +(armed<chosen.size()?"\nSelected but not armed: turn on the service in Android Accessibility, return, tap Resume once before freezing.":""));
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);String last=null;int found=0;
        for(AccessibilityKeepAlive.Choice item:choices){
            String hay=(item.packageLabel+" "+item.label+" "+item.component).toLowerCase(Locale.ROOT);
            boolean match=true;for(String term:q.split("\\s+"))if(!term.isEmpty()&&!hay.contains(term)){match=false;break;}
            if(!match)continue;found++;
            String pkg=AccessibilityKeepAlivePolicy.pkg(item.component);
            if(!pkg.equals(last)){
                last=pkg;TextView group=Ui.action(this,item.packageLabel+" · "+(item.frozen?"Frozen":"Installed"),false,colors);
                group.setOnClickListener(v->chooseApp(pkg,item.packageLabel));Ui.place(this,rows,group,12);
            }
            CheckBox check=new CheckBox(this);check.setText(item.label);check.setTextColor(colors.text);
            check.setChecked(chosen.containsKey(item.component));check.setEnabled(item.usable);
            check.setOnClickListener(v->{
                boolean add=check.isChecked();
                if(add){check.setChecked(false);confirm(item,()->{
                    if(AccessibilityKeepAlive.select(this,item,true)){
                        AccessibilityKeepAlive.Selection selection=AccessibilityKeepAlive.selected(this).get(item.component);
                        Toast.makeText(this,selection!=null&&selection.armed?"Selected and armed. Normal Freezer rules remain in effect.":"Selected, not armed. Authorize in Android Accessibility and tap Resume.",Toast.LENGTH_LONG).show();
                    }else Toast.makeText(this,"Service identity or declaration not verified. Refresh services.",Toast.LENGTH_LONG).show();
                    load();
                });}
                else {AccessibilityKeepAlive.select(this,item,false);load();}
            });
            Ui.place(this,rows,check,3);
            Ui.place(this,rows,Ui.label(this,item.component,12,colors.sub),2);
            Ui.place(this,rows,Ui.label(this,AccessibilityKeepAlive.status(this,item,snapshot,bound),13,colors.text),4);
            if(chosen.containsKey(item.component)&&!item.usable){
                TextView forget=Ui.action(this,"Forget "+item.label,false,colors);
                forget.setOnClickListener(v->{AccessibilityKeepAlive.forget(this,item.component);load();});
                Ui.place(this,rows,forget,4);
            }
            if(chosen.containsKey(item.component)&&item.usable){
                CheckBox restart=new CheckBox(this);restart.setText("Restart "+item.label+" once if disconnected after verified thaw");restart.setTextColor(colors.text);
                restart.setChecked(AccessibilityKeepAlive.restartOptIn(this,item.component));restart.setEnabled(chosen.get(item.component).armed||restart.isChecked());
                restart.setOnClickListener(v->{
                    if(!restart.isChecked()){AccessibilityKeepAlive.setRestartOptIn(this,item,false);load();return;}
                    restart.setChecked(false);
                    new AlertDialog.Builder(this).setTitle("Allow one selected-service restart?")
                        .setMessage("After a verified EdgeSwitch thaw and successful restoration, if Android still reports this exact service disconnected, EdgeSwitch may disable and re-enable only this service once. Android authorization and policy must still allow it, and another authorized service must stay connected. If interrupted or uncertain, manually authorize and Resume in Android Settings. Never restarts frozen apps or changes the global switch.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Allow",(d,w)->{AccessibilityKeepAlive.setRestartOptIn(this,item,true);load();}).show();
                });Ui.place(this,rows,restart,4);
                TextView resume=Ui.action(this,"Resume "+item.label,false,colors);
                resume.setOnClickListener(v->confirm(item,()->{
                    String failure=AccessibilityKeepAlive.resumeFailure(this,item);
                    if(failure!=null){
                        new AlertDialog.Builder(this).setTitle("Not armed yet").setMessage(failure)
                            .setNegativeButton("Close",null).setPositiveButton("Android Accessibility",(d,w)->openSettings()).show();
                    }else Toast.makeText(this,"Service armed. You can freeze the app normally.",Toast.LENGTH_LONG).show();
                    load();
                }));Ui.place(this,rows,resume,4);
            }
        }
        for(String missing:chosen.keySet()){
            if(choices.stream().anyMatch(x->x.component.equals(missing))||!missing.toLowerCase(Locale.ROOT).contains(q))continue;
            Ui.place(this,rows,Ui.label(this,missing+" · Missing or no longer declares an eligible service",13,colors.sub),7);
            TextView remove=Ui.action(this,"Forget missing service",false,colors);
            remove.setOnClickListener(v->{AccessibilityKeepAlive.forget(this,missing);load();});Ui.place(this,rows,remove,4);
        }
        if(found==0)Ui.place(this,rows,Ui.label(this,"No matching installed or Android-recognized accessibility services. Check Android Accessibility settings if a service is missing.",14,colors.sub),12);
    }
    private void confirm(AccessibilityKeepAlive.Choice item,Runnable accepted){
        new AlertDialog.Builder(this).setTitle("Allow Keep Alive for "+item.label+"?")
            .setMessage(item.component+"\n\nThis lets EdgeSwitch track and only restore this exact service after a verified EdgeSwitch freeze, if Android previously authorized it and policy still allows it. This does not grant accessibility access. You can deselect or turn off Keep Alive at any time.")
            .setNegativeButton("Cancel",(d,w)->render()).setPositiveButton("Allow",(d,w)->accepted.run()).show();
    }
    private void chooseApp(String pkg,String label){
        ArrayList<AccessibilityKeepAlive.Choice> list=new ArrayList<>();
        for(AccessibilityKeepAlive.Choice item:choices)if(pkg.equals(AccessibilityKeepAlivePolicy.pkg(item.component))&&item.usable)list.add(item);
        if(list.isEmpty())return;
        String[] labels=new String[list.size()];boolean[] checks=new boolean[list.size()];Map<String,AccessibilityKeepAlive.Selection> current=AccessibilityKeepAlive.selected(this);
        for(int i=0;i<list.size();i++){labels[i]=list.get(i).label+"\n"+list.get(i).component;checks[i]=current.containsKey(list.get(i).component);}
        new AlertDialog.Builder(this).setTitle("Select services in "+label)
            .setMultiChoiceItems(labels,checks,(d,i,on)->checks[i]=on)
            .setNegativeButton("Cancel",null).setPositiveButton("Review choices",(d,w)->{
                ArrayList<AccessibilityKeepAlive.Choice> add=new ArrayList<>(),remove=new ArrayList<>();
                for(int i=0;i<list.size();i++){AccessibilityKeepAlive.Choice item=list.get(i);boolean was=current.containsKey(item.component);if(checks[i]&&!was)add.add(item);else if(!checks[i]&&was)remove.add(item);}
                StringBuilder message=new StringBuilder("Only these newly selected exact services will be tracked; Android authorization is still required.\n");
                for(AccessibilityKeepAlive.Choice item:add)message.append("\n").append(item.component);
                new AlertDialog.Builder(this).setTitle("Confirm service choices").setMessage(message)
                        .setNegativeButton("Cancel",null).setPositiveButton("Confirm",(x,y)->{
                            for(AccessibilityKeepAlive.Choice item:remove)AccessibilityKeepAlive.select(this,item,false);
                            for(AccessibilityKeepAlive.Choice item:add)AccessibilityKeepAlive.select(this,item,true);
                            load();
                        }).show();
            }).show();
    }
    private void openSettings(){try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}catch(RuntimeException denied){Toast.makeText(this,"Android Accessibility settings unavailable.",Toast.LENGTH_SHORT).show();}}
}
