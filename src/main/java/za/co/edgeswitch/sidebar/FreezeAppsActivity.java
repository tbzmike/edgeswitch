package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import java.util.*;

/** On-demand freezer app list; views and icons are limited to the visible rows. */
public final class FreezeAppsActivity extends Activity {
    private boolean system, busy, showOnlyFrozen, showOnlySelected, sortPackage;
    private Ui.Palette colors;
    private ListView list;
    private EditText search;
    private TextView tabUser,tabSystem,empty;
    private final List<RowData> apps=new ArrayList<>();
    private final List<RowData> visible=new ArrayList<>();
    private Set<String> selected=Collections.emptySet();
    private Thread scan;
    private static final class RowData {
        final ApplicationInfo app;
        final String label;
        final ComponentName component;
        boolean frozen;
        RowData(ApplicationInfo info,String label,ComponentName component,boolean frozen){
            this.app=info;this.label=label;this.component=component;this.frozen=frozen;
        }
    }
    private final BaseAdapter rows=new BaseAdapter(){
        @Override public int getCount(){return visible.size();}
        @Override public RowData getItem(int i){return visible.get(i);}
        @Override public long getItemId(int i){return i;}
        @Override public View getView(int i,View view,ViewGroup parent){
            Cell cell=view instanceof Cell?(Cell)view:new Cell();
            RowData row=getItem(i);
            cell.setOnClickListener(viewRow->menu(row));
            cell.setOnLongClickListener(viewRow->{menu(row);return true;});
            cell.name.setText(row.label);
            cell.subtitle.setText(row.app.packageName+(row.frozen?"  ·  Frozen":""));
            try{cell.icon.setImageDrawable(row.app.loadIcon(getPackageManager()));}
            catch(RuntimeException ex){cell.icon.setImageDrawable(getPackageManager().getDefaultActivityIcon());}
            cell.bindCheck(row,selected.contains(row.app.packageName));
            cell.check.setEnabled(!AutoFreeze.system(row.app)&&row.component!=null);
            cell.check.setContentDescription("Auto Freeze "+row.label);
            return cell;
        }
    };
    private final class Cell extends LinearLayout {
        final TextView name,subtitle;
        final ImageView icon;
        final CheckBox check;
        void bindCheck(RowData row,boolean checked){
            check.setOnCheckedChangeListener(null);
            check.setChecked(checked);
            check.setOnCheckedChangeListener((b,on)->FreezeAppsActivity.this.setSelected(row,on));
        }
        Cell(){
            super(FreezeAppsActivity.this);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(10),dp(7),dp(8),dp(7));
            setMinimumHeight(dp(56));
            icon=new ImageView(FreezeAppsActivity.this);
            addView(icon,new LayoutParams(dp(34),dp(34)));
            LinearLayout text=new LinearLayout(FreezeAppsActivity.this);
            text.setOrientation(LinearLayout.VERTICAL);
            text.setPadding(dp(12),0,0,0);
            name=Ui.label(FreezeAppsActivity.this,"",15,colors.text);
            subtitle=Ui.label(FreezeAppsActivity.this,"",12,colors.sub);
            text.addView(name);text.addView(subtitle);
            addView(text,new LayoutParams(0,LayoutParams.WRAP_CONTENT,1f));
            check=new CheckBox(FreezeAppsActivity.this);
            check.setFocusable(false);
            check.setFocusableInTouchMode(false);
            addView(check,new LayoutParams(dp(44),dp(44)));
        }
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        colors=new Ui.Palette(this);
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(colors.bg);
        page.setPadding(dp(12),dp(12),dp(12),dp(12));
        if(android.os.Build.VERSION.SDK_INT>=30)page.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets in=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            page.setPadding(dp(12)+in.left,dp(12)+in.top,dp(12)+in.right,dp(12)+in.bottom);return i;
        });
        Ui.place(this,page,Ui.label(this,"Freezer",25,colors.text),0);
        LinearLayout searchLine=new LinearLayout(this);
        search=new EditText(this);
        search.setSingleLine(true);search.setTextColor(colors.text);search.setHintTextColor(colors.sub);
        search.setHint("Search app or package");
        searchLine.addView(search,new LinearLayout.LayoutParams(0,dp(48),1f));
        TextView clear=Ui.action(this,"Clear",false,colors);
        clear.setOnClickListener(v->search.setText(""));
        searchLine.addView(clear,new LinearLayout.LayoutParams(dp(68),dp(48)));
        Ui.place(this,page,searchLine,6);
        LinearLayout tabs=new LinearLayout(this);
        tabUser=Ui.action(this,"User apps",false,colors);
        tabSystem=Ui.action(this,"System apps",false,colors);
        TextView filters=Ui.action(this,"Filter",false,colors);
        tabUser.setOnClickListener(v->{system=false;render();});
        tabSystem.setOnClickListener(v->{system=true;render();});
        filters.setOnClickListener(v->filterMenu());
        for(TextView button:new TextView[]{tabUser,tabSystem,filters})
            tabs.addView(button,new LinearLayout.LayoutParams(0,dp(48),1f));
        Ui.place(this,page,tabs,5);
        empty=Ui.label(this,"Loading installed apps…",13,colors.sub);
        Ui.place(this,page,empty,4);
        list=new FreezeList();list.setAdapter(rows);
        list.setOnItemClickListener((p,v,i,id)->menu(visible.get(i)));
        list.setOnItemLongClickListener((p,v,i,id)->{menu(visible.get(i));return true;});
        page.addView(list,new LinearLayout.LayoutParams(-1,0,1f));
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){render();}
            public void afterTextChanged(Editable s){}
        });
        page.setFocusableInTouchMode(true);page.requestFocus();
        setContentView(page);
    }
    @Override protected void onResume(){super.onResume();if(!busy)load();}
    private void load(){
        if(scan!=null&&scan.isAlive())return;
        scan=new Thread(()->{
            PackageManager pm=getPackageManager();
            Map<String,ComponentName> launchers=new HashMap<>();
            List<RowData> loaded=new ArrayList<>();
            try {
                Intent launch=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for(ResolveInfo row:pm.queryIntentActivities(launch,AppLaunch.MATCH_INACTIVE)){
                    ActivityInfo a=row.activityInfo;
                    if(a!=null&&a.exported) launchers.putIfAbsent(a.packageName,new ComponentName(a.packageName,a.name));
                }
                for(ApplicationInfo app:pm.getInstalledApplications(AppLaunch.MATCH_INACTIVE)){
                    if(Thread.currentThread().isInterrupted())return;
                    if((app.flags&ApplicationInfo.FLAG_INSTALLED)==0)continue;
                    try{
                        String name=app.loadLabel(pm).toString().replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]"," ").trim();
                        if(name.isEmpty())name=app.packageName;
                        if(name.length()>100)name=name.substring(0,100);
                        loaded.add(new RowData(app,name,launchers.get(app.packageName),AppLaunch.isDisabled(pm,app)));
                    }catch(RuntimeException gone){}
                }
            } catch(RuntimeException unavailable){}
            runOnUiThread(()->{if(!alive())return;((FreezeList)list).finishPaint(false);apps.clear();apps.addAll(loaded);render();});
        },"EdgeSwitch freezer app list");scan.start();
    }
    private void render(){
        selected=AutoFreeze.selected(this);
        String q=search==null?"":SearchRank.key(search.getText().toString());
        visible.clear();
        for(RowData row:apps){
            if(system!=AutoFreeze.system(row.app)||(showOnlyFrozen&&!row.frozen)
                    ||(showOnlySelected&&!selected.contains(row.app.packageName)))continue;
            if(!q.isEmpty()&&!SearchRank.key(row.label).contains(q)
                    && !SearchRank.key(row.app.packageName).contains(q))continue;
            visible.add(row);
        }
        visible.sort(Comparator.comparing((RowData r)->sortPackage?r.app.packageName:r.label,String.CASE_INSENSITIVE_ORDER)
                .thenComparing(r->r.app.packageName));
        tabUser.setSelected(!system);tabSystem.setSelected(system);
        empty.setText(visible.isEmpty()?"No matching apps.":system?"System packages · protected packages cannot be frozen automatically."
                :"Check an app to include it in Auto Freeze.");
        rows.notifyDataSetChanged();
    }
    private final class FreezeList extends ListView {
        private boolean painting, add, reachedLimit;
        private int pointer=-1, previous=-1;
        private float positionY;
        private Set<String> batch;
        private final Set<String> visited=new HashSet<>();
        private final Runnable edge=new Runnable(){
            public void run(){
                if(!painting)return;
                int edge=dp(46);
                int amount=positionY<edge?-dp(13):positionY>getHeight()-edge?dp(13):0;
                if(amount==0||!canScrollVertically(Integer.signum(amount)))return;
                scrollListBy(amount);
                visitAt(positionY);
                postOnAnimation(this);
            }
        };
        FreezeList(){super(FreezeAppsActivity.this);}
        @Override public boolean dispatchTouchEvent(MotionEvent e){
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    int index=pointToPosition((int)e.getX(),(int)e.getY());
                    View raw=getChildAt(index-getFirstVisiblePosition());
                    if(index==INVALID_POSITION||index>=visible.size()||!(raw instanceof Cell))break;
                    Cell cell=(Cell)raw;
                    if(!cell.check.isEnabled()||e.getX()<cell.getLeft()+cell.check.getLeft()
                            ||e.getX()>cell.getLeft()+cell.check.getRight())break;
                    painting=true;
                    pointer=e.getPointerId(0);
                    previous=index;
                    positionY=e.getY();
                    batch=AutoFreeze.selected(FreezeAppsActivity.this);
                    add=!batch.contains(visible.get(index).app.packageName);
                    reachedLimit=false;
                    visited.clear();
                    mark(index);
                    repaintChecks();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if(!painting)break;
                    int n=e.findPointerIndex(pointer);
                    if(n<0){finishPaint(false);return true;}
                    positionY=e.getY(n);
                    visitAt(positionY);
                    removeCallbacks(edge);
                    if(positionY<dp(46)||positionY>getHeight()-dp(46))postOnAnimation(edge);
                    return true;
                case MotionEvent.ACTION_POINTER_UP:
                    if(!painting)break;
                    if(e.getPointerId(e.getActionIndex())==pointer)finishPaint(true);
                    return true;
                case MotionEvent.ACTION_UP:
                    if(!painting)break;
                    finishPaint(true);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    if(!painting)break;
                    finishPaint(false);
                    return true;
                default:
                    if(painting)return true;
            }
            return super.dispatchTouchEvent(e);
        }
        private void visitAt(float y){
            if(visible.isEmpty()||getChildCount()==0)return;
            int bounded=Math.max(0,Math.min(getHeight()-1,(int)y));
            int row=pointToPosition(getWidth()/2,bounded);
            if(row==INVALID_POSITION)row=y<getHeight()/2f?getFirstVisiblePosition():getLastVisiblePosition();
            if(row<0||row>=visible.size())return;
            for(int i=Math.min(previous,row);i<=Math.max(previous,row);i++)mark(i);
            previous=row;
            repaintChecks();
        }
        private void mark(int i){
            if(i<0||i>=visible.size())return;
            RowData row=visible.get(i);
            String pkg=row.app.packageName;
            if(!visited.add(pkg)||AutoFreeze.system(row.app)||row.component==null)return;
            if(!add)batch.remove(pkg);
            else if(AutoFreeze.eligible(FreezeAppsActivity.this,row.app)){
                if(!batch.contains(pkg)&&batch.size()>=AutoFreeze.LIMIT)reachedLimit=true;
                else batch.add(pkg);
            }
        }
        private void repaintChecks(){
            for(int j=0;j<getChildCount();j++){
                int i=getFirstVisiblePosition()+j;
                View item=getChildAt(j);
                if(i<0||i>=visible.size()||!(item instanceof Cell))continue;
                RowData row=visible.get(i);
                Cell cell=(Cell)item;
                boolean next=batch.contains(row.app.packageName);
                if(cell.check.isChecked()!=next)cell.bindCheck(row,next);
            }
        }
        void finishPaint(boolean commit){
            if(!painting)return;
            painting=false;
            removeCallbacks(edge);
            if(commit){
                AutoFreeze.save(FreezeAppsActivity.this,batch);
                if(reachedLimit)toast("You reached the "+AutoFreeze.LIMIT+"-app selection limit.");
            }
            batch=null;
            visited.clear();
            render();
        }
        @Override protected void onDetachedFromWindow(){finishPaint(false);super.onDetachedFromWindow();}
    }
    @Override protected void onPause(){if(list instanceof FreezeList)((FreezeList)list).finishPaint(false);super.onPause();}
    private void filterMenu(){
        new AlertDialog.Builder(this).setTitle("Sort and filter")
                .setMultiChoiceItems(new String[]{"Sort by package name","Only frozen apps","Only Auto Freeze selections"},
                        new boolean[]{sortPackage,showOnlyFrozen,showOnlySelected},(d,i,v)->{
                    if(i==0)sortPackage=v;else if(i==1)showOnlyFrozen=v;else showOnlySelected=v;render();
                }).setPositiveButton("Done",null).show();
    }
    private void setSelected(RowData row,boolean add){
        if(add&&!AutoFreeze.eligible(this,row.app)){toast("This app is protected from automatic freezing.");render();return;}
        Set<String> next=AutoFreeze.selected(this);
        if(add)next.add(row.app.packageName);else next.remove(row.app.packageName);
        if(!AutoFreeze.save(this,next))toast("Choose up to "+AutoFreeze.LIMIT+" Auto Freeze apps.");
        render();
    }
    private void menu(RowData row){
        if(busy)return;
        List<String> labels=new ArrayList<>();List<Runnable> actions=new ArrayList<>();
        if(row.component!=null){
            add(labels,actions,"Run app",()->launch(FreezerShortcutActivity.intent(this,row.component,null)));
            add(labels,actions,"Add to Launcher",()->shortcuts(row));
        }
        if(AutoFreeze.manageable(this,row.app))
            add(labels,actions,row.frozen?"Defrost":"Freeze",()->change(row,!row.frozen));
        if(selected.contains(row.app.packageName))add(labels,actions,"Remove from Auto Freeze list",()->setSelected(row,false));
        else if(AutoFreeze.eligible(this,row.app))add(labels,actions,"Add to Auto Freeze list",()->setSelected(row,true));
        add(labels,actions,"App info",()->launch(info(row)));
        add(labels,actions,"Configure in other apps",()->launch(Intent.createChooser(info(row),"Configure "+row.label)));
        if(!AutoFreeze.system(row.app)&&!getPackageName().equals(row.app.packageName))
            add(labels,actions,"Uninstall…",()->launch(new Intent(Intent.ACTION_DELETE,Uri.fromParts("package",row.app.packageName,null))));
        new AlertDialog.Builder(this).setTitle(row.label).setItems(labels.toArray(new String[0]),(d,i)->actions.get(i).run())
                .setNegativeButton("Cancel",null).show();
    }
    private static void add(List<String> labels,List<Runnable> actions,String label,Runnable runnable){
        labels.add(label);actions.add(runnable);
    }
    private Intent info(RowData row){return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",row.app.packageName,null));}
    private void change(RowData row,boolean freeze){
        String title=freeze?"Freeze "+row.label+"?":"Defrost "+row.label+"?";
        String message=freeze?(AutoFreeze.system(row.app)?"This is a preinstalled app. Freezing it may affect features that rely on it. ":"")
                +"It will stop running and receiving notifications until defrosted. Its data stays on your phone."
                :"Enable this app without opening it.";
        new AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton("Cancel",null)
                .setPositiveButton(freeze?"Freeze":"Defrost",(d,w)->{
                    busy=true;
                    new Thread(()->{
                        boolean success=AutoFreeze.probeRoot()&&AutoFreeze.manual(getApplicationContext(),row.app.packageName,freeze);
                        runOnUiThread(()->{busy=false;if(!alive())return;
                            toast(success?(freeze?"App frozen.":"App defrosted."):"No change. Check root or close active media and floating windows.");
                            load();
                        });
                    },"EdgeSwitch freeze action").start();
                }).show();
    }
    private void shortcuts(RowData row){
        ShortcutManager sm=getSystemService(ShortcutManager.class);
        if(sm==null||!sm.isRequestPinShortcutSupported()){toast("Your launcher does not accept pinned shortcuts.");return;}
        busy=true;
        new Thread(()->{
            List<SearchAction> actions;
            try{actions=ShortcutSearch.forApp(this,row.app.packageName,row.label);}
            catch(RuntimeException e){actions=Collections.emptyList();}
            List<SearchAction> choices=new ArrayList<>(actions);
            runOnUiThread(()->{
                busy=false;if(!alive())return;
                List<String> labels=new ArrayList<>();labels.add("Launch "+row.label);
                for(SearchAction a:choices)labels.add(a.label);
                new AlertDialog.Builder(this).setTitle("Add to Launcher")
                        .setItems(labels.toArray(new String[0]),(d,i)->pin(sm,row,i==0?null:choices.get(i-1)))
                        .setNegativeButton("Cancel",null).show();
            });
        },"EdgeSwitch freezer shortcut picker").start();
    }
    private void pin(ShortcutManager sm,RowData row,SearchAction action){
        try {
            final String key=action==null?null:action.key;
            if(action!=null){
                if(!FreezerShortcutActivity.reserve(this,key)){toast("Too many launcher shortcuts saved.");return;}
                SavedShortcuts.remember(this,Collections.singletonMap(key,action));
                if(SavedShortcuts.find(this,key)==null){toast("This shortcut could not be saved.");return;}
            }
            String id="freezer-"+java.util.UUID.nameUUIDFromBytes((key==null?row.component.flattenToString():key)
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            ShortcutInfo.Builder pin=new ShortcutInfo.Builder(this,id).setShortLabel(action==null?row.label:action.label)
                    .setIntent(FreezerShortcutActivity.intent(this,row.component,key));
            Drawable drawable=row.app.loadIcon(getPackageManager());
            if(drawable!=null){
                int size=Math.min(dp(56),192);
                android.graphics.Bitmap icon=android.graphics.Bitmap.createBitmap(size,size,android.graphics.Bitmap.Config.ARGB_8888);
                android.graphics.Rect before=new android.graphics.Rect(drawable.getBounds());
                drawable.setBounds(0,0,size,size);
                try{drawable.draw(new android.graphics.Canvas(icon));}finally{drawable.setBounds(before);}
                pin.setIcon(Icon.createWithBitmap(icon));
            }
            if(!sm.requestPinShortcut(pin.build(),null))toast("The launcher declined the shortcut.");
        } catch(RuntimeException unavailable){toast("This shortcut could not be added.");}
    }
    private void launch(Intent i){try{startActivity(i);}catch(RuntimeException unsupported){toast("No app can perform this action.");}}
    private int dp(int v){return Ui.dp(this,v);}
    private boolean alive(){return !isFinishing()&&!isDestroyed();}
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
    @Override protected void onDestroy(){if(scan!=null)scan.interrupt();super.onDestroy();}
}
