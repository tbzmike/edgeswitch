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
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Native Views using Material color roles. No UI runtime dependency. */
final class Ui {
    static final String REDUCE_MOTION = "reduce_motion";
    static final String KEYBOARD_ON_LAUNCH = "keyboard_on_launch";
    private Ui() {}

    static final class Palette {
        final int bg, panel, surface, text, sub, accent, onAccent, container, onContainer, outline;
        Palette(Context c) {
            boolean dark = dark(c);
            bg = color(c, android.R.color.system_surface_light, android.R.color.system_surface_dark, dark, 0xfff5f4ff, 0xff131321);
            panel = color(c, android.R.color.system_surface_container_light, android.R.color.system_surface_container_dark, dark, 0xffeae9fa, 0xff222236);
            surface = color(c, android.R.color.system_surface_container_highest_light, android.R.color.system_surface_container_highest_dark, dark, 0xffdeddf0, 0xff36364d);
            text = color(c, android.R.color.system_on_surface_light, android.R.color.system_on_surface_dark, dark, 0xff191824, 0xffeeeafa);
            sub = color(c, android.R.color.system_on_surface_variant_light, android.R.color.system_on_surface_variant_dark, dark, 0xff47455a, 0xffcdc6db);
            accent = color(c, android.R.color.system_primary_light, android.R.color.system_primary_dark, dark, 0xff50479d, 0xffc9bfff);
            onAccent = color(c, android.R.color.system_on_primary_light, android.R.color.system_on_primary_dark, dark, Color.WHITE, 0xff2d2060);
            container = color(c, android.R.color.system_primary_container_light, android.R.color.system_primary_container_dark, dark, 0xffe5ddff, 0xff453780);
            onContainer = color(c, android.R.color.system_on_primary_container_light, android.R.color.system_on_primary_container_dark, dark, 0xff1b1251, 0xffe6ddff);
            outline = color(c, android.R.color.system_outline_light, android.R.color.system_outline_dark, dark, 0xff78758d, 0xff9994aa);
        }
    }

    private static int color(Context c,int light,int dark,boolean night,int lightFallback,int darkFallback) {
        // Public semantic system colors are available from API 34.
        if (Build.VERSION.SDK_INT >= 34) return c.getColor(night ? dark : light);
        return night ? darkFallback : lightFallback;
    }

    static boolean dark(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }
    static int dp(Context ctx,float px) {
        return Math.round(px * ctx.getResources().getDisplayMetrics().density);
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
        ripple(v,shape(ctx,primary ? p.accent : p.surface,primary ? 28 : 18),primary ? p.onAccent : p.text);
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
    static void panelIn(View v,boolean left) {
        if (!motion(v.getContext())) return;
        v.setTranslationX(dp(v.getContext(),32)*(left ? -1 : 1));
        v.setAlpha(0f);
        v.animate().translationX(0f).setInterpolator(ExpressiveMotion::spatial).setDuration(290).start();
        ObjectAnimator alpha=ObjectAnimator.ofFloat(v,View.ALPHA,1f);
        alpha.setDuration(155);
        alpha.setInterpolator(new PathInterpolator(.2f,0f,0f,1f));
        alpha.start();
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            public void onViewAttachedToWindow(View view) {}
            public void onViewDetachedFromWindow(View view) {
                alpha.cancel();
                view.animate().cancel();
                view.removeOnAttachStateChangeListener(this);
            }
        });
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
