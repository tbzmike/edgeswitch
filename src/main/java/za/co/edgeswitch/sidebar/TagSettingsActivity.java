package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.net.Uri;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Tag management belongs to EdgeSwitch Settings, not the sidebar result gesture. */
public final class TagSettingsActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r -> new Thread(r,"EdgeSwitch tag settings"));
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final List<SidebarService.Entry> shown=new ArrayList<>();
    private Tags tags;
    private SidebarService.Catalog catalog;
    private Ui.Palette palette;
    private EditText filter;
    private TextView empty, refresh;
    private ListView list;
    private CancellationSignal cancel;
    private boolean destroyed,sharing;
    private List<ContactSearch.Result> contacts=Collections.emptyList();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        tags=new Tags(this);
        palette=new Ui.Palette(this);
        LinearLayout layout=new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setBackgroundColor(palette.bg);
        int pad=Ui.dp(this,16);
        layout.setPadding(pad,pad,pad,pad);
        if(android.os.Build.VERSION.SDK_INT>=30) layout.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets sides=insets.getInsets(android.view.WindowInsets.Type.systemBars()
                    |android.view.WindowInsets.Type.displayCutout()|android.view.WindowInsets.Type.ime());
            layout.setPadding(pad+sides.left,pad+sides.top,pad+sides.right,pad+sides.bottom);
            return insets;
        });
        else layout.setFitsSystemWindows(true);
        TextView back=Ui.action(this,"Back to EdgeSwitch settings",false,palette);
        back.setOnClickListener(v->finish());
        Ui.place(this,layout,back,0);
        TextView title=Ui.label(this,"Manage tags",25,palette.text);
        title.setAccessibilityHeading(true);
        Ui.place(this,layout,title,12);
        Ui.place(this,layout,Ui.label(this,"Hold an item here to manage its tags and app options.",14,palette.sub),4);
        refresh=Ui.action(this,"Refresh data",true,palette);
        refresh.setOnClickListener(v->refreshData());
        Ui.place(this,layout,refresh,7);
        filter=new EditText(this);
        filter.setSingleLine(true);
        filter.setHint("Find an item by name or package");
        filter.setTextColor(palette.text);
        filter.setHintTextColor(palette.sub);
        filter.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        Ui.place(this,layout,filter,6);
        empty=Ui.label(this,"Tap Refresh data to load searchable items.",14,palette.sub);
        Ui.place(this,layout,empty,8);
        list=new ListView(this);
        list.setAdapter(new Rows());
        list.setOnItemLongClickListener((parent,row,index,id)->{ menu(shown.get(index)); return true; });
        list.setOnItemClickListener((parent,row,index,id)->menu(shown.get(index)));
        layout.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        layout.setFocusableInTouchMode(true);
        setContentView(layout);
        SettingsFinder.reveal(this,layout);
        layout.requestFocus();
        filter.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){ queueFilter(); }
            @Override public void afterTextChanged(Editable e){}
        });
        queueFilter();
    }

    @Override protected void onResume() {
        super.onResume();
        queueFilter();
    }

    @Override protected void onStop() {
        if(cancel!=null) {cancel.cancel();cancel=null;}
        if(refresh!=null) {refresh.setEnabled(true);refresh.setText("Refresh data");}
        super.onStop();
    }

    private String query(){return SearchRank.key(filter.getText().toString());}
    private void queueFilter() {
        ManualData.Snapshot snapshot=ManualData.current;
        catalog=snapshot.catalog;
        String key=query();
        contacts=key.length()>=2&&ContactSearch.allowed(this)?
                snapshot.contacts.find(key,Tags.matchingContacts(key,tags.snapshot())):Collections.emptyList();
        render();
    }

    private void refreshData() {
        if(cancel!=null||!ManualData.interactive(this)) return;
        final CancellationSignal signal=new CancellationSignal();
        cancel=signal;
        final int revision=ManualData.reserve();
        refresh.setEnabled(false);
        refresh.setText("Refreshing…");
        worker.execute(()->{
            ManualData.Snapshot loaded=null;
            try {loaded=ManualData.collect(getApplicationContext(),true,signal);}
            catch(android.os.OperationCanceledException ignored) {return;}
            catch(RuntimeException ex) {android.util.Log.i("EdgeSwitch","Tag refresh did not finish");}
            final ManualData.Snapshot result=loaded;
            ui.post(()->{
                if(destroyed||cancel!=signal||signal.isCanceled()||!ManualData.interactive(this)) return;
                cancel=null;
                refresh.setEnabled(true);
                refresh.setText("Refresh data");
                if(result==null) Toast.makeText(this,"Could not refresh. Please try again.",Toast.LENGTH_SHORT).show();
                else ManualData.commit(this,revision,result,true);
                queueFilter();
            });
        });
    }

    private void render() {
        String key=query();
        shown.clear();
        if(catalog!=null) {
            List<List<SidebarService.Entry>> buckets=new ArrayList<>();
            for(int i=0;i<SearchRank.RANK_COUNT;i++) buckets.add(new ArrayList<>());
            java.util.Map<String,List<String>> snapshot=tags.snapshot();
            for(SidebarService.Entry item:catalog.items) {
                int ordinary=ordinaryRank(item,key);
                int rank=Math.min(ordinary,TagRules.rank(key,snapshot.getOrDefault(item.key,Collections.emptyList())));
                if(rank!=SearchRank.NO_MATCH) buckets.get(rank).add(item);
            }
            if(ContactSearch.allowed(this)) for(ContactSearch.Result contact:contacts)
                buckets.get(contact.rank).add(new SidebarService.Entry(contact.action));
            for(List<SidebarService.Entry> bucket:buckets) shown.addAll(bucket);
        }
        empty.setVisibility(shown.isEmpty()?View.VISIBLE:View.GONE);
        empty.setText(catalog==null?(cancel==null?"Tap Refresh data to load searchable items.":"Refreshing…"):"No matching items.");
        ((Rows)list.getAdapter()).notifyDataSetChanged();
    }

    static int ordinaryRank(SidebarService.Entry item,String key) {
        if(key.isEmpty()) return 0;
        if(key.startsWith("tag ")) return SearchRank.NO_MATCH;
        int rank=item.match(key,item.appPage!=null?SettingsSearch.appTarget(key,item.appPage):"");
        String pkg=packageFor(item);
        // The normal app ranking already matches package fragments for launcher rows.
        // For actions/Settings, match an exact package without flooding short name queries.
        return pkg!=null && key.equals(SearchRank.key(pkg)) ? Math.min(rank,5) : rank;
    }

    private void menu(SidebarService.Entry item) {
        List<String> actions=new ArrayList<>(Arrays.asList("Add tag","Auto-tag by context"));
        if(!tags.get(item.key).isEmpty()) actions.add("Remove tag");
        String pkg=packageFor(item);
        if(pkg!=null) {
            actions.add("App info");
            actions.add("Share APK");
        }
        new AlertDialog.Builder(this).setTitle(describe(item)).setItems(actions.toArray(new String[0]),(d,i)->{
            switch(actions.get(i)) {
                case "Add tag":enterTag(item);break;
                case "Remove tag":removeTag(item);break;
                case "Auto-tag by context":autoTag(item,pkg);break;
                case "App info":appInfo(pkg);break;
                case "Share APK":share(pkg);break;
            }
        }).setNegativeButton("Cancel",null).show();
    }

    private void rememberShortcut(SidebarService.Entry item) {
        if(item.action!=null&&!item.action.contact)
            SavedShortcuts.remember(this,Collections.singletonMap(item.key,item.action));
    }

    private void enterTag(SidebarService.Entry item) {
        EditText input=new EditText(this);
        input.setSingleLine(true);
        input.setHint("Tag name");
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(48)});
        LinearLayout frame=new LinearLayout(this);
        frame.setOrientation(LinearLayout.VERTICAL);
        int side=Ui.dp(this,20);
        frame.setPadding(side,0,side,0);
        if(packageFor(item)!=null)
            frame.addView(Ui.label(this,describe(item),14,palette.sub),new LinearLayout.LayoutParams(-1,-2));
        frame.addView(input,new LinearLayout.LayoutParams(-1,-2));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Add tag").setView(frame)
                .setPositiveButton("Save",null).setNegativeButton("Cancel",null).create();
        input.requestFocus();
        dialog.setOnShowListener(d->{
            dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                String tag=input.getText().toString();
                if(SearchRank.key(tag).isEmpty()){input.setError("Enter a tag name");return;}
                tags.add(item.key,Collections.singletonList(tag));
                rememberShortcut(item);
                dialog.dismiss();
                render();
            });
        });
        dialog.show();
    }

    private void removeTag(SidebarService.Entry item) {
        List<String> current=tags.get(item.key);
        new AlertDialog.Builder(this).setTitle("Remove a tag")
                .setItems(current.toArray(new String[0]),(d,i)->{tags.remove(item.key,current.get(i));rememberShortcut(item);queueFilter();})
                .setNegativeButton("Cancel",null).show();
    }

    private void autoTag(SidebarService.Entry item,String pkg) {
        List<String> set=new ArrayList<>();
        if(item.page!=null||item.appPage!=null) {
            set.add("Settings");
            if(item.page!=null) set.add(item.page.parent);
            if(item.appPage!=null) set.add(item.appPage.title);
        }
        if(item.action!=null) {
            set.add(item.action.contact?"Contacts":"App shortcuts");
            set.add(item.action.owner);
        }
        if(pkg!=null) {
            try {
                ApplicationInfo app=getPackageManager().getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
                set.add(app.loadLabel(getPackageManager()).toString());
                CharSequence category=ApplicationInfo.getCategoryTitle(this,app.category);
                if(category!=null) set.add(category.toString());
                if((app.flags&ApplicationInfo.FLAG_SYSTEM)!=0) set.add("System apps");
            }catch(Exception ignored){}
        }
        set=TagRules.merge(Collections.emptyList(),set);
        if(set.isEmpty()) {note("No context tags available.");return;}
        final List<String> proposed=set;
        new AlertDialog.Builder(this).setTitle("Add suggested tags?")
                .setMessage(String.join(", ",proposed)).setPositiveButton("Add",(d,i)->{tags.add(item.key,proposed);rememberShortcut(item);render();})
                .setNegativeButton("Cancel",null).show();
    }

    static String packageFor(SidebarService.Entry item) {
        if(item.name!=null) return item.name.getPackageName();
        if(item.infoPackage!=null) return item.infoPackage;
        if(item.action!=null&&!item.action.contact) return item.action.packageName;
        return null;
    }

    private static String describe(SidebarService.Entry item) {
        String pkg=packageFor(item);
        return pkg==null?item.label:item.label+"\n"+pkg;
    }

    private void appInfo(String pkg) {
        try {startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",pkg,null)));}
        catch(RuntimeException missing){note("App info is unavailable.");}
    }

    private void share(String pkg) {
        if(sharing) return;
        sharing=true;
        note("Preparing APK…");
        worker.execute(()->{
            Intent intent;
            try {intent=ApkShareProvider.prepare(getApplicationContext(),pkg);}
            catch(Exception error){intent=null;}
            final Intent share=intent;
            ui.post(()->{
                sharing=false;
                if(destroyed||isFinishing())return;
                if(share==null){note("This app’s APK could not be shared.");return;}
                try {startActivity(share);}
                catch(RuntimeException missing){note("No compatible share app found.");}
            });
        });
    }
    private void note(String message){Toast.makeText(this,message,Toast.LENGTH_SHORT).show();}

    @Override public void onDestroy() {
        destroyed=true;
        if(cancel!=null)cancel.cancel();
        ui.removeCallbacksAndMessages(null);
        worker.shutdownNow();
        super.onDestroy();
    }

    private final class Rows extends BaseAdapter {
        @Override public int getCount(){return shown.size();}
        @Override public SidebarService.Entry getItem(int index){return shown.get(index);}
        @Override public long getItemId(int index){return index;}
        @Override public View getView(int index,View recycled,ViewGroup parent){
            LinearLayout row=(LinearLayout)recycled;
            if(row==null){
                row=new LinearLayout(TagSettingsActivity.this);
                row.setOrientation(LinearLayout.VERTICAL);
                int pad=Ui.dp(TagSettingsActivity.this,12);
                row.setPadding(pad,pad,pad,pad);
                row.addView(Ui.label(TagSettingsActivity.this,"",16,palette.text));
                row.addView(Ui.label(TagSettingsActivity.this,"",13,palette.sub));
                row.addView(Ui.label(TagSettingsActivity.this,"",13,palette.sub));
            }
            SidebarService.Entry item=getItem(index);
            ((TextView)row.getChildAt(0)).setText(item.label);
            TextView packageName=(TextView)row.getChildAt(1);
            String pkg=packageFor(item);
            packageName.setText(pkg);
            packageName.setVisibility(pkg==null?View.GONE:View.VISIBLE);
            List<String> current=tags.get(item.key);
            String kind=item.action!=null?item.action.detail:item.page!=null||item.appPage!=null?
                    "Android Settings":item.disabled?"Disabled app":"App";
            ((TextView)row.getChildAt(2)).setText(current.isEmpty()?kind:kind+" · "+String.join(", ",current));
            return row;
        }
    }
}
