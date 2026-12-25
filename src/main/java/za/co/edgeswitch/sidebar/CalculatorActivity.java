package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CursorAdapter;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Two independent offline calculator workspaces in one floating dialog. */
public final class CalculatorActivity extends Activity {
    private static final String[][] SIMPLE={
            {"AC","(",")","⌫"},{"7","8","9","÷"},{"4","5","6","×"},
            {"1","2","3","−"},{"±","0",".","+"},{"%","="}
    };
    private static final String[][] SCIENTIFIC={{"sin","cos","tan","log","ln"},{"sqrt","^","π","e","!"}};
    private static final class Session {
        final Calculator calc=new Calculator();
        long resumeId=-1;
        String recalledResult="";
        boolean scientific;
    }
    private final Session[] sessions={new Session(),new Session()};
    private int active;
    private boolean historyOpen,explicitlyClosed;
    private SharedPreferences data;
    private CalculatorHistory archive;
    private Ui.Palette colors;
    private GestureLayout root;
    private LinearLayout heading,controls,historyPanel,screen,science;
    private TextView title,previous,display,preview;
    private ScrollView keypadScroll;
    private HorizontalScrollView displayScroll;
    private Button fraction,angle,scientific,switcher,historyButton,copy;
    private ListView historyList;
    private CursorAdapter historyAdapter;
    private Cursor historyCursor;
    private int maxHeight;
    private Session session(){return sessions[active];}
    private Calculator calc(){return session().calc;}
    private static String prefix(int slot){return slot==0?"":"second_";}

    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        data=getSharedPreferences("floating_calculator",MODE_PRIVATE);
        for(int i=0;i<sessions.length;i++)restoreSession(i);
        active=CalculatorHistoryPolicy.slot(data.getInt("active_slot",0));
        if(state!=null){
            active=CalculatorHistoryPolicy.slot(state.getInt("active_slot",active));
            historyOpen=state.getBoolean("history_open");
            sessions[0].scientific=state.getBoolean("science_0");
            sessions[1].scientific=state.getBoolean("science_1");
        }
        archive=new CalculatorHistory(this);
        try{archive.initialize(data,System.currentTimeMillis());}
        catch(RuntimeException unavailable){Toast.makeText(this,"Calculator history unavailable",Toast.LENGTH_SHORT).show();}
        colors=new Ui.Palette(this);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        setFinishOnTouchOutside(true);
        buildViews();
        render();
        setHistory(historyOpen);
    }

    private void restoreSession(int slot){
        Session session=sessions[slot];
        Calculator c=session.calc;
        String p=prefix(slot);
        c.fractions=data.getBoolean(p+"fractions",false);
        c.radians=data.getBoolean(p+"radians",false);
        c.lastRadians=data.getBoolean(p+"lastRadians",false);
        c.expression=data.getString(p+"expression","");
        c.lastExpression=data.getString(p+"lastExpression","");
        c.error=data.getString(p+"error","");
        c.evaluated=data.getBoolean(p+"evaluated",false);
        session.resumeId=data.getLong(p+"resume_id",-1);
        session.recalledResult=data.getString(p+"recalled_result","");
    }

    private void buildViews(){
        root=new GestureLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12),dp(10),dp(12),dp(10));
        root.setBackground(Ui.shape(this,colors.bg,20));
        heading=row();
        title=Ui.label(this,"Calculator 1",20,colors.text);
        title.setAccessibilityHeading(true);
        heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        switcher=button("2","Switch calculator",false,true);
        switcher.setTextSize(14);
        switcher.setOnClickListener(v->{haptic(v);switchCalculator(1-active);});
        heading.addView(switcher,new LinearLayout.LayoutParams(dp(42),dp(45)));
        Button hide=button("−","Minimize calculator",false,true);
        hide.setOnClickListener(v->{haptic(v);finish();});
        heading.addView(hide,new LinearLayout.LayoutParams(dp(42),dp(45)));
        Button close=button("×","Close calculator",false,false);
        close.setOnClickListener(v->{haptic(v);explicitlyClosed=true;calc().clear();session().resumeId=-1;session().recalledResult="";
            session().scientific=false;saveSession();finish();});
        heading.addView(close,new LinearLayout.LayoutParams(dp(42),dp(45)));
        root.addView(heading,new LinearLayout.LayoutParams(-1,-2));

        controls=row();
        fraction=button("Decimal","Fraction or decimal",false,true);
        fraction.setTextSize(13);
        fraction.setOnClickListener(v->{haptic(v);calc().toggleFractions();if(calc().evaluated&&session().resumeId>0)rememberCalculation();render();saveSession();});
        scientific=button("Scientific","Scientific calculator",false,true);
        scientific.setTextSize(13);
        scientific.setOnClickListener(v->{haptic(v);session().scientific=!session().scientific;
            render();configureWindow();saveSession();});
        historyButton=button("History","Calculation history",false,true);
        historyButton.setTextSize(13);
        historyButton.setOnClickListener(v->{haptic(v);setHistory(!historyOpen);});
        for(Button b:new Button[]{fraction,scientific,historyButton}){
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(42),1);
            lp.setMargins(dp(2),dp(2),dp(2),dp(4));controls.addView(b,lp);
        }
        root.addView(controls,new LinearLayout.LayoutParams(-1,-2));

        historyPanel=new LinearLayout(this);
        historyPanel.setOrientation(LinearLayout.VERTICAL);
        historyPanel.setBackground(Ui.shape(this,colors.surface,16));
        historyPanel.setPadding(dp(6),dp(4),dp(6),dp(4));
        LinearLayout historyHeading=row();
        TextView label=Ui.label(this,"Calculation history",15,colors.text);
        label.setAccessibilityHeading(true);historyHeading.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        Button clear=button("Clear history","Clear calculation history",false,true);
        clear.setTextSize(12);clear.setOnClickListener(v->confirmClear());
        historyHeading.addView(clear,new LinearLayout.LayoutParams(-2,dp(36)));
        Button done=button("Done","Hide calculation history",false,true);
        done.setTextSize(12);done.setOnClickListener(v->setHistory(false));
        historyHeading.addView(done,new LinearLayout.LayoutParams(-2,dp(36)));
        historyPanel.addView(historyHeading,new LinearLayout.LayoutParams(-1,-2));
        historyList=new ListView(this);
        historyList.setDivider(new android.graphics.drawable.ColorDrawable(colors.panel));
        historyList.setDividerHeight(dp(1));
        TextView empty=Ui.label(this,"No calculations yet.",14,colors.sub);
        empty.setGravity(Gravity.CENTER);
        android.widget.FrameLayout historyContent=new android.widget.FrameLayout(this);
        historyContent.addView(historyList,new android.widget.FrameLayout.LayoutParams(-1,-1));
        historyContent.addView(empty,new android.widget.FrameLayout.LayoutParams(-1,-1));
        historyList.setEmptyView(empty);
        historyPanel.addView(historyContent,new LinearLayout.LayoutParams(-1,0,1));
        historyList.setOnItemClickListener((parent,view,pos,id)->recall(id,pos));
        root.addView(historyPanel,new LinearLayout.LayoutParams(-1,dp(220)));
        historyPanel.setVisibility(View.GONE);

        keypadScroll=new ScrollView(this);keypadScroll.setFillViewport(false);
        keypadScroll.setVerticalScrollBarEnabled(false);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        keypadScroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        root.addView(keypadScroll,new LinearLayout.LayoutParams(-1,0,1));
        screen=new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackground(Ui.shape(this,colors.surface,16));
        screen.setPadding(dp(12),dp(6),dp(12),dp(6));
        LinearLayout.LayoutParams screenSize=new LinearLayout.LayoutParams(-1,-2);screenSize.bottomMargin=dp(6);
        body.addView(screen,screenSize);
        previous=Ui.label(this,"",14,colors.sub);previous.setGravity(Gravity.END);
        previous.setMaxLines(2);previous.setEllipsize(TextUtils.TruncateAt.START);
        screen.addView(previous,new LinearLayout.LayoutParams(-1,-2));
        displayScroll=new HorizontalScrollView(this);
        displayScroll.setFillViewport(true);displayScroll.setHorizontalScrollBarEnabled(false);
        display=Ui.label(this,"",30,colors.text);display.setSingleLine(true);
        display.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        display.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        displayScroll.addView(display,new HorizontalScrollView.LayoutParams(-2,dp(48)));
        screen.addView(displayScroll,new LinearLayout.LayoutParams(-1,-2));
        preview=Ui.label(this,"",14,colors.sub);preview.setGravity(Gravity.END);
        preview.setMaxLines(1);preview.setEllipsize(TextUtils.TruncateAt.START);
        screen.addView(preview,new LinearLayout.LayoutParams(-1,-2));

        science=new LinearLayout(this);science.setOrientation(LinearLayout.VERTICAL);
        LinearLayout angleRow=row();
        angle=button("DEG","Degrees or radians",false,true);angle.setTextSize(13);
        angle.setOnClickListener(v->{haptic(v);calc().radians=!calc().radians;render();saveSession();});
        angleRow.addView(angle,new LinearLayout.LayoutParams(-1,dp(36)));
        science.addView(angleRow);
        addKeys(science,SCIENTIFIC);
        body.addView(science,new LinearLayout.LayoutParams(-1,-2));
        addKeys(body,SIMPLE);
        copy=button("Copy result","Copy result",false,true);copy.setTextSize(14);
        copy.setOnClickListener(v->copyResult());
        body.addView(copy,new LinearLayout.LayoutParams(-1,dp(42)));
        setContentView(root);
    }

    private void addKeys(LinearLayout panel,String[][] rows){
        for(String[] keys:rows){
            LinearLayout line=row();
            for(String label:keys){
                boolean primary=label.equals("=");
                boolean number=label.length()==1&&label.charAt(0)>='0'&&label.charAt(0)<='9';
                String visual=label.equals("sqrt")?"√":label.equals("^")?"xʸ":label;
                Button key=button(visual,description(label),primary,!number&&!label.equals("."));
                if(keys.length==5)key.setTextSize(16);
                LinearLayout.LayoutParams weight=new LinearLayout.LayoutParams(0,dp(44),primary?3:1);
                weight.setMargins(dp(2),0,dp(2),0);line.addView(key,weight);
                key.setOnClickListener(v->{haptic(v);press(label);});
            }
            LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,-2);size.bottomMargin=dp(4);
            panel.addView(line,size);
        }
    }

    private static String description(String key){
        switch(key){
            case "AC":return "Clear all";case "⌫":return "Delete last character";case "±":return "Change sign";
            case "(":return "Open parenthesis";case ")":return "Close parenthesis";case ".":return "Decimal point";
            case "%":return "Percent";case "÷":return "Divide";case "sqrt":return "Square root";case "^":return "Power";
            case "!":return "Factorial";case "π":return "Pi";case "×":return "Multiply";case "−":return "Minus";
            case "+":return "Plus";case "=":return "Equals";default:return key;
        }
    }

    private void press(String key){
        Calculator c=calc();
        Session session=session();
        boolean wasEvaluated=c.evaluated;
        // Clearing or starting a new expression detaches from the recalled history row.
        if("AC".equals(key)||(wasEvaluated&&key.length()==1&&"0123456789.(πe".contains(key))){
            session.resumeId=-1;session.recalledResult="";
        }
        c.key(key);
        if(!"=".equals(key))session.recalledResult="";
        if("=".equals(key)&&!wasEvaluated&&c.evaluated){
            rememberCalculation();
            session.recalledResult="";
        }
        render();saveSession();
    }
    private void rememberCalculation(){
        Session session=session();
        Calculator c=session.calc;
        try{
            long id=archive.record(active,session.resumeId,c.lastExpression,c.expression,
                    c.lastRadians,c.fractions,System.currentTimeMillis());
            if(session.resumeId>0)session.resumeId=id;
            if(historyOpen)refreshHistory();
        }catch(RuntimeException failure){Toast.makeText(this,"Calculation completed, but history could not be saved",Toast.LENGTH_SHORT).show();}
    }

    private void render(){
        Calculator c=calc();
        title.setText("Calculator "+(active+1));
        switcher.setText(active==0?"2":"1");
        switcher.setContentDescription("Switch to Calculator "+(active==0?"2":"1"));
        fraction.setText(c.fractions?"Fraction":"Decimal");
        angle.setText(c.radians?"RAD":"DEG");
        scientific.setText(session().scientific?"Basic":"Scientific");
        scientific.setContentDescription(session().scientific?"Basic calculator":"Scientific calculator");
        science.setVisibility(session().scientific?View.VISIBLE:View.GONE);
        previous.setText(!c.error.isEmpty()?c.error:c.lastExpression);
        previous.setVisibility(previous.getText().length()==0?View.GONE:View.VISIBLE);
        display.setText(c.expression.isEmpty()?"0":c.expression);
        preview.setText(!c.evaluated&&!session().recalledResult.isEmpty()?"Saved result: "+session().recalledResult:"");
        preview.setVisibility(preview.getText().length()==0?View.GONE:View.VISIBLE);
        copy.setEnabled(c.evaluated);copy.setAlpha(c.evaluated?1f:.56f);
        displayScroll.post(()->displayScroll.scrollTo(display.getWidth(),0));
    }

    private void switchCalculator(int target){
        if(active==target)return;
        saveSession();active=CalculatorHistoryPolicy.slot(target);
        render();
        if(historyOpen)refreshHistory();
        configureWindow();saveSession();
    }

    private void setHistory(boolean show){
        historyOpen=show;historyPanel.setVisibility(show?View.VISIBLE:View.GONE);
        historyButton.setText(show?"Hide history":"History");
        historyButton.setContentDescription(show?"Hide history panel":"Calculation history");
        if(show)refreshHistory();else closeCursor();
        configureWindow();
    }

    private void refreshHistory(){
        closeCursor();
        try{
            historyCursor=archive.rows(active,System.currentTimeMillis());
            historyAdapter=new CursorAdapter(this,historyCursor,0){
                @Override public View newView(Context ctx,Cursor cursor,ViewGroup parent){
                    LinearLayout row=new LinearLayout(ctx);row.setOrientation(LinearLayout.VERTICAL);
                    row.setPadding(dp(12),dp(10),dp(12),dp(10));
                    TextView when=Ui.label(CalculatorActivity.this,"",12,colors.sub);
                    TextView expression=Ui.label(CalculatorActivity.this,"",17,colors.text);
                    TextView result=Ui.label(CalculatorActivity.this,"",19,colors.text);
                    for(TextView tv:new TextView[]{when,expression,result}){tv.setGravity(Gravity.END);row.addView(tv,new LinearLayout.LayoutParams(-1,-2));}
                    return row;
                }
                @Override public void bindView(View v,Context ctx,Cursor c){
                    LinearLayout row=(LinearLayout)v;
                    long created=c.getLong(5),updated=c.getLong(6);
                    String stamp=created>0?formatTime(created):"Original time unavailable";
                    if(created>0&&updated!=created)stamp+="\nUpdated "+formatTime(updated);
                    ((TextView)row.getChildAt(0)).setText(stamp);
                    ((TextView)row.getChildAt(1)).setText(c.getString(1)+" =");
                    ((TextView)row.getChildAt(2)).setText(c.getString(2));
                    row.setContentDescription(c.getString(1)+" = "+c.getString(2)+", "+stamp);
                }
            };
            historyList.setAdapter(historyAdapter);
        }catch(RuntimeException unavailable){Toast.makeText(this,"Calculator history unavailable",Toast.LENGTH_SHORT).show();}
    }
    private static String formatTime(long stamp){
        return new SimpleDateFormat("EEE, dd MMM yyyy · HH:mm:ss z",Locale.getDefault()).format(new Date(stamp));
    }
    private void closeCursor(){
        if(historyAdapter!=null){historyAdapter.changeCursor(null);historyAdapter=null;}
        else if(historyCursor!=null)historyCursor.close();
        historyCursor=null;
        if(historyList!=null)historyList.setAdapter(null);
    }
    private void recall(long id,int pos){
        if(historyCursor==null||!historyCursor.moveToPosition(pos)||historyCursor.getLong(0)!=id)return;
        Calculator c=calc();Session session=session();
        c.clear();c.expression=historyCursor.getString(1);
        session.recalledResult=historyCursor.getString(2);c.radians=historyCursor.getInt(3)!=0;
        c.fractions=historyCursor.getInt(4)!=0;c.lastRadians=c.radians;
        session.resumeId=id;
        setHistory(false);render();saveSession();
    }
    private void confirmClear(){
        final int slot=active;
        new AlertDialog.Builder(this,colors.night?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert)
                .setTitle("Clear Calculator "+(slot+1)+" history?")
                .setMessage("The current calculation and the other calculator's history will stay.")
                .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{
                    try{closeCursor();archive.clear(slot);sessions[slot].resumeId=-1;sessions[slot].recalledResult="";saveSession();if(historyOpen)refreshHistory();}
                    catch(RuntimeException failure){Toast.makeText(this,"Could not clear history",Toast.LENGTH_SHORT).show();}
                }).show();
    }

    private void copyResult(){
        Calculator c=calc();if(!c.evaluated)return;
        ClipboardManager clipboard=getSystemService(ClipboardManager.class);if(clipboard==null)return;
        haptic(copy);clipboard.setPrimaryClip(ClipData.newPlainText("Calculator result",c.expression.replace('−','-')));
        if(Build.VERSION.SDK_INT<33)Toast.makeText(this,"Result copied",Toast.LENGTH_SHORT).show();
    }
    private void haptic(View v){v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);}
    private LinearLayout row(){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);return row;
    }
    private Button button(String label,String description,boolean primary,boolean operator){
        Button b=new Button(this);b.setText(label);b.setContentDescription(description);b.setAllCaps(false);b.setSingleLine(true);
        b.setTextSize(19);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(6),0,dp(6),0);
        b.setTextColor(primary?colors.onAccent:operator?colors.onContainer:colors.text);
        int fill=primary?colors.accent:operator?colors.container:colors.panel;b.setStateListAnimator(null);
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(colors.night?0x30ffffff:0x26000000),
                Ui.shape(this,fill,12),Ui.shape(this,Color.WHITE,12)));return b;
    }

    @Override public boolean onKeyDown(int code,KeyEvent event){
        if(code==KeyEvent.KEYCODE_NUMPAD_ENTER){press("=");return true;}
        if(code==KeyEvent.KEYCODE_DEL){press("⌫");return true;}
        char ch=(char)event.getUnicodeChar();
        if((ch>='0'&&ch<='9')||"()+.%=".indexOf(ch)>=0){press(String.valueOf(ch));return true;}
        if(ch=='-'){press("−");return true;}if(ch=='*'){press("×");return true;}if(ch=='/'){press("÷");return true;}
        return super.onKeyDown(code,event);
    }
    @Override protected void onSaveInstanceState(Bundle state){
        saveSession();
        state.putInt("active_slot",active);state.putBoolean("history_open",historyOpen);
        state.putBoolean("science_0",sessions[0].scientific);state.putBoolean("science_1",sessions[1].scientific);
        super.onSaveInstanceState(state);
    }
    private void configureWindow(){
        android.graphics.Rect bounds;int insetX=0,insetY=0;
        if(Build.VERSION.SDK_INT>=30){
            android.view.WindowMetrics metrics=getWindowManager().getMaximumWindowMetrics();bounds=metrics.getBounds();
            android.graphics.Insets edges=metrics.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            insetX=edges.left+edges.right;insetY=edges.top+edges.bottom;
        }else{
            android.util.DisplayMetrics dm=new android.util.DisplayMetrics();getWindowManager().getDefaultDisplay().getMetrics(dm);
            bounds=new android.graphics.Rect(0,0,dm.widthPixels,dm.heightPixels);
        }
        int width=Math.min(dp(540),Math.max(dp(180),bounds.width()-insetX-dp(24)));
        maxHeight=Math.max(dp(180),bounds.height()-insetY-dp(36));
        int historyHeight=Math.min(dp(270),Math.max(dp(100),maxHeight/3));
        ViewGroup.LayoutParams params=historyPanel.getLayoutParams();params.height=historyHeight;historyPanel.setLayoutParams(params);
        int desired=dp(session().scientific?650:530)+(historyOpen?historyHeight:0);
        getWindow().setLayout(width,Math.min(maxHeight,desired));getWindow().setGravity(Gravity.CENTER);
    }

    @Override public void onBackPressed(){if(historyOpen)setHistory(false);else finish();}
    @Override protected void onPause(){saveSession();super.onPause();}
    @Override protected void onDestroy(){closeCursor();if(archive!=null)archive.close();super.onDestroy();}
    private void saveSession(){
        if(data==null)return;
        SharedPreferences.Editor e=data.edit().putInt("active_slot",active);
        for(int i=0;i<sessions.length;i++){
            Session s=sessions[i];Calculator c=s.calc;String p=prefix(i);
            e.putBoolean(p+"fractions",c.fractions).putBoolean(p+"radians",c.radians);
            if(explicitlyClosed&&active==i)
                e.remove(p+"expression").remove(p+"lastExpression").remove(p+"error").remove(p+"evaluated").remove(p+"lastRadians")
                        .remove(p+"resume_id").remove(p+"recalled_result");
            else e.putString(p+"expression",c.expression).putString(p+"lastExpression",c.lastExpression)
                    .putString(p+"error",c.error).putBoolean(p+"evaluated",c.evaluated).putBoolean(p+"lastRadians",c.lastRadians)
                    .putLong(p+"resume_id",s.resumeId).putString(p+"recalled_result",s.recalledResult);
        }
        e.apply();
    }
    /** Downward pulls from the expression reveal history; the history list owns its own
     * scroll. Horizontal page changes only consume deliberate, dominant swipes. */
    private final class GestureLayout extends LinearLayout {
        float x,y;boolean fromDisplay,fromHistory,tracking;
        GestureLayout(Context c){super(c);}
        private boolean inside(View v,MotionEvent e){
            if(v==null||!v.isShown())return false;
            android.graphics.Rect r=new android.graphics.Rect();
            if(!v.getLocalVisibleRect(r))return false;int[] loc=new int[2];v.getLocationOnScreen(loc);r.offset(loc[0],loc[1]);
            return r.contains((int)e.getRawX(),(int)e.getRawY());
        }
        @Override public boolean onInterceptTouchEvent(MotionEvent e){
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    tracking=true;x=e.getX();y=e.getY();fromDisplay=inside(screen,e)||inside(heading,e);fromHistory=inside(historyPanel,e);
                    break;
                case MotionEvent.ACTION_MOVE:
                    if(tracking&&CalculatorHistoryPolicy.gesture(e.getX()-x,e.getY()-y,dp(8),fromDisplay,fromHistory,historyOpen,active)!=CalculatorHistoryPolicy.Gesture.NONE)return true;
                    break;
                case MotionEvent.ACTION_CANCEL:case MotionEvent.ACTION_UP:tracking=false;break;
                case MotionEvent.ACTION_POINTER_DOWN:tracking=false;break;
            }
            return super.onInterceptTouchEvent(e);
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(e.getActionMasked()==MotionEvent.ACTION_UP&&tracking){
                CalculatorHistoryPolicy.Gesture gesture=CalculatorHistoryPolicy.gesture(e.getX()-x,e.getY()-y,dp(38),fromDisplay,fromHistory,historyOpen,active);
                tracking=false;
                switch(gesture){
                    case HISTORY_OPEN:haptic(this);setHistory(true);break;
                    case HISTORY_CLOSE:haptic(this);setHistory(false);break;
                    case SECOND:haptic(this);switchCalculator(1);break;
                    case FIRST:haptic(this);switchCalculator(0);break;
                    default:break;
                }
            }else if(e.getActionMasked()==MotionEvent.ACTION_CANCEL||e.getActionMasked()==MotionEvent.ACTION_POINTER_DOWN)tracking=false;
            return true;
        }
        @Override public boolean performClick(){return super.performClick();}
    }
    private int dp(int n){return Ui.dp(this,n);}
}
