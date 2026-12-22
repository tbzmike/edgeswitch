package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.app.AlertDialog;
import android.view.HapticFeedbackConstants;
import android.view.WindowManager;
import org.json.JSONArray;
import org.json.JSONObject;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Standalone offline calculator launched through the configured handle action. */
public final class CalculatorActivity extends Activity {
    private static final String[][] KEYS={
            {"sin","cos","tan","log","ln"},
            {"sqrt","^","π","e","!"},
            {"AC","(",")","⌫"},
            {"7","8","9","÷"},
            {"4","5","6","×"},
            {"1","2","3","−"},
            {"±","0",".","+"},
            {"%","="}
    };
    private final Calculator calculator=new Calculator();
    private TextView previous, display;
    private HorizontalScrollView displayScroll;
    private Button copy, fraction, angle;
    private boolean explicitlyClosed;
    private SharedPreferences data;
    private static final int HISTORY_LIMIT=200;
    private Ui.Palette colors;

    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        data=getSharedPreferences("floating_calculator",MODE_PRIVATE);
        calculator.fractions=data.getBoolean("fractions",false);
        calculator.radians=data.getBoolean("radians",false);
        calculator.lastRadians=data.getBoolean("lastRadians",false);
        calculator.expression=data.getString("expression","");
        calculator.lastExpression=data.getString("lastExpression","");
        calculator.error=data.getString("error","");
        calculator.evaluated=data.getBoolean("evaluated",false);
        if(state!=null){
            calculator.expression=state.getString("expression","");
            calculator.lastExpression=state.getString("lastExpression","");
            calculator.error=state.getString("error","");
            calculator.evaluated=state.getBoolean("evaluated");
            calculator.fractions=state.getBoolean("fractions");calculator.radians=state.getBoolean("radians");calculator.lastRadians=state.getBoolean("lastRadians");
        }
        colors=new Ui.Palette(this);
        ScrollView page=new ScrollView(this);
        page.setFillViewport(false);
        page.setBackground(Ui.shape(this,colors.bg,20));
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        setFinishOnTouchOutside(true);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int spacing=dp(14);
        body.setPadding(spacing,spacing,spacing,spacing);
        page.addView(body);
        LinearLayout heading=row();
        TextView title=Ui.label(this,"Calculator",23,colors.text);
        title.setAccessibilityHeading(true);
        heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Button hide=button("−","Minimize calculator",false,true);
        hide.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);finish();});
        heading.addView(hide,new LinearLayout.LayoutParams(dp(48),dp(48)));
        Button close=button("×","Close calculator",false,false);
        close.setTextSize(14);
        close.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);explicitlyClosed=true;calculator.clear();saveSession();finish();});
        heading.addView(close,new LinearLayout.LayoutParams(-2,dp(48)));
        body.addView(heading);
        LinearLayout controls=row();
        fraction=button("Decimal","Fraction or decimal",false,true);
        fraction.setTextSize(14);
        fraction.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);calculator.toggleFractions();render();saveSession();});
        angle=button("DEG","Degrees or radians",false,true);
        angle.setTextSize(14);
        angle.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);calculator.radians=!calculator.radians;render();saveSession();});
        Button history=button("History","Calculation history",false,true);
        history.setTextSize(14);
        history.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);showHistory();});
        for(Button b:new Button[]{fraction,angle,history}){
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(44),1);lp.setMargins(dp(2),dp(2),dp(2),dp(4));controls.addView(b,lp);
        }
        body.addView(controls);

        LinearLayout screen=new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackground(Ui.shape(this,colors.surface,16));
        screen.setPadding(dp(12),dp(6),dp(12),dp(6));
        LinearLayout.LayoutParams screenSize=new LinearLayout.LayoutParams(-1,-2);
        screenSize.bottomMargin=dp(8);
        body.addView(screen,screenSize);
        previous=Ui.label(this,"",15,colors.sub);
        previous.setGravity(Gravity.END);
        previous.setMaxLines(1);
        previous.setEllipsize(TextUtils.TruncateAt.START);
        screen.addView(previous,new LinearLayout.LayoutParams(-1,-2));
        displayScroll=new HorizontalScrollView(this);
        displayScroll.setFillViewport(true);
        displayScroll.setHorizontalScrollBarEnabled(false);
        display=Ui.label(this,"",30,colors.text);
        display.setSingleLine(true);
        display.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        display.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        displayScroll.addView(display,new HorizontalScrollView.LayoutParams(-2,dp(50)));
        screen.addView(displayScroll,new LinearLayout.LayoutParams(-1,-2));

        for(String[] keys:KEYS){
            LinearLayout line=row();
            for(String label:keys){
                boolean primary=label.equals("=");
                boolean number=label.length()==1&&label.charAt(0)>='0'&&label.charAt(0)<='9';
                String visual=label.equals("sqrt")?"√":label.equals("^")?"xʸ":label;
                Button key=button(visual,description(label),primary,!number&&!label.equals("."));
                if(keys.length==5)key.setTextSize(16);
                LinearLayout.LayoutParams weight=new LinearLayout.LayoutParams(0,dp(44),primary?3:1);
                weight.leftMargin=dp(2);
                weight.rightMargin=dp(2);
                line.addView(key,weight);
                key.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);press(label);});
            }
            LinearLayout.LayoutParams rowSize=new LinearLayout.LayoutParams(-1,-2);
            rowSize.bottomMargin=dp(4);
            body.addView(line,rowSize);
        }
        copy=button("Copy result","Copy result",false,true);
        copy.setTextSize(15);
        copy.setOnClickListener(v->copyResult());
        body.addView(copy,new LinearLayout.LayoutParams(-1,dp(48)));
        setContentView(page);
        // A genuine dialog-sized Activity, not a fullscreen transparent Activity.
        configureWindow();
        render();
    }

    private static String description(String key){
        switch(key){
            case "AC":return "Clear all";
            case "⌫":return "Delete last character";
            case "±":return "Change sign";
            case "(":return "Open parenthesis";
            case ")":return "Close parenthesis";
            case ".":return "Decimal point";
            case "%":return "Percent";
            case "÷":return "Divide";
            case "sqrt":return "Square root";
            case "^":return "Power";
            case "!":return "Factorial";
            case "π":return "Pi";
            case "×":return "Multiply";
            case "−":return "Minus";
            case "+":return "Plus";
            case "=":return "Equals";
            default:return key;
        }
    }

    private void press(String key){
        boolean previouslyEvaluated=calculator.evaluated;
        calculator.key(key);
        if("=".equals(key)&&!previouslyEvaluated&&calculator.evaluated)rememberCalculation();
        render();
        saveSession();
    }

    private void render(){
        fraction.setText(calculator.fractions?"Fraction":"Decimal");
        angle.setText(calculator.radians?"RAD":"DEG");
        previous.setText(!calculator.error.isEmpty()?calculator.error:calculator.lastExpression);
        display.setText(calculator.expression.isEmpty()?"0":calculator.expression);
        copy.setEnabled(calculator.evaluated);
        copy.setAlpha(calculator.evaluated?1f:.56f);
        displayScroll.post(()->displayScroll.scrollTo(display.getWidth(),0));
    }

    private void copyResult(){
        if(!calculator.evaluated)return;
        ClipboardManager clipboard=getSystemService(ClipboardManager.class);
        if(clipboard==null)return;
        copy.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        clipboard.setPrimaryClip(ClipData.newPlainText("Calculator result",calculator.expression.replace('−','-')));
        if(Build.VERSION.SDK_INT<33)Toast.makeText(this,"Result copied",Toast.LENGTH_SHORT).show();
    }

    private LinearLayout row(){
        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private Button button(String label,String description,boolean primary,boolean operator){
        Button button=new Button(this);
        button.setText(label);
        button.setContentDescription(description);
        button.setAllCaps(false);
        button.setSingleLine(true);
        button.setTextSize(19);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(dp(6),0,dp(6),0);
        button.setTextColor(primary?colors.onAccent:operator?colors.onContainer:colors.text);
        int fill=primary?colors.accent:operator?colors.container:colors.panel;
        button.setStateListAnimator(null);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(colors.night?0x30ffffff:0x26000000),
                Ui.shape(this,fill,12),Ui.shape(this,Color.WHITE,12)));
        return button;
    }

    @Override public boolean onKeyDown(int code,KeyEvent event){
        // Keep Enter/Space while a key is focused available for keyboard/D-pad click.
        if(code==KeyEvent.KEYCODE_NUMPAD_ENTER){press("=");return true;}
        if(code==KeyEvent.KEYCODE_DEL){press("⌫");return true;}
        char ch=(char)event.getUnicodeChar();
        if((ch>='0'&&ch<='9')||"()+.%=".indexOf(ch)>=0){press(String.valueOf(ch));return true;}
        if(ch=='-'){press("−");return true;}
        if(ch=='*'){press("×");return true;}
        if(ch=='/'){press("÷");return true;}
        return super.onKeyDown(code,event);
    }

    @Override protected void onSaveInstanceState(Bundle state){
        state.putString("expression",calculator.expression);
        state.putString("lastExpression",calculator.lastExpression);
        state.putString("error",calculator.error);
        state.putBoolean("evaluated",calculator.evaluated);
        state.putBoolean("fractions",calculator.fractions);state.putBoolean("radians",calculator.radians);state.putBoolean("lastRadians",calculator.lastRadians);
        super.onSaveInstanceState(state);
    }

    private void configureWindow(){
        android.graphics.Rect bounds;
        int insetX=0,insetY=0;
        if(Build.VERSION.SDK_INT>=30){
            android.view.WindowMetrics metrics=getWindowManager().getMaximumWindowMetrics();
            bounds=metrics.getBounds();
            android.graphics.Insets edges=metrics.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            insetX=edges.left+edges.right;insetY=edges.top+edges.bottom;
        }else{
            android.util.DisplayMetrics dm=new android.util.DisplayMetrics();
            getWindowManager().getDefaultDisplay().getMetrics(dm);
            bounds=new android.graphics.Rect(0,0,dm.widthPixels,dm.heightPixels);
        }
        int width=Math.min(dp(540),Math.max(dp(180),bounds.width()-insetX-dp(24)));
        int height=Math.max(dp(180),bounds.height()-insetY-dp(36));
        // WRAP_CONTENT when it fits; bound short displays and allow vertical scrolling.
        getWindow().setLayout(width,Math.min(height,dp(680)));
        getWindow().setGravity(Gravity.CENTER);
    }

    @Override public void onBackPressed(){finish();}
    @Override protected void onPause(){saveSession();super.onPause();}
    private void saveSession(){
        SharedPreferences.Editor e=data.edit().putBoolean("fractions",calculator.fractions).putBoolean("radians",calculator.radians);
        if(explicitlyClosed)e.remove("expression").remove("lastExpression").remove("error").remove("evaluated").remove("lastRadians");
        else e.putString("expression",calculator.expression).putString("lastExpression",calculator.lastExpression)
                .putString("error",calculator.error).putBoolean("evaluated",calculator.evaluated).putBoolean("lastRadians",calculator.lastRadians);
        e.apply();
    }

    private JSONArray history(){
        try{return new JSONArray(data.getString("history","[]"));}catch(Exception malformed){return new JSONArray();}
    }
    private void rememberCalculation(){
        try{
            JSONArray last=history(),next=new JSONArray();
            JSONObject entry=new JSONObject().put("expression",calculator.lastExpression)
                    .put("result",calculator.expression).put("radians",calculator.lastRadians)
                    .put("time",System.currentTimeMillis());
            next.put(entry);
            for(int i=0;i<Math.min(last.length(),HISTORY_LIMIT-1);i++){JSONObject row=last.optJSONObject(i);if(row!=null)next.put(row);}
            data.edit().putString("history",next.toString()).apply();
        }catch(org.json.JSONException ignored){}
    }
    private AlertDialog.Builder historyDialog(){
        return new AlertDialog.Builder(this,colors.night?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert);
    }
    private void showHistory(){
        JSONArray list=history();
        if(list.length()==0){historyDialog().setTitle("Calculation history").setMessage("No calculations yet.").setPositiveButton("Done",null).show();return;}
        String[] rows=new String[list.length()];
        for(int i=0;i<rows.length;i++){
            JSONObject item=list.optJSONObject(i);
            rows[i]=item==null?"":item.optString("expression")+" "+item.optString("result");
        }
        historyDialog().setTitle("Calculation history")
                .setItems(rows,(dialog,index)->{
                    JSONObject chosen=list.optJSONObject(index);
                    if(chosen==null)return;
                    calculator.clear();calculator.lastExpression=chosen.optString("expression");
                    calculator.expression=chosen.optString("result");calculator.lastRadians=chosen.optBoolean("radians");
                    calculator.evaluated=true;render();saveSession();
                }).setPositiveButton("Done",null)
                .setNeutralButton("Clear history",(d,w)->historyDialog().setTitle("Clear calculation history?")
                    .setMessage("Your current calculation will stay.").setNegativeButton("Cancel",null)
                    .setPositiveButton("Clear",(dd,ww)->data.edit().remove("history").apply()).show()).show();
    }

    private int dp(int size){return Ui.dp(this,size);}
}
