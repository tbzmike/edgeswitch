package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/** Explicit, foreground-only expansion beyond verified content handlers.
 * Never send the selected URL or share payload to an unverified launcher. */
final class ChooserOtherApps {
    private static final int PAGE=24;
    private static final class Item {
        final ComponentName component;final String label,key;final boolean frozen;
        Item(ComponentName c,String name,boolean freeze){component=c;label=name;frozen=freeze;key=PickerAppFilter.key(name+" "+c.getPackageName());}
    }
    private final Activity owner;
    private final Ui.Palette colors;
    private final ChooserWindows windows;
    private final Set<String> known;
    private final LinearLayout section,results;
    private final TextView toggle,status,more;
    private final EditText search;
    private List<Item> catalogue;
    private Thread worker;
    private boolean expanded;
    private int limit=PAGE;
    ChooserOtherApps(Activity owner,LinearLayout parent,Ui.Palette colors,ChooserWindows windows,Set<String> matched){
        this.owner=owner;this.colors=colors;this.windows=windows;known=new HashSet<>(matched);
        toggle=Ui.action(owner,"Search other installed apps",false,colors);
        Ui.place(owner,parent,toggle,7);
        section=new LinearLayout(owner);section.setOrientation(LinearLayout.VERTICAL);section.setVisibility(View.GONE);
        Ui.place(owner,parent,section,4);
        status=Ui.label(owner,"No verified handler for this link. These apps open separately without receiving the link.",13,colors.sub);
        Ui.place(owner,section,status,5);
        search=new EditText(owner);search.setSingleLine();search.setHint("Search installed apps by name or package");search.setContentDescription("Search other installed apps by name or package");
        search.setTextColor(colors.text);search.setHintTextColor(colors.sub);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        search.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});
        Ui.place(owner,section,search,5);
        results=new LinearLayout(owner);results.setOrientation(LinearLayout.VERTICAL);section.addView(results);
        more=Ui.action(owner,"Show more apps",false,colors);Ui.place(owner,section,more,4);
        more.setVisibility(View.GONE);
        more.setOnClickListener(v->{limit+=PAGE;render();});
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){limit=PAGE;render();}
            public void afterTextChanged(Editable e){}
        });
        section.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){}
            public void onViewDetachedFromWindow(View v){if(worker!=null)worker.interrupt();worker=null;windows.forgetRows(results);}
        });
        toggle.setOnClickListener(v->{
            expanded=!expanded;section.setVisibility(expanded?View.VISIBLE:View.GONE);
            toggle.setText(expanded?"Hide other installed apps":"Search other installed apps");
            if(expanded){if(catalogue==null)load();else render();}
        });
    }
    private void load(){
        if(worker!=null)return;
        status.setText("Finding other installed apps…");
        Thread task=new Thread(()->{
            LinkedHashMap<String,Item> byPkg=new LinkedHashMap<>();
            PackageManager pm=owner.getPackageManager();
            try{
                Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for(ResolveInfo r:pm.queryIntentActivities(launcher,AppLaunch.MATCH_INACTIVE)){
                    if(Thread.currentThread().isInterrupted())return;
                    ActivityInfo a=r.activityInfo;
                    if(a==null||a.applicationInfo==null||a.packageName==null||known.contains(a.packageName)
                            ||owner.getPackageName().equals(a.packageName)||byPkg.containsKey(a.packageName))continue;
                    ComponentName c=new ComponentName(a.packageName,a.name);
                    if(!SavedAppPairs.selectableLauncher(owner,c))continue;
                    CharSequence raw=r.loadLabel(pm);
                    String name=raw==null?a.packageName:raw.toString().replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]"," ").trim();
                    if(name.isEmpty())name=a.packageName;
                    if(name.length()>120)name=name.substring(0,120);
                    boolean frozen=AppLaunch.isDisabled(pm,a.applicationInfo)||DhizukuFreezer.owns(owner,a.packageName);
                    byPkg.put(a.packageName,new Item(c,name,frozen));
                }
            }catch(RuntimeException denied){}
            ArrayList<Item> found=new ArrayList<>(byPkg.values());
            found.sort(Comparator.comparing((Item item)->item.label,String.CASE_INSENSITIVE_ORDER).thenComparing(item->item.component.getPackageName()));
            Thread current=Thread.currentThread();
            owner.runOnUiThread(()->{if(worker!=current||!section.isAttachedToWindow()||owner.isFinishing()||owner.isDestroyed())return;
                worker=null;catalogue=found;render();});
        },"EdgeSwitch other app search");worker=task;task.start();
    }
    private void render(){
        if(catalogue==null||!expanded)return;
        windows.forgetRows(results);results.removeAllViews();
        String[] terms=PickerAppFilter.terms(search.getText().toString());
        int count=0;
        for(Item item:catalogue){
            if(!PickerAppFilter.matches(item.key,terms))continue;
            if(count++>=limit)continue;
            View row=PickerViews.appRow(owner,colors,item.component,item.label,"Open app only · link not sent",item.frozen,
                    ()->confirm(item,ChooserWindows.NORMAL));
            row=windows.row(row,colors,item.component,item.label,true,mode->confirm(item,mode));
            Ui.place(owner,results,row,5);
        }
        status.setText(count==0?"No other installed apps match.":"Other apps ("+count+"). No verified link handler; the link will not be sent.");
        more.setVisibility(count>limit?View.VISIBLE:View.GONE);
    }
    private void confirm(Item item,int mode){
        new android.app.AlertDialog.Builder(owner).setTitle("Open "+item.label+" only?")
                .setMessage("This app is not a verified handler for the selected link. EdgeSwitch will open the app itself"+(item.frozen?" (enable it first)":"")+", without sending the link or changing its default.")
                .setNegativeButton("Cancel",null).setPositiveButton("Open app only",(d,w)->windows.openAppOnly(item.component,mode,owner::finish)).show();
    }
}
