package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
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
    private Button copy;
    private Ui.Palette colors;

    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(state!=null){
            calculator.expression=state.getString("expression","");
            calculator.lastExpression=state.getString("lastExpression","");
            calculator.error=state.getString("error","");
            calculator.evaluated=state.getBoolean("evaluated");
        }
        colors=new Ui.Palette(this);
        ScrollView page=new ScrollView(this);
        page.setFillViewport(true);
        page.setBackgroundColor(colors.bg);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int spacing=dp(14);
        body.setPadding(spacing,spacing,spacing,spacing);
        page.setOnApplyWindowInsetsListener((view,insets)->{
            if(Build.VERSION.SDK_INT>=30){
                android.graphics.Insets sys=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                body.setPadding(spacing+sys.left,spacing+sys.top,spacing+sys.right,spacing+sys.bottom);
            }else body.setPadding(spacing+insets.getSystemWindowInsetLeft(),spacing+insets.getSystemWindowInsetTop(),
                    spacing+insets.getSystemWindowInsetRight(),spacing+insets.getSystemWindowInsetBottom());
            return insets;
        });
        page.addView(body);
        LinearLayout heading=row();
        TextView title=Ui.label(this,"Calculator",23,colors.text);
        title.setAccessibilityHeading(true);
        heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Button close=button("Close","Close calculator",false,false);
        close.setTextSize(14);
        close.setOnClickListener(v->finish());
        heading.addView(close,new LinearLayout.LayoutParams(-2,dp(48)));
        body.addView(heading);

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
                Button key=button(label,description(label),primary,!number&&!label.equals("."));
                LinearLayout.LayoutParams weight=new LinearLayout.LayoutParams(0,dp(50),primary?3:1);
                weight.leftMargin=dp(2);
                weight.rightMargin=dp(2);
                line.addView(key,weight);
                key.setOnClickListener(v->press(label));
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
        page.requestApplyInsets();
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
            case "×":return "Multiply";
            case "−":return "Minus";
            case "+":return "Plus";
            case "=":return "Equals";
            default:return key;
        }
    }

    private void press(String key){
        calculator.key(key);
        render();
    }

    private void render(){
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
        super.onSaveInstanceState(state);
    }

    private int dp(int size){return Ui.dp(this,size);}
}
