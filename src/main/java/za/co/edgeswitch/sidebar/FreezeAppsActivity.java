package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Build;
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
    private volatile boolean system,resumed;
    private boolean busy,includeHidden=true,authPassed;
    private int sortMode,statusMode,selectionMode;
    private volatile int tabEpoch;
    private int frozenTint;
    private FreezerBulkAction pendingBulk;
    private final FreezerDeviceAuth auth=new FreezerDeviceAuth(this);
    private AlertDialog systemDialog;
    private Ui.Palette colors;
    private ListView list;
    private EditText search;
    private TextView tabUser,tabSystem,empty,bulk;
    private final List<RowData> apps=new ArrayList<>();
    private final List<RowData> visible=new ArrayList<>();
    private Set<String> selected=Collections.emptySet();
    private static final String SYSTEM_WARNING="Freezing system apps can break calls, the home screen, or other phone features. Android may refuse to freeze some packages.";
    private Thread scan,bulkThread;
    private Runnable authorizedRecovery;
    private boolean mayUseSystem(int epoch){
        return system&&resumed&&tabEpoch==epoch&&FreezerSystemTargets.unlocked(this);
    }
    private boolean canUse(RowData row){
        return alive()&&system==AutoFreeze.system(row.app)&&(!system||mayUseSystem(tabEpoch));
    }
    private boolean selectable(RowData row){
        return !row.protectedSystem&&AutoFreeze.manageable(this,row.app);
    }
    private void showDialog(AlertDialog dialog){
        if(system)systemDialog=dialog;
        dialog.show();
    }
    private void unlockSystem(){
        if(system||busy||auth.pending())return;
        auth.start("Unlock System apps",ok->{authPassed=ok;openSystemIfReady();});
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        auth.result(request,result);
    }
    private void openSystemIfReady(){
        if(!authPassed||!resumed||!alive())return;
        authPassed=false;
        if(!auth.ready())return;
        system=true;
        tabEpoch++;
        render();
    }
    private void closeSystem(){
        if(!system)return;
        if(systemDialog!=null){systemDialog.dismiss();systemDialog=null;}
        system=false;
        tabEpoch++;
        search.setText("");
        render();
    }
    private static final class RowData {
        final ApplicationInfo app;
        final String label;
        final ComponentName component;
        final boolean frozen,protectedSystem;
        final long updated;
        RowData(ApplicationInfo info,String label,ComponentName component,boolean frozen,long updated,boolean protectedSystem){
            this.app=info;this.label=label;this.component=component;this.frozen=frozen;this.updated=updated;this.protectedSystem=protectedSystem;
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
            cell.setBackgroundColor(row.frozen?frozenTint:android.graphics.Color.TRANSPARENT);
            cell.subtitle.setText(row.app.packageName+(row.frozen?"  ·  Frozen":"")+(row.protectedSystem?"  ·  Protected":"")
                    +(row.protectedSystem&&selected.contains(row.app.packageName)?"  ·  Saved selection skipped":""));
            try{cell.icon.setImageDrawable(row.app.loadIcon(getPackageManager()));}
            catch(RuntimeException ex){cell.icon.setImageDrawable(getPackageManager().getDefaultActivityIcon());}
            if(row.frozen)cell.icon.setColorFilter(PanelPreferences.FROZEN_FILTER);
            else cell.icon.clearColorFilter();
            boolean selectable=selectable(row);
            cell.bindCheck(row,selectable&&selected.contains(row.app.packageName));
            cell.check.setEnabled(selectable);
            cell.check.setContentDescription((row.protectedSystem?"Protected: ":system?"Select for Auto Freeze: ":"Auto Freeze ")+row.label);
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
            check.setOnCheckedChangeListener((b,on)->FreezeAppsActivity.this.setSelected(row,on,check));
        }
        Cell(){
            super(FreezeAppsActivity.this);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(10),dp(7),dp(8),dp(7));
            setMinimumHeight(dp(56));
            icon=new ImageView(FreezeAppsActivity.this);
            int iconSize=AppIconSize.pixels(FreezeAppsActivity.this,34);
            addView(icon,new LayoutParams(iconSize,iconSize));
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
            addView(check,new LayoutParams(dp(48),dp(48)));
        }
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        AccessibilityKeepAlive.verify(this); // cold freezer review initializes configured observer
        if(!AutoFreezeActivity.consumeEntry(this,getIntent())){
            finish();
            return;
        }
        if(b==null)pendingBulk=FreezerBulkAction.fromAction(getIntent().getAction());
        colors=new Ui.Palette(this);
        frozenTint=FreezerViewPolicy.frozenTint(colors.bg,colors.text,colors.sub,Ui.dark(this));
        if(Build.VERSION.SDK_INT>=33)setRecentsScreenshotEnabled(false);
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(colors.bg);
        page.setPadding(dp(12),dp(12),dp(12),dp(12));
        if(android.os.Build.VERSION.SDK_INT>=30)page.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets in=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            page.setPadding(dp(12)+in.left,dp(12)+in.top,dp(12)+in.right,dp(12)+in.bottom);return i;
        });
        LinearLayout title=new LinearLayout(this);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.addView(Ui.label(this,"Freezer",25,colors.text),new LinearLayout.LayoutParams(0,dp(48),1f));
        bulk=Ui.action(this,"Bulk actions",false,colors);
        bulk.setOnClickListener(v->bulkMenu());
        title.addView(bulk,new LinearLayout.LayoutParams(dp(124),dp(48)));
        Ui.place(this,page,title,0);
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
        tabUser.setOnClickListener(v->closeSystem());
        tabSystem.setOnClickListener(v->unlockSystem());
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
    @Override protected void onResume(){
        super.onResume();
        if(isFinishing())return;
        resumed=true;openSystemIfReady();
        Runnable pending=authorizedRecovery;
        authorizedRecovery=null;
        if(pending!=null)pending.run();
        if(!busy)load();
    }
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
                Set<String> activeSystem=Collections.emptySet();
                boolean rolesKnown=true;
                try{activeSystem=FreezerSystemTargets.active(this);}
                catch(RuntimeException unavailable){rolesKnown=false;}
                for(PackageInfo pkg:pm.getInstalledPackages(AppLaunch.MATCH_INACTIVE)){
                    ApplicationInfo app=pkg.applicationInfo;
                    if(app==null)continue;
                    if(Thread.currentThread().isInterrupted())return;
                    if((app.flags&ApplicationInfo.FLAG_INSTALLED)==0)continue;
                    try{
                        String name=app.loadLabel(pm).toString().replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]"," ").trim();
                        if(name.isEmpty())name=app.packageName;
                        if(name.length()>100)name=name.substring(0,100);
                        loaded.add(new RowData(app,name,launchers.get(app.packageName),AppLaunch.isDisabled(pm,app),pkg.lastUpdateTime,EnableCommand.providerProtected(app.packageName)||AutoFreeze.system(app)
                                &&(!rolesKnown||FreezerSystemTargets.protectedPackage(app,FreezerSystemTargets.apex(pkg),activeSystem))));
                    }catch(RuntimeException gone){}
                }
            } catch(RuntimeException unavailable){}
            runOnUiThread(()->{
                if(!alive())return;
                ((FreezeList)list).finishPaint(false);
                apps.clear();apps.addAll(loaded);render();
                if(pendingBulk!=null&&resumed&&!system&&!busy){
                    FreezerBulkAction action=pendingBulk;
                    pendingBulk=null;
                    if(action==FreezerBulkAction.UNDO)showUndo();
                    else if(action.freeze)openFreezeAllReview();
                    else bulkPicker(false);
                }
            });
        },"EdgeSwitch freezer app list");scan.start();
    }
    private void render(){
        selected=AutoFreeze.selected(this,system);
        String q=search==null?"":SearchRank.key(search.getText().toString());
        visible.clear();
        for(RowData row:apps){
            if(system!=AutoFreeze.system(row.app)||!FreezerViewPolicy.matches(statusMode,
                    selectionMode,includeHidden,row.frozen,selected.contains(row.app.packageName),
                    row.component!=null))continue;
            if(!q.isEmpty()&&!SearchRank.key(row.label).contains(q)
                    && !SearchRank.key(row.app.packageName).contains(q))continue;
            visible.add(row);
        }
        Comparator<RowData> byName=Comparator.comparing((RowData r)->r.label,String.CASE_INSENSITIVE_ORDER);
        Comparator<RowData> ordering=sortMode==1?Comparator.comparing(r->r.app.packageName,String.CASE_INSENSITIVE_ORDER)
                :sortMode==2?Comparator.comparingLong((RowData r)->r.updated).reversed().thenComparing(byName):byName;
        if(!q.isEmpty()) ordering=Comparator.<RowData>comparingInt(
                row->q.equals(SearchRank.key(row.app.packageName))?0:1).thenComparing(ordering);
        visible.sort(ordering.thenComparing(r->r.app.packageName));
        tabUser.setSelected(!system);tabSystem.setSelected(system);
        bulk.setEnabled(!system||mayUseSystem(tabEpoch));
        empty.setText(visible.isEmpty()?"No matching apps.":system?"Checked system apps are included in Auto Freeze. Protected components can’t be selected."
                :"Check an app to include it in Auto Freeze.");
        rows.notifyDataSetChanged();
    }
    private final class FreezeList extends ListView {
        private boolean tracking, painting, add;
        private final int slop=ViewConfiguration.get(FreezeAppsActivity.this).getScaledTouchSlop();
        private int pointer=-1, previous=-1, anchor=-1;
        private long lastHaptic;
        private float downX, downY, positionY;
        private Cell pressed;
        private String anchorPackage;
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
                case MotionEvent.ACTION_DOWN: {
                    if(tracking)finishPaint(false);
                    int index=pointToPosition((int)e.getX(),(int)e.getY());
                    Cell cell=cellAt(index);
                    if(cell==null||!cell.check.isEnabled()||!inColumn(cell,e.getX()))break;
                    tracking=true;
                    pointer=e.getPointerId(0);
                    anchor=previous=index;
                    anchorPackage=visible.get(index).app.packageName;
                    downX=e.getX();downY=positionY=e.getY();
                    pressed=cell;
                    pressed.check.setPressed(true);
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    if(!tracking)break;
                    int n=e.findPointerIndex(pointer);
                    if(n<0){finishPaint(false);return true;}
                    positionY=e.getY(n);
                    if(!painting && FreezeSelectionGesture.isDrag(e.getX(n)-downX,positionY-downY,slop)){
                        painting=true;
                        clearPressed();
                        batch=new HashSet<>(selected);
                        add=!batch.contains(anchorPackage);
                        lastHaptic=0;
                        visited.clear();
                        mark(anchor);
                    }
                    if(painting){
                        visitAt(positionY);
                        removeCallbacks(edge);
                        if(positionY<dp(46)||positionY>getHeight()-dp(46))postOnAnimation(edge);
                    }
                    return true;
                }
                case MotionEvent.ACTION_POINTER_UP:
                    if(!tracking)break;
                    if(e.getPointerId(e.getActionIndex())==pointer)finishPaint(false);
                    return true;
                case MotionEvent.ACTION_UP: {
                    if(!tracking)break;
                    if(painting){
                        finishPaint(true);
                    } else {
                        int index=pointToPosition((int)e.getX(),(int)e.getY());
                        Cell cell=cellAt(index);
                        boolean tap=cell!=null&&cell.check.isEnabled()&&inColumn(cell,e.getX())
                                &&anchorPackage.equals(visible.get(index).app.packageName)
                                &&FreezeSelectionGesture.isTap(e.getX()-downX,e.getY()-downY,slop);
                        finishPaint(false);
                        if(tap)cell.check.performClick();
                    }
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    if(!tracking)break;
                    finishPaint(false);
                    return true;
                default:
                    if(tracking)return true;
            }
            return super.dispatchTouchEvent(e);
        }
        private Cell cellAt(int index){
            if(index<0||index>=visible.size())return null;
            View raw=getChildAt(index-getFirstVisiblePosition());
            return raw instanceof Cell?(Cell)raw:null;
        }
        private boolean inColumn(Cell cell,float x){
            return x>=cell.getLeft()+cell.check.getLeft()-dp(6)&&x<=cell.getRight();
        }
        private void clearPressed(){
            if(pressed!=null){pressed.check.setPressed(false);pressed=null;}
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
            if(!visited.add(pkg)||!canUse(row)||!selectable(row))return;
            boolean changed=false;
            if(!add)changed=batch.remove(pkg);
            else changed=batch.add(pkg);
            long now=android.os.SystemClock.uptimeMillis();
            if(changed && (lastHaptic==0||now-lastHaptic>=45)){
                selectionHaptic(this,add);
                lastHaptic=now;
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
            if(!tracking)return;
            boolean didPaint=painting;
            tracking=painting=false;
            clearPressed();
            removeCallbacks(edge);
            if(didPaint&&commit){
                if(!system||mayUseSystem(tabEpoch)){
                    Set<String> changed=new HashSet<>(batch);
                    changed.removeAll(selected);
                    Set<String> removed=new HashSet<>(selected);
                    removed.removeAll(batch);
                    Set<String> rows=new HashSet<>(changed);
                    rows.addAll(removed);
                    AutoFreeze.selectRows(FreezeAppsActivity.this,rows,changed,system);
                }
            }
            batch=null;
            anchorPackage=null;
            visited.clear();
            if(didPaint)render();
        }
        @Override protected void onDetachedFromWindow(){finishPaint(false);super.onDetachedFromWindow();}
    }
    @Override protected void onPause(){
        resumed=false;
        if(list instanceof FreezeList)((FreezeList)list).finishPaint(false);
        closeSystem();
        super.onPause();
    }
    private RadioGroup options(LinearLayout box,String label,int checked,String... values){
        TextView heading=Ui.label(this,label,15,colors.text);Ui.emphasize(heading);Ui.place(this,box,heading,10);
        RadioGroup group=new RadioGroup(this);
        for(int i=0;i<values.length;i++){
            RadioButton choice=new RadioButton(this);choice.setText(values[i]);choice.setId(View.generateViewId());
            group.addView(choice);
            if(i==checked)group.check(choice.getId());
        }
        box.addView(group);
        return group;
    }
    private int choice(RadioGroup group){
        View picked=group.findViewById(group.getCheckedRadioButtonId());
        return Math.max(0,group.indexOfChild(picked));
    }
    private void filterMenu(){
        ScrollView scroll=new ScrollView(this);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(22),0,dp(22),dp(8));scroll.addView(body);
        RadioGroup order=options(body,"Sort by",sortMode,"Name","Package name","Update time (newest first)");
        RadioGroup state=options(body,"Frozen status",statusMode,"All apps","Only frozen apps","Only not frozen apps");
        RadioGroup checked=options(body,"Selection",selectionMode,"Any selection","Only checked apps","Only unchecked apps");
        CheckBox hidden=new CheckBox(this);hidden.setText("Include apps without a launcher icon");
        hidden.setChecked(includeHidden);Ui.place(this,body,hidden,8);
        showDialog(new AlertDialog.Builder(this).setTitle("Sort and filter").setView(scroll)
                .setNegativeButton("Cancel",null).setNeutralButton("Reset",(d,w)->{
                    sortMode=statusMode=selectionMode=0;includeHidden=true;render();
                }).setPositiveButton("Done",(d,w)->{
                    sortMode=choice(order);statusMode=choice(state);
                    if(checked!=null)selectionMode=choice(checked);
                    includeHidden=hidden.isChecked();render();
                }).create());
    }
    private static void selectionHaptic(View view,boolean checked){
        view.performHapticFeedback(android.os.Build.VERSION.SDK_INT>=34
                ?(checked?HapticFeedbackConstants.TOGGLE_ON:HapticFeedbackConstants.TOGGLE_OFF)
                :HapticFeedbackConstants.CLOCK_TICK);
    }
    private void setSelected(RowData row,boolean add){setSelected(row,add,list);}
    private void setSelected(RowData row,boolean add,View feedback){
        if(!canUse(row)||(!selectable(row)&&(add||!AutoFreeze.isSelected(this,row.app.packageName,system)))){render();return;}
        Set<String> next=new HashSet<>(selected);
        boolean changed=add?next.add(row.app.packageName):next.remove(row.app.packageName);
        if(changed){
            AutoFreeze.selectRows(this,Collections.singleton(row.app.packageName),
                    add?Collections.singleton(row.app.packageName):Collections.emptySet(),system);
            selectionHaptic(feedback,add);
        }
        render();
    }
    private void bulkMenu(){
        if(busy||(system&&!mayUseSystem(tabEpoch)))return;
        List<String> items=new ArrayList<>(Arrays.asList("Freeze all checked apps","Unfreeze all checked apps"));
        if(FreezeControls.undoEnabled(this))items.add("Undo Freeze All");
        items.add("Last Freeze All report");
        showDialog(new AlertDialog.Builder(this).setTitle("Bulk actions")
                .setItems(items.toArray(new String[0]),(d,i)->{
                    if(i<2)bulkPicker(i==0);
                    else if("Undo Freeze All".equals(items.get(i)))showUndo();
                    else showFreezeReport();
                })
                .setNegativeButton("Cancel",null).create());
    }
    private void openFreezeAllReview(){
        if(AutoFreeze.selected(this,true).isEmpty()){
            bulkPicker(true);
            return;
        }
        auth.start("Unlock to freeze selected system apps",ok->{
            if(ok&&alive()&&!system&&!busy)bulkPicker(true,true);
        });
    }
    private void bulkPicker(boolean freeze){bulkPicker(freeze,false);}
    private void bulkPicker(boolean freeze,boolean combined){
        final boolean systemBatch=system;
        final int epoch=tabEpoch;
        java.util.function.BooleanSupplier authorized=()->tabEpoch==epoch&&
                (combined?resumed&&FreezerSystemTargets.unlocked(this):!systemBatch||mayUseSystem(epoch));
        if(!combined&&!authorized.getAsBoolean())return;
        Set<String> userChecked=combined?AutoFreeze.selected(this):selected;
        Set<String> systemChecked=combined?AutoFreeze.selected(this,true):selected;
        List<RowData> candidates=new ArrayList<>();
        for(RowData row:apps){
            boolean systemApp=AutoFreeze.system(row.app);
            if((combined||systemApp==systemBatch)&&
                    AutoFreezePolicy.selectedForType(row.app.packageName,systemApp,userChecked,systemChecked)
                    &&selectable(row))candidates.add(row);
        }
        candidates.sort(Comparator.comparing((RowData row)->row.label,String.CASE_INSENSITIVE_ORDER)
                .thenComparing(row->row.app.packageName));
        if(candidates.isEmpty()){
            toast("Tick the apps you want to include first.");
            return;
        }
        boolean[] included=new boolean[candidates.size()];
        Arrays.fill(included,true);
        final String verb=freeze?"Freeze":"Unfreeze";
        String[] labels=new String[candidates.size()];
        for(int i=0;i<candidates.size();i++)labels[i]=candidates.get(i).label+"\n"+candidates.get(i).app.packageName;
        AlertDialog picker=new AlertDialog.Builder(this).setTitle(verb+" all checked apps\n"+((systemBatch||combined)&&freeze?"Some phone features may stop.\n":"")+"Untick any apps to skip")
                .setMultiChoiceItems(labels,included.clone(),(dialog,i,on)->{
                    AlertDialog alert=(AlertDialog)dialog;
                    included[i]=on;
                    int count=0;
                    for(boolean selected:included)if(selected)count++;
                    alert.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(count>0);
                    alert.getButton(AlertDialog.BUTTON_POSITIVE).setText(verb+" "+count);
                }).setNegativeButton("Cancel",null)
                .setPositiveButton(verb+" "+candidates.size(),(dialog,id)->{
                    if(systemBatch!=system||!authorized.getAsBoolean())return;
                    List<RowData> targets=new ArrayList<>();
                    for(int i=0;i<included.length;i++)if(included[i])targets.add(candidates.get(i));
                    if(!targets.isEmpty())runBulk(targets,freeze,authorized,combined);
                }).create();
        showDialog(picker);
    }
    private void showFreezeReport(){
        Runnable show=()->{
            if(alive()&&resumed&&!busy)new AlertDialog.Builder(this).setTitle("Last Freeze All report")
                    .setMessage(FreezeBatchUndo.report(this)).setPositiveButton("Done",null).show();
        };
        if(!FreezeBatchUndo.reportHasSystem(this)||mayUseSystem(tabEpoch))show.run();
        else authorizeRecovery("Unlock Freeze All report",show);
    }

    private void showUndo(){
        if(busy||!alive()||!resumed)return;
        if(!FreezeControls.undoEnabled(this)){toast("Undo Freeze All is off in settings.");return;}
        if(!FreezeBatchUndo.hasRecord(this)){toast("Nothing to undo from the last Freeze All.");return;}
        busy=true;
        final int epoch=tabEpoch;
        android.content.Context app=getApplicationContext();
        new Thread(()->{
            FreezeBatchUndo.Review review=FreezeBatchUndo.review(app);
            runOnUiThread(()->{
                busy=false;
                if(!alive()||!resumed||epoch!=tabEpoch||!FreezeControls.undoEnabled(this))return;
                if(review.rows.isEmpty()){toast("Nothing to undo from the last Freeze All.");return;}
                Runnable present=()->presentUndo(review,epoch);
                if(!review.system||mayUseSystem(epoch))present.run();
                else authorizeRecovery("Unlock to restore system apps",present);
            });
        },"EdgeSwitch review freezer undo").start();
    }

    private void presentUndo(FreezeBatchUndo.Review review,int epoch){
        if(!alive()||!resumed||busy||epoch!=tabEpoch||!FreezeControls.undoEnabled(this))return;
        if(review.system&&!FreezerSystemTargets.unlocked(this))return;
        if(!FreezeBatchUndo.current(this,review)){toast("A new batch replaced this review. Open Undo Freeze All again.");return;}
        boolean details=FreezeControls.reviewUndo(this);
        String message=details?review.summary():review.eligible==0?"No apps from this batch are eligible to restore."
                :"Re-enable "+review.eligible+" app"+(review.eligible==1?"":"s")+" from the last manual batch?"
                +" Apps that changed since are skipped. Your selections stay the same.";
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("Undo Freeze All?").setMessage(message);
        if(review.eligible>0)dialog.setNegativeButton("Cancel",null)
                .setPositiveButton("Restore",(d,w)->runUndo(review));
        else dialog.setPositiveButton("Done",null);
        showDialog(dialog.create());
    }

    private void authorizeRecovery(String reason,Runnable next){
        auth.start(reason,ok->{
            if(!ok||!alive())return;
            if(resumed)next.run();
            else authorizedRecovery=next;
        });
    }

    private void runUndo(FreezeBatchUndo.Review review){
        if(!alive()||!resumed||busy||!FreezeControls.undoEnabled(this))return;
        if(!FreezeBatchUndo.current(this,review)){toast("A new batch replaced this review. Open Undo Freeze All again.");return;}
        final boolean systemAuthorized=review.system;
        if(!FreezeBatchUndo.acquire()){toast("Another Freezer batch is running.");return;}
        busy=true;
        final int epoch=tabEpoch;
        AlertDialog progress=new AlertDialog.Builder(this).setTitle("Undo Freeze All")
                .setMessage("Checking the last batch and restoring unchanged apps…")
                .setCancelable(false).create();
        progress.show();
        android.content.Context app=getApplicationContext();
        bulkThread=new Thread(()->{
            final FreezeBatchUndo.Result report;
            try{
                report=FreezeBatchUndo.restore(app,review,()->resumed&&tabEpoch==epoch,systemAuthorized);
            }finally{FreezeBatchUndo.release();}
            runOnUiThread(()->{
                busy=false;bulkThread=null;
                if(!alive())return;
                progress.dismiss();load();
                if(systemAuthorized&&!FreezerSystemTargets.unlocked(this))return;
                new AlertDialog.Builder(this).setTitle("Undo Freeze All complete")
                        .setMessage(report.undoSummary()).setPositiveButton("Done",null).show();
            });
        },"EdgeSwitch undo freeze batch");
        bulkThread.start();
    }

    private void runBulk(List<RowData> targets,boolean freeze,java.util.function.BooleanSupplier authorized,
                         boolean combinedShortcut){
        if(busy||!authorized.getAsBoolean())return;
        if(!FreezeBatchUndo.acquire()){toast("Another Freezer batch is running.");return;}
        busy=true;
        String verb=freeze?"Freeze":"Unfreeze";
        AlertDialog progress=new AlertDialog.Builder(this).setTitle(verb+" checked apps")
                .setMessage("Checking your freeze provider. Only the apps you kept checked will be changed.")
                .setCancelable(false).setNegativeButton("Stop after current app",null).create();
        progress.show();
        progress.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{
            Thread task=bulkThread;
            if(task!=null)task.interrupt();
            progress.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
            progress.setMessage("Stopping…");
        });
        android.content.Context app=getApplicationContext();
        bulkThread=new Thread(()->{
            boolean allowed=false;
            int done=0,failed=0;
            long end=android.os.SystemClock.elapsedRealtime()+AutoFreezePolicy.manualBudgetMs(targets.size());
            FreezeBatchUndo.Result freezeReport=null;
            java.util.function.IntConsumer tick=checked->runOnUiThread(()->{
                if(alive()&&progress.isShowing()&&progress.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled())
                    progress.setMessage(checked+" of "+targets.size()+" checked");
            });
            try(ShizukuRecents access=ShizukuRecents.forFreezer(app,"bulk")){
                if(freeze){
                    LinkedHashMap<String,String> batch=new LinkedHashMap<>();
                    for(RowData target:targets)batch.put(target.app.packageName,target.label);
                    freezeReport=FreezeBatchUndo.freeze(app,batch,access,authorized,combinedShortcut,tick);
                }else{
                    allowed=AutoFreeze.provider(app)==AutoFreeze.Provider.SHIZUKU
                            ?(access!=null&&access.connected(35000))||AutoFreeze.rootFallback(app)
                            :AutoFreeze.available(app);
                    if(!allowed){
                        for(RowData target:targets)if(DhizukuFreezer.owns(app,target.app.packageName)){
                            allowed=DhizukuFreezer.ready(app);break;
                        }
                    }
                    if(allowed)for(RowData target:targets){
                        if(Thread.currentThread().isInterrupted()||!ManualData.interactive(app)
                                ||android.os.SystemClock.elapsedRealtime()>=end||!authorized.getAsBoolean())break;
                        String pkg=target.app.packageName;
                        boolean systemApp=AutoFreeze.system(target.app);
                        if(!AutoFreeze.isSelected(app,pkg,systemApp))continue;
                        if(AutoFreeze.manual(app,pkg,false,systemApp,access,authorized))done++;
                        else failed++;
                        tick.accept(done+failed);
                    }
                }
            }catch(InterruptedException canceled){Thread.currentThread().interrupt();}
            catch(RuntimeException unavailable){/* Show only confirmed changes. */}
            finally{FreezeBatchUndo.release();}
            final int ok=done, errors=failed;
            final boolean accessAvailable=allowed;
            final FreezeBatchUndo.Result report=freezeReport;
            runOnUiThread(()->{
                busy=false;bulkThread=null;
                if(!alive())return;
                progress.dismiss();load();
                if((system||combinedShortcut)&&!authorized.getAsBoolean())return;
                if(report!=null){
                    AlertDialog.Builder result=new AlertDialog.Builder(this).setTitle("Freeze All report")
                            .setMessage(report.freezeSummary()+"\nYour selection is unchanged.")
                            .setPositiveButton("Done",null);
                    if(report.frozen>0&&FreezeControls.undoEnabled(this)&&FreezeControls.showUndoAfterBatch(this)
                            &&FreezeBatchUndo.hasRecord(this))
                        result.setNeutralButton("Undo Freeze All",(d,w)->showUndo());
                    showDialog(result.create());
                    return;
                }
                if(!accessAvailable){toast("No apps changed. Check the provider in Auto Freeze settings.");return;}
                new AlertDialog.Builder(this).setTitle(verb+" complete")
                        .setMessage("Unfrozen: "+ok+"\nCould not confirm: "+errors
                                +"\nNot attempted: "+(targets.size()-ok-errors)+"\nYour selection is unchanged.")
                        .setPositiveButton("Done",null).show();
            });
        },"EdgeSwitch bulk freeze action");
        bulkThread.start();
    }
    private void menu(RowData row){
        if(busy||!canUse(row))return;
        List<String> labels=new ArrayList<>();List<Runnable> actions=new ArrayList<>();
        if(row.component!=null){
            add(labels,actions,"Run app",()->launch(FreezerShortcutActivity.intent(this,row.component,null)));
            add(labels,actions,"Add to Home screen",()->pinLauncher(row,false));
            add(labels,actions,"Add app action to Home screen",()->shortcuts(row));
        } else if(EnableRules.valid(this,row.app.packageName)) {
            add(labels,actions,"Add App info to Home screen",()->pinLauncher(row,true));
        }
        if(AutoFreeze.manageable(this,row.app)&&(!row.protectedSystem||row.frozen))
            add(labels,actions,row.frozen?"Defrost":"Freeze",()->change(row,!row.frozen));
        // A role may have changed since selection. A protected saved entry
        // remains skipped and can always be explicitly removed, but not added.
        if(selected.contains(row.app.packageName))
            add(labels,actions,"Remove from Auto Freeze list",()->setSelected(row,false));
        else if(selectable(row))
            add(labels,actions,"Add to Auto Freeze list",()->setSelected(row,true));
        add(labels,actions,"App info",()->launch(info(row)));
        add(labels,actions,"Configure in other apps",()->launch(Intent.createChooser(info(row),"Configure "+row.label)));
        if(!AutoFreeze.system(row.app)&&!getPackageName().equals(row.app.packageName))
            add(labels,actions,"Uninstall…",()->launch(new Intent(Intent.ACTION_DELETE,Uri.fromParts("package",row.app.packageName,null))));
        showDialog(new AlertDialog.Builder(this).setTitle(row.label)
                .setItems(labels.toArray(new String[0]),(d,i)->{if(canUse(row))actions.get(i).run();})
                .setNegativeButton("Cancel",null).create());
    }
    private static void add(List<String> labels,List<Runnable> actions,String label,Runnable runnable){
        labels.add(label);actions.add(runnable);
    }
    private Intent info(RowData row){return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",row.app.packageName,null));}
    private void change(RowData row,boolean freeze){
        String title=freeze?"Freeze "+row.label+"?":"Defrost "+row.label+"?";
        String message=freeze?(AutoFreeze.system(row.app)?SYSTEM_WARNING+" ":"")
                +"It will stop running and receiving notifications until defrosted. Its data stays on your phone."
                :"Enable this app without opening it.";
        showDialog(new AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton("Cancel",null)
                .setPositiveButton(freeze?"Freeze":"Defrost",(d,w)->{
                    if(!canUse(row))return;
                    final boolean allowSystem=system;
                    final int epoch=tabEpoch;
                    busy=true;
                    new Thread(()->{
                        android.content.Context app=getApplicationContext();
                        boolean changed=false;
                        try(ShizukuRecents access=ShizukuRecents.forFreezer(app,"manual")){
                            if(access!=null)access.connected(35000);
                            changed=AutoFreeze.manual(app,row.app.packageName,freeze,allowSystem,access,
                                    ()->!allowSystem||mayUseSystem(epoch));
                        }catch(InterruptedException canceled){Thread.currentThread().interrupt();}
                        final boolean success=changed;
                        runOnUiThread(()->{busy=false;if(!alive())return;
                            toast(success?(freeze?"App frozen.":"App defrosted."):"No change confirmed. Check Shizuku in Auto Freeze settings.");
                            load();
                        });
                    },"EdgeSwitch freeze action").start();
                }).create());
    }
    private ShortcutManager shortcutManager(){
        ShortcutManager sm=getSystemService(ShortcutManager.class);
        if(sm!=null&&sm.isRequestPinShortcutSupported())return sm;
        toast("Your launcher doesn’t accept Home screen shortcuts.");
        return null;
    }
    private void pinLauncher(RowData row,boolean info){
        if(!canUse(row))return;
        ShortcutManager sm=shortcutManager();
        if(sm==null)return;
        if(!info&&!SavedAppPairs.selectableLauncher(this,row.component)){
            toast("This app no longer has a launchable screen.");return;
        }
        pin(sm,row,null,info);
    }
    private void shortcuts(RowData row){
        ShortcutManager sm=shortcutManager();
        if(sm==null)return;
        busy=true;
        final int epoch=tabEpoch;
        new Thread(()->{
            List<SearchAction> actions;
            try{actions=ShortcutSearch.forApp(this,row.app.packageName,row.label);}
            catch(RuntimeException e){actions=Collections.emptyList();}
            List<SearchAction> choices=new ArrayList<>(actions);
            runOnUiThread(()->{
                busy=false;if(epoch!=tabEpoch||!canUse(row))return;
                if(choices.isEmpty()){toast("This app doesn’t publish any additional shortcuts.");return;}
                List<String> labels=new ArrayList<>();
                for(SearchAction a:choices)labels.add(a.label);
                showDialog(new AlertDialog.Builder(this).setTitle("Add app action to Home screen")
                        .setItems(labels.toArray(new String[0]),(d,i)->{if(canUse(row))pin(sm,row,choices.get(i),false);})
                        .setNegativeButton("Cancel",null).create());
            });
        },"EdgeSwitch freezer shortcut picker").start();
    }
    private void pin(ShortcutManager sm,RowData row,SearchAction action,boolean info){
        try {
            final String key=action==null?null:action.key;
            if(action!=null){
                if(!FreezerShortcutActivity.reserve(this,key)){toast("Too many launcher shortcuts saved.");return;}
                SavedShortcuts.remember(this,Collections.singletonMap(key,action));
                if(SavedShortcuts.find(this,key)==null){toast("This shortcut could not be saved.");return;}
            }
            String id="freezer-"+java.util.UUID.nameUUIDFromBytes((info?"info:"+row.app.packageName:
                    key==null?row.component.flattenToString():key).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            ShortcutInfo.Builder pin=new ShortcutInfo.Builder(this,id)
                    .setShortLabel(info?row.label+" info":action==null?row.label:action.label)
                    .setIntent(info?FreezerShortcutActivity.appInfo(this,row.app.packageName)
                            :FreezerShortcutActivity.intent(this,row.component,key));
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
    @Override protected void onDestroy(){
        auth.destroy();
        if(scan!=null)scan.interrupt();
        if(bulkThread!=null)bulkThread.interrupt();
        super.onDestroy();
    }
}
