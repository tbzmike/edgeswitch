package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;

/** A local preview; nothing changes outside this page until Apply is tapped. */
public final class AppearanceActivity extends Activity {
    private AppearanceSpec draft;
    private ScrollView page;
    private static int visiblePages;
    static boolean showing() { return visiblePages>0; }

    @Override protected void onResume() {
        super.onResume();
        visiblePages++;
    }

    @Override protected void onPause() {
        visiblePages--;
        super.onPause();
    }

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(Ui.themedContext(base));
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        draft=state==null?null:AppearanceSpec.decode(state.getString("draft"));
        if(draft==null)draft=Ui.appearance(this);
        show(state==null?0:state.getInt("scroll"));
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putString("draft",draft.encode());
        out.putInt("scroll",page.getScrollY());
        super.onSaveInstanceState(out);
    }

    private void show(int scrollY) {
        boolean dark=draft.dark(Ui.systemDark(this));
        Ui.Palette p=new Ui.Palette(this,false,draft,dark);
        Ui.Palette overlay=new Ui.Palette(this,true,draft,dark);
        page=new ScrollView(this);
        page.setFillViewport(true);
        page.setBackgroundColor(p.bg);
        LinearLayout root=column();
        int pad=Ui.dp(this,20);
        LinearLayout shell=column();
        shell.setBackgroundColor(p.bg);
        shell.setPadding(pad,pad,pad,pad);
        shell.addView(page,new LinearLayout.LayoutParams(-1,0,1));
        page.addView(root);
        if(Build.VERSION.SDK_INT>=30)shell.setOnApplyWindowInsetsListener((v,insets)->{
            Insets inset=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            shell.setPadding(pad+inset.left,pad+inset.top,pad+inset.right,pad+inset.bottom);
            return insets;
        });
        if(Build.VERSION.SDK_INT<35)shell.setFitsSystemWindows(true);
        TextView back=button("‹  Back",false,p);
        back.setOnClickListener(v->finish());
        Ui.place(this,root,back,0);
        TextView title=Ui.label(this,"Appearance",32,p.text);
        Ui.emphasize(title);title.setAccessibilityHeading(true);
        Ui.place(this,root,title,14);
        Ui.place(this,root,Ui.label(this,"Mix a mode, color and panel style.",15,p.sub),4);
        Ui.place(this,root,preview(overlay),12);

        heading(root,"Mode",p);
        choices(root,AppearanceSpec.MODES,draft.mode,p,i->{
            draft=new AppearanceSpec(i,draft.palette,draft.style,draft.custom);
            redraw();
        },null);

        heading(root,"Panel style",p);
        choices(root,AppearanceSpec.STYLES,draft.style,p,i->{
            draft=new AppearanceSpec(draft.mode,draft.palette,i,draft.custom);
            redraw();
        },null);
        String[] descriptions={"Soft: the original EdgeSwitch look.","Arc: rounder cards and controls.",
                "Outline: defined borders and squarer corners.",
                "Glass cards: individually outlined, rounded cards with a softly translucent panel.",
                "Separate cards: floating tiles, transparent gaps, defined borders and individual entrance motion."};
        Ui.place(this,root,Ui.label(this,descriptions[draft.style],13,p.sub),6);
        heading(root,"Colors",p);
        choices(root,AppearanceSpec.PALETTES,draft.palette,p,i->{
            if(i==AppearanceSpec.CUSTOM){editColor();return;}
            draft=new AppearanceSpec(draft.mode,i,draft.style,draft.custom);
            redraw();
        },i->{
            AppearanceSpec choice=new AppearanceSpec(draft.mode,i,draft.style,draft.custom);
            return new Ui.Palette(this,true,choice,dark).accent;
        });

        LinearLayout actions=new LinearLayout(this);
        TextView reset=button("Reset preview",false,p);
        reset.setOnClickListener(v->{draft=AppearanceSpec.DEFAULT;redraw();});
        addWeighted(actions,reset,0);
        TextView apply=button("Apply appearance",true,p);
        apply.setOnClickListener(v->{
            Ui.prefs(this).edit().putString(AppearanceSpec.KEY,draft.encode()).apply();
            finish();
        });
        addWeighted(actions,apply,8);
        Ui.place(this,shell,actions,8);
        setContentView(shell);
        SettingsFinder.reveal(this,shell);
        ScrollView current=page;
        current.post(()->{
            if(page!=current||!current.isAttachedToWindow())return;
            if(Build.VERSION.SDK_INT>=30){
                android.view.WindowInsetsController controller=current.getWindowInsetsController();
                if(controller!=null){
                    int flags=android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            |android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    controller.setSystemBarsAppearance(dark?0:flags,flags);
                }
            }
            current.scrollTo(0,scrollY);
        });
    }

    private void redraw(){show(page.getScrollY());}

    private void editColor(){
        LinearLayout box=column();
        int pad=Ui.dp(this,24);
        box.setPadding(pad,0,pad,0);
        EditText value=new EditText(this);
        value.setSingleLine(true);
        value.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        value.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        value.setHint("#2787B5");
        value.setText(draft.hex());
        value.selectAll();
        Ui.place(this,box,value,0);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Custom color")
                .setMessage("Enter a six-digit hex color, such as #2787B5.")
                .setView(box).setNegativeButton("Cancel",null).setPositiveButton("Preview",null).create();
        dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String hex=value.getText().toString().trim();
            if(!hex.matches("#?[0-9A-Fa-f]{6}")){value.setError("Enter six hex digits");return;}
            int rgb=Integer.parseInt(hex.replace("#","").toUpperCase(Locale.ROOT),16);
            draft=new AppearanceSpec(draft.mode,AppearanceSpec.CUSTOM,draft.style,rgb);
            dialog.dismiss();redraw();
        }));
        dialog.show();
    }

    private LinearLayout preview(Ui.Palette p){
        LinearLayout sample=column();
        int pad=Ui.dp(this,12);
        sample.setPadding(pad,pad,pad,pad);
        sample.setBackground(Ui.panelSurface(this,p,draft,false));
        TextView title=Ui.label(this,"EdgeSwitch preview",18,p.text);
        Ui.emphasize(title);
        if(draft.floatingCards()){
            title.setPadding(pad,pad,pad,pad);
            title.setBackground(Ui.shape(this,p.panel,20));
        }
        Ui.place(this,sample,title,0);
        TextView search=Ui.label(this,"Search your apps",14,p.sub);
        search.setPadding(pad,pad,pad,pad);
        search.setBackground(Ui.styled(this,p.surface,draft.radius(28),p.outline,draft.style));
        Ui.place(this,sample,search,8);
        LinearLayout tabs=new LinearLayout(this);
        addWeighted(tabs,button("Pinned",true,p),0);
        addWeighted(tabs,button("Recent",false,p),6);
        Ui.place(this,sample,tabs,6);
        TextView row=Ui.label(this,"♫   Music",15,p.text);
        row.setPadding(pad,pad,pad,pad);
        row.setBackground(draft.separateCards()?Ui.cardSurface(this,p,draft):Ui.styled(this,p.bg,draft.radius(18),p.outline,draft.style));
        row.setElevation(draft.separateCards()?Ui.dp(this,2):0);
        Ui.place(this,sample,row,6);
        if(draft.separateCards()){
            TextView second=Ui.label(this,"◈   Files",15,p.text);
            second.setPadding(pad,pad,pad,pad);
            second.setBackground(Ui.cardSurface(this,p,draft));
            second.setElevation(Ui.dp(this,2));
            Ui.place(this,sample,second,draft.floatingCards()?8:10);
        }
        return sample;
    }

    private interface Pick {void select(int i);}
    private interface Swatch {int color(int i);}
    private void choices(LinearLayout root,String[] labels,int selected,Ui.Palette p,Pick pick,Swatch swatch) {
        LinearLayout row=null;
        int columns=swatch==null?3:2;
        for(int i=0;i<labels.length;i++){
            if(i%columns==0){
                row=new LinearLayout(this);
                Ui.place(this,root,row,6);
            }
            final int index=i;
            TextView option=button((i==selected?"✓ ":"")+labels[i],i==selected,p);
            option.setSelected(i==selected);
            if(swatch!=null) {
                android.graphics.drawable.GradientDrawable dot=Ui.shape(this,swatch.color(i),20);
                dot.setBounds(0,0,Ui.dp(this,16),Ui.dp(this,16));
                dot.setStroke(Ui.dp(this,1),i==selected?p.onAccent:p.outline);
                option.setCompoundDrawablesRelative(dot,null,null,null);
                option.setCompoundDrawablePadding(Ui.dp(this,6));
            }
            option.setOnClickListener(v->pick.select(index));
            addWeighted(row,option,i%columns==0?0:6);
        }
        if(labels.length%columns==1&&columns==2)addWeighted(row,new View(this),6);
    }

    private void heading(LinearLayout root,String title,Ui.Palette p) {
        TextView label=Ui.label(this,title,16,p.text);
        Ui.emphasize(label);label.setAccessibilityHeading(true);
        Ui.place(this,root,label,14);
    }
    private TextView button(String text,boolean primary,Ui.Palette p) {
        TextView v=Ui.label(this,text,14,primary?p.onAccent:p.text);
        Ui.emphasize(v);
        v.setGravity(android.view.Gravity.CENTER);
        v.setPadding(Ui.dp(this,8),Ui.dp(this,6),Ui.dp(this,8),Ui.dp(this,6));
        v.setMinHeight(Ui.dp(this,48));
        Ui.ripple(v,Ui.styled(this,primary?p.accent:p.surface,draft.radius(primary?28:18),
                primary?p.onAccent:p.outline,draft.style),primary?p.onAccent:p.text);
        return v;
    }
    private LinearLayout column() {
        LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;
    }
    private void addWeighted(LinearLayout row,View v,int gap) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        lp.setMarginStart(Ui.dp(this,gap));row.addView(v,lp);
    }
}
