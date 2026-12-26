package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Builds only when Settings is open. Searches controls, not phone or account data. */
final class SettingsFinder {
    static final String TARGET="za.co.edgeswitch.sidebar.SETTINGS_TARGET";
    private static final String[] CATEGORIES={"Sidebar","Appearance","Search","Apps & links","History","Backup & help"};
    interface Open { void go(String target); }
    static final class Row {
        final View view; final int tab; final String name,keywords; final Open open;
        final java.util.function.BooleanSupplier available;
        Row(View view,int tab,String name,String keywords,Open open){
            this(view,tab,name,keywords,open,()->true);
        }
        Row(View view,int tab,String name,String keywords,Open open,java.util.function.BooleanSupplier available){
            this.view=view;this.tab=tab;this.name=name;this.keywords=keywords;this.open=open;this.available=available;
        }
    }
    private final Activity a;
    private final Ui.Palette colors;
    private final LinearLayout host, sections, results;
    private final LinearLayout[] groups=new LinearLayout[CATEGORIES.length];
    private final TextView[] chips=new TextView[CATEGORIES.length], headers=new TextView[CATEGORIES.length];
    private final List<Row> index=new ArrayList<>();
    private final EditText search;
    private final TextView clear;
    private static final int ALL_TABS=(1<<CATEGORIES.length)-1;
    private int openMask;
    private Runnable topResult;
    SettingsFinder(Activity a,LinearLayout host,Ui.Palette colors,Bundle saved){
        this.a=a;this.host=host;this.colors=colors;
        int old=saved==null?0:Math.max(-1,Math.min(CATEGORIES.length-1,saved.getInt("settingsTab",0)));
        openMask=saved==null?1:saved.getInt("settingsOpenMask",old<0?0:1<<old)&ALL_TABS;
        host.setFocusableInTouchMode(true);
        search=new EditText(a);
        search.setSingleLine(true);
        search.setSaveEnabled(false);
        search.setHint("Search EdgeSwitch settings");
        search.setTextSize(16);
        search.setTextColor(colors.text);search.setHintTextColor(colors.sub);
        search.setMinimumHeight(Ui.dp(a,52));
        search.setPadding(Ui.dp(a,16),0,Ui.dp(a,16),0);
        search.setBackground(Ui.shape(a,colors.panel,24));
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                |EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        LinearLayout searchRow=new LinearLayout(a);
        searchRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        searchRow.addView(search,new LinearLayout.LayoutParams(0,-2,1f));
        clear=Ui.action(a,"×",false,colors);
        clear.setContentDescription("Clear settings search");
        clear.setMinWidth(Ui.dp(a,48));
        clear.setPadding(0,0,0,0);
        LinearLayout.LayoutParams clearParams=new LinearLayout.LayoutParams(Ui.dp(a,48),-2);
        clearParams.leftMargin=Ui.dp(a,6);
        searchRow.addView(clear,clearParams);
        clear.setOnClickListener(v->clearSearch());
        Ui.place(a,host,searchRow,16);
        LinearLayout actions=new LinearLayout(a);
        TextView collapse=Ui.action(a,"Collapse all tabs",false,colors);
        TextView expand=Ui.action(a,"Expand all tabs",false,colors);
        collapse.setMinWidth(0);expand.setMinWidth(0);
        collapse.setPadding(Ui.dp(a,6),0,Ui.dp(a,6),0);
        expand.setPadding(Ui.dp(a,6),0,Ui.dp(a,6),0);
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-2,1f);
        left.rightMargin=Ui.dp(a,8);
        actions.addView(collapse,left);
        actions.addView(expand,new LinearLayout.LayoutParams(0,-2,1f));
        collapse.setOnClickListener(v->{clearSearch();setExpanded(0);});
        expand.setOnClickListener(v->{clearSearch();setExpanded(ALL_TABS);});
        Ui.place(a,host,actions,8);
        sections=vertical(a);
        results=vertical(a);
        HorizontalScrollView strip=new HorizontalScrollView(a);
        strip.setHorizontalScrollBarEnabled(false);
        LinearLayout tabs=new LinearLayout(a);
        strip.addView(tabs);
        Ui.place(a,sections,strip,10);
        for(int i=0;i<CATEGORIES.length;i++){
            final int which=i;
            chips[i]=Ui.action(a,CATEGORIES[i],false,colors);
            chips[i].setSingleLine(true);
            chips[i].setPadding(Ui.dp(a,14),0,Ui.dp(a,14),0);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);
            p.rightMargin=Ui.dp(a,6);tabs.addView(chips[i],p);
            chips[i].setOnClickListener(v->{
                setExpanded(openMask^(1<<which));
                if((openMask&(1<<which))!=0) headers[which].requestRectangleOnScreen(
                        new Rect(0,0,headers[which].getWidth(),headers[which].getHeight()),false);
            });
        }
        for(int i=0;i<CATEGORIES.length;i++){
            final int which=i;
            TextView h=headers[i]=Ui.action(a,"",false,colors);
            h.setGravity(android.view.Gravity.CENTER_VERTICAL|android.view.Gravity.START);
            h.setPadding(Ui.dp(a,16),0,Ui.dp(a,16),0);
            h.setAccessibilityHeading(true);
            h.setOnClickListener(v->setExpanded(openMask^(1<<which)));
            Ui.place(a,sections,h,8);
            groups[i]=vertical(a);
            groups[i].setPadding(Ui.dp(a,10),0,Ui.dp(a,10),Ui.dp(a,8));
            groups[i].setBackground(Ui.shape(a,colors.panel,20));
            Ui.place(a,sections,groups[i],4);
        }
        Ui.place(a,host,sections,0);
        Ui.place(a,host,results,6);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){refresh();}
            public void afterTextChanged(Editable e){}
        });
        search.setOnEditorActionListener((v,id,event)->{
            if(id!=EditorInfo.IME_ACTION_SEARCH||topResult==null)return false;
            topResult.run();return true;
        });
        if(saved!=null)search.setText(saved.getString("settingsQuery",""));
        host.requestFocus();
    }
    void place(View view,int tab){ groups[tab].addView(view); }
    void add(View view,int tab,String label,String words){index.add(new Row(view,tab,label,words,null));}
    void add(View parent,int tab,String label,String words,Open open){index.add(new Row(parent,tab,label,words,open));}
    void addWhen(View parent,int tab,String label,String words,Open open,java.util.function.BooleanSupplier available){
        index.add(new Row(parent,tab,label,words,open,available));
    }
    void finish(){setExpanded(openMask);refresh();}
    void openNamed(String name){
        for(Row row:index)if(row.name.equals(name)&&row.available.getAsBoolean()){
            select(row);return;
        }
    }
    boolean back(){
        if(search.length()==0)return false;
        clearSearch();return true;
    }
    void save(Bundle state){
        state.putString("settingsQuery",search.getText().toString());
        state.putInt("settingsOpenMask",openMask);
    }
    private void clearSearch(){
        hideKeyboard();search.setText("");host.requestFocus();
    }
    private void hideKeyboard(){
        InputMethodManager ime=a.getSystemService(InputMethodManager.class);
        if(ime!=null)ime.hideSoftInputFromWindow(search.getWindowToken(),0);
    }
    private void setExpanded(int mask){
        openMask=mask&ALL_TABS;
        for(int i=0;i<groups.length;i++){
            boolean expanded=(openMask&(1<<i))!=0;
            groups[i].setVisibility(expanded?View.VISIBLE:View.GONE);
            headers[i].setText(CATEGORIES[i]+(expanded?"   ⌃":"   ⌄"));
            headers[i].setContentDescription(CATEGORIES[i]+(expanded?", expanded":", collapsed"));
            chips[i].setSelected(expanded);
            chips[i].setTextColor(expanded?colors.onAccent:colors.onContainer);
            chips[i].setBackground(Ui.shape(a,expanded?colors.accent:colors.container,22));
        }
    }
    void refresh(){
        String query=SettingsMatch.normal(search.getText().toString());
        boolean typing=!query.isEmpty();
        clear.setVisibility(typing?View.VISIBLE:View.GONE);
        results.removeAllViews();
        sections.setVisibility(typing?View.GONE:View.VISIBLE);
        results.setVisibility(typing?View.VISIBLE:View.GONE);
        topResult=null;
        if(!typing)return;
        ArrayList<Row> found=new ArrayList<>();
        for(Row row:index)if(row.available.getAsBoolean()&&localVisible(row.view)
                &&SettingsMatch.score(query,row.name,row.keywords)>=0)found.add(row);
        found.sort((x,y)->Integer.compare(SettingsMatch.score(query,y.name,y.keywords),
                SettingsMatch.score(query,x.name,x.keywords)));
        if(found.isEmpty()){
            Ui.place(a,results,Ui.label(a,"No matching EdgeSwitch settings.",15,colors.sub),8);
            return;
        }
        for(Row row:found){
            LinearLayout item=vertical(a);
            int pad=Ui.dp(a,13);item.setPadding(pad,pad,pad,pad);
            item.setMinimumHeight(Ui.dp(a,52));
            item.setBackground(Ui.shape(a,colors.container,18));
            TextView title=Ui.label(a,row.name,16,colors.onContainer);Ui.emphasize(title);
            Ui.place(a,item,title,0);
            String parent=row.open!=null&&row.view instanceof TextView
                    ?((TextView)row.view).getText().toString():"";
            Ui.place(a,item,Ui.label(a,CATEGORIES[row.tab]+(parent.isEmpty()?"":" › "+parent),13,colors.onContainer),2);
            Runnable click=()->select(row);
            item.setOnClickListener(v->click.run());
            if(topResult==null)topResult=click;
            Ui.place(a,results,item,6);
        }
    }
    private void select(Row row){
        if(!row.available.getAsBoolean()){refresh();return;}
        hideKeyboard();
        if(row.open!=null){host.requestFocus();row.open.go(row.name);return;}
        clearSearch();
        setExpanded(openMask|(1<<row.tab));
        reveal(row.view,colors);
    }
    private static boolean localVisible(View v){return v.getVisibility()==View.VISIBLE;}
    static void launch(Activity a,Class<?> type,String target){
        Intent i=new Intent(a,type);
        if(target!=null)i.putExtra(TARGET,target);
        a.startActivity(i);
    }
    static void reveal(Activity a,View root){
        String target=a.getIntent().getStringExtra(TARGET);
        if(target==null)return;
        if(reveal(root,target))a.getIntent().removeExtra(TARGET);
    }
    static boolean reveal(View root,String target){
        View v=find(root,target);
        if(v==null)return false;
        reveal(v,new Ui.Palette(v.getContext()));
        return true;
    }
    private static View find(View root,String target){
        if(target==null||root.getVisibility()!=View.VISIBLE)return null;
        String want=SettingsMatch.normal(target);
        return want.isEmpty()?null:findNormal(root,want);
    }
    private static View findNormal(View root,String want){
        if(root.getVisibility()!=View.VISIBLE)return null;
        if(root instanceof TextView){
            TextView text=(TextView)root;
            String label=SettingsMatch.normal(text.getText().toString());
            CharSequence description=text.getContentDescription();
            if(label.equals(want)||label.startsWith(want+" ")
                    ||want.equals("shizuku access")&&label.equals("set up shizuku for freezer")
                    ||want.equals("start shortcut capture")&&label.equals("choose edgeswitch shortcut capture")
                    ||want.equals("import on power connection")&&label.equals("turn off import on power connection")
                    ||want.equals("timed imports")&&label.endsWith("timed imports")
                    ||description!=null&&SettingsMatch.normal(description.toString()).equals(want))return root;
        }
        if(root instanceof ViewGroup){
            ViewGroup parents=(ViewGroup)root;
            for(int i=0;i<parents.getChildCount();i++){
                View match=findNormal(parents.getChildAt(i),want);
                if(match!=null)return match;
            }
        }
        return null;
    }
    private static void reveal(View view,Ui.Palette c){
        view.post(()->{
            if(!view.isShown())return;
            view.requestRectangleOnScreen(new Rect(0,0,view.getWidth(),view.getHeight()),false);
            final android.graphics.drawable.Drawable old=view.getForeground();
            android.graphics.drawable.GradientDrawable ring=new android.graphics.drawable.GradientDrawable();
            ring.setColor(android.graphics.Color.TRANSPARENT);
            ring.setCornerRadius(Ui.dp(view.getContext(),12));
            ring.setStroke(Ui.dp(view.getContext(),2),c.accent);
            view.setForeground(ring);
            view.postDelayed(()->{if(view.getForeground()==ring)view.setForeground(old);},1700);
        });
    }
    private static LinearLayout vertical(Activity a){
        LinearLayout l=new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
}
