package za.co.edgeswitch.sidebar;

import android.animation.ObjectAnimator;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Native Views using Material color roles. No UI runtime dependency. */
final class Ui {
    static final String REDUCE_MOTION = "reduce_motion";
    static final String COMPACT_PANEL = "compact_panel";
    static final String KEYBOARD_ON_LAUNCH = "keyboard_on_launch";
    private Ui() {}

    static final class Palette {
        final int bg, panel, surface, text, sub, accent, onAccent, container, onContainer, outline, savedSearch;
        final boolean night;
        Palette(Context c) { this(c,false); }
        Palette(Context c,boolean sidebar) { this(c,sidebar,appearance(c)); }
        Palette(Context c,boolean sidebar,AppearanceSpec spec) { this(c,sidebar,spec,spec.dark(systemDark(c))); }
        Palette(Context c,boolean sidebar,AppearanceSpec spec,boolean dark) {
            night=dark;
            if(spec.palette!=0) {
                AppearanceSpec.Tones t=new AppearanceSpec.Tones(spec.seed(),dark,sidebar);
                bg=t.bg;panel=t.panel;surface=t.surface;text=t.text;sub=t.sub;accent=t.accent;
                onAccent=t.onAccent;container=t.container;onContainer=t.onContainer;outline=t.outline;
                savedSearch=PanelTones.savedSearch(bg,text,sub);
                return;
            }
            text = color(c, android.R.color.system_on_surface_light, android.R.color.system_on_surface_dark, dark, 0xff191824, 0xffeeeafa);
            sub = color(c, android.R.color.system_on_surface_variant_light, android.R.color.system_on_surface_variant_dark, dark, 0xff47455a, 0xffcdc6db);
            accent = color(c, android.R.color.system_primary_light, android.R.color.system_primary_dark, dark, 0xff50479d, 0xffc9bfff);
            onAccent = color(c, android.R.color.system_on_primary_light, android.R.color.system_on_primary_dark, dark, Color.WHITE, 0xff2d2060);
            container = color(c, android.R.color.system_primary_container_light, android.R.color.system_primary_container_dark, dark, 0xffe5ddff, 0xff453780);
            onContainer = color(c, android.R.color.system_on_primary_container_light, android.R.color.system_on_primary_container_dark, dark, 0xff1b1251, 0xffe6ddff);
            outline = color(c, android.R.color.system_outline_light, android.R.color.system_outline_dark, dark, 0xff78758d, 0xff9994aa);
            int base = color(c,android.R.color.system_surface_light,android.R.color.system_surface_dark,
                    dark,0xfff5f4ff,0xff131321);
            int middle = color(c,android.R.color.system_surface_container_light,android.R.color.system_surface_container_dark,
                    dark,0xffeae9fa,0xff222236);
            int high = color(c,android.R.color.system_surface_container_high_light,android.R.color.system_surface_container_high_dark,
                    dark,0xffe6e5f7,0xff2c2b42);
            int highest = color(c,android.R.color.system_surface_container_highest_light,android.R.color.system_surface_container_highest_dark,
                    dark,0xffdeddf0,0xff36364d);
            bg=sidebar ? PanelTones.tint(middle,accent,dark?.06:.04,text,sub) : base;
            panel=sidebar ? PanelTones.tint(high,accent,dark?.12:.09,text,sub) : middle;
            surface=sidebar ? PanelTones.tint(highest,accent,dark?.10:.07,text,sub) : highest;
            savedSearch=PanelTones.savedSearch(bg,text,sub);
        }
    }

    private static int color(Context c,int light,int dark,boolean night,int lightFallback,int darkFallback) {
        // Public semantic system colors are available from API 34.
        if (Build.VERSION.SDK_INT >= 34) return c.getColor(night ? dark : light);
        return night ? darkFallback : lightFallback;
    }

    static AppearanceSpec appearance(Context c) {
        AppearanceSpec spec=AppearanceSpec.decode(prefs(c).getString(AppearanceSpec.KEY,null));
        return spec==null?AppearanceSpec.DEFAULT:spec;
    }
    static Context themedContext(Context base) {
        AppearanceSpec spec=appearance(base);
        if(spec.mode==0)return base;
        Configuration override=new Configuration();
        override.uiMode=spec.mode==2?Configuration.UI_MODE_NIGHT_YES:Configuration.UI_MODE_NIGHT_NO;
        return base.createConfigurationContext(override);
    }
    static boolean dark(Context c) {
        return appearance(c).dark(systemDark(c));
    }
    static boolean systemDark(Context c) {
        Context app=c.getApplicationContext();
        if(app!=null)c=app;
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }
    static int dp(Context ctx,float px) {
        return Math.round(px * ctx.getResources().getDisplayMetrics().density);
    }
    static int panelEntrance(Context ctx) {
        SharedPreferences settings=prefs(ctx);
        return PanelEntrance.selected(settings.getInt(PanelEntrance.PREF,-1),
                settings.getBoolean(PanelEntrance.FROM_TOP,false));
    }

    static int panelEntranceSpeed(Context ctx) {
        int speed=prefs(ctx).getInt(PanelEntrance.SPEED_PREF,PanelEntrance.NORMAL_SPEED);
        return PanelEntrance.validSpeed(speed)?speed:PanelEntrance.NORMAL_SPEED;
    }

    static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("sidebar", Context.MODE_PRIVATE);
    }
    static GradientDrawable shape(Context ctx,int color,int radius) {
        GradientDrawable s = new GradientDrawable();
        s.setColor(color);
        s.setCornerRadius(dp(ctx,radius));
        return s;
    }
    static GradientDrawable styled(Context c,int fill,int radius,int stroke,int style) {
        GradientDrawable d=shape(c,fill,radius);
        if(style==2)d.setStroke(dp(c,1),stroke);
        return d;
    }
    static GradientDrawable panelSurface(Context c,Palette p,AppearanceSpec spec,boolean narrow) {
        if(spec.floatingCards())return shape(c,android.graphics.Color.TRANSPARENT,0);
        if(!spec.separateCards()&&narrow)return shape(c,p.panel,Math.min(18,spec.radius(18)));
        int fill=spec.glassCards()?(p.panel&0x00ffffff)|0xf5000000:p.panel;
        return bordered(c,fill,narrow?24:spec.radius(32),spec.style==2?p.outline:
                PanelTones.blend(p.panel,p.outline,spec.glassCards()?.45:.24));
    }
    static GradientDrawable cardSurface(Context c,Palette p,AppearanceSpec spec) {
        // Theme colors are deliberately unchanged; no fixed light/cream or dark palette.
        if(spec.floatingCards()){
            GradientDrawable card=shape(c,p.bg,20);
            card.setStroke(dp(c,2),PanelTones.blend(p.bg,p.outline,.63));
            return card;
        }
        return bordered(c,p.bg,spec.glassCards()?18:20,
                PanelTones.blend(p.bg,p.outline,spec.glassCards()?.42:.20));
    }
    static GradientDrawable bordered(Context c,int fill,int radius,int stroke) {
        GradientDrawable d=shape(c,fill,radius);
        d.setStroke(dp(c,1),stroke);
        return d;
    }
    static GradientDrawable segmented(Context c,int color,int outer,int inner,boolean first,boolean last) {
        GradientDrawable d=shape(c,color,inner);
        float a=dp(c,first ? outer : inner), b=dp(c,last ? outer : inner);
        d.setCornerRadii(new float[]{a,a,a,a,b,b,b,b});
        return d;
    }
    static TextView label(Context ctx,CharSequence value,int sp,int color) {
        TextView v=new TextView(ctx);
        v.setText(value);
        v.setTextSize(sp);
        v.setTextColor(color);
        return v;
    }
    static void emphasize(TextView v) {
        v.setTypeface(Typeface.create(Typeface.DEFAULT,700,false));
    }
    static TextView action(Context ctx,String value,boolean primary,Palette p) {
        TextView v=label(ctx,value,14,primary ? p.onAccent : p.text);
        emphasize(v);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(ctx,12),dp(ctx,8),dp(ctx,12),dp(ctx,8));
        v.setMinHeight(dp(ctx,48));
        AppearanceSpec spec=appearance(ctx);
        ripple(v,styled(ctx,primary ? p.accent : p.surface,spec.radius(primary?28:18),
                primary?p.onAccent:p.outline,spec.style),primary ? p.onAccent : p.text);
        return v;
    }
    static void ripple(View v,GradientDrawable background,int ink) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf((ink & 0x00ffffff) | 0x29000000),background,null));
    }
    static boolean motion(Context c) {
        return ValueAnimator.areAnimatorsEnabled() && !prefs(c).getBoolean(REDUCE_MOTION,false);
    }
    static void pressMotion(View v) {
        v.setStateListAnimator(null);
        v.setScaleX(1f);
        v.setScaleY(1f);
        if (!motion(v.getContext())) return;
        StateListAnimator states=new StateListAnimator();
        states.addState(new int[]{android.R.attr.state_pressed,android.R.attr.state_enabled},
                ObjectAnimator.ofFloat(v,View.SCALE_X,.96f).setDuration(80));
        ObjectAnimator release=ObjectAnimator.ofFloat(v,View.SCALE_X,1f).setDuration(175);
        release.setInterpolator(ExpressiveMotion::fast);
        states.addState(new int[0],release);
        v.setStateListAnimator(states);
    }
    static void selectPulse(View v) {
        if (!motion(v.getContext())) return;
        v.animate().cancel();
        v.setScaleY(.91f);
        v.animate().scaleY(1f).setDuration(235).setInterpolator(ExpressiveMotion::fast).start();
    }
    static void place(Context ctx,LinearLayout root,View view,int topDp) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin=dp(ctx,topDp);
        root.addView(view,lp);
    }
}
