package za.co.edgeswitch.sidebar;

import android.app.ActivityOptions;
import android.content.Context;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.WindowInsets;
import android.view.WindowManager;

/** Same native freeform launch request as the existing am start route, but the
 * chooser itself delivers the original Intent and owns its URI read grants.
 * Android applies its normal permission and multi-window policy. */
final class NativePopupOptions {
    private NativePopupOptions(){}
    static Bundle create(Context c){
        if(!FloatActivity.supported(c))return null;
        try{
            WindowManager manager=c.getSystemService(WindowManager.class);
            if(manager==null)return null;
            android.view.WindowMetrics metrics=manager.getMaximumWindowMetrics();
            Rect area=new Rect(metrics.getBounds());
            android.graphics.Insets insets=metrics.getWindowInsets().getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            area.inset(insets.left,insets.top,insets.right,insets.bottom);
            area.top=Math.min(area.bottom-1,area.top+Ui.dp(c,40));
            if(area.isEmpty())return null;
            int w=Math.max(1,area.width()*3/4),h=Math.max(1,area.height()*3/4);
            Rect wanted=new Rect(area.centerX()-w/2,area.centerY()-h/2,area.centerX()-w/2+w,area.centerY()-h/2+h);
            Bundle options=ActivityOptions.makeBasic().setLaunchBounds(wanted).setLaunchDisplayId(0).toBundle();
            // AOSP ActivityOptions.KEY_LAUNCH_WINDOWING_MODE; stable native request
            // on the supported API range, not an exemption from Android restrictions.
            options.putInt("android.activity.windowingMode",5);
            return options;
        }catch(RuntimeException unavailable){return null;}
    }
}
