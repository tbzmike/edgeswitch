package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class PickerViews {
    private PickerViews(){}

    /** Keep an existing action row's click, accessibility and theme; add
     * its real app icon only where it does not already include one. */
    static View withLeadingIcon(Context c,View primary,ComponentName component){
        if(component==null||primary.findViewById(R.id.picker_app_icon)!=null)return primary;
        if(primary instanceof TextView){
            TextView text=(TextView)primary;
            Drawable icon=appIcon(c,component);
            int size=Ui.dp(c,28);
            icon.setBounds(0,0,size,size);
            text.setCompoundDrawablesRelative(icon,null,null,null);
            text.setCompoundDrawablePadding(Ui.dp(c,10));
            text.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        }
        return primary;
    }
    private static Drawable appIcon(Context c,ComponentName component){
        PackageManager pm=c.getPackageManager();
        try{return pm.getApplicationIcon(component.getPackageName());}
        catch(PackageManager.NameNotFoundException|RuntimeException unavailable){return pm.getDefaultActivityIcon();}
    }
    static View appRow(Context c,Ui.Palette colors,ComponentName component,String label,
                       boolean frozen,Runnable select) {
        return appRow(c,colors,component,label,null,frozen,select);
    }

    static View appRow(Context c,Ui.Palette colors,ComponentName component,String label,
                       String support,boolean frozen,Runnable select) {
        LinearLayout row=new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(c,12),Ui.dp(c,7),Ui.dp(c,12),Ui.dp(c,7));
        row.setMinimumHeight(Ui.dp(c,54));
        row.setFocusable(true);
        row.setContentDescription(frozen?label+", frozen":label);
        if(component!=null&&support!=null&&c instanceof android.app.Activity){
            row.setOnLongClickListener(v->{
                PickerStoreInfo.show((android.app.Activity)c,component,label,support);
                return true;
            });
        }
        Ui.ripple(row,Ui.shape(c,colors.surface,14),colors.accent);
        row.setOnClickListener(v->select.run());
        ImageView icon=new ImageView(c);
        icon.setId(R.id.picker_app_icon);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Drawable origin=null;
        if(component!=null) {
            PackageManager pm=c.getPackageManager();
            try { origin=pm.getActivityIcon(component); }
            catch(PackageManager.NameNotFoundException|RuntimeException ignored){
                try { origin=pm.getApplicationIcon(component.getPackageName()); }
                catch(PackageManager.NameNotFoundException|RuntimeException missing){origin=pm.getDefaultActivityIcon();}
            }
        }
        if(origin!=null)icon.setImageDrawable(origin);
        else icon.setImageResource(android.R.drawable.ic_menu_view);
        int size=AppIconSize.pixels(c,30);
        LinearLayout.LayoutParams image=new LinearLayout.LayoutParams(size,size);
        image.setMarginEnd(Ui.dp(c,11));
        row.addView(icon,image);
        TextView title=Ui.label(c,label,15,colors.text);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout text=new LinearLayout(c);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(title,new LinearLayout.LayoutParams(-1,-2));
        if(support!=null){
            TextView reason=Ui.label(c,support,12,colors.sub);
            reason.setMaxLines(2);
            reason.setEllipsize(android.text.TextUtils.TruncateAt.END);
            text.addView(reason,new LinearLayout.LayoutParams(-1,-2));
        }
        row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        if(frozen){
            TextView badge=Ui.label(c,"❄",14,colors.accent);
            badge.setGravity(Gravity.CENTER);
            badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(badge,new LinearLayout.LayoutParams(Ui.dp(c,21),-2));
        }
        return row;
    }
}
