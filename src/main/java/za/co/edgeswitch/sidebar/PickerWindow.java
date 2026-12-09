package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;

/** Resizes the same native dialog Activity, keeping the caller's URI grant and picker selection. */
final class PickerWindow {
    private final Activity activity;
    private final View content;
    private final Ui.Palette palette;
    private boolean fullscreen;

    private PickerWindow(Activity activity, View content) {
        this.activity=activity;
        this.content=content;
        palette=new Ui.Palette(activity);
        final Window window=activity.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND | WindowManager.LayoutParams.FLAG_SECURE);
        window.setDimAmount(.28f);
        window.setGravity(Gravity.CENTER);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        activity.setContentView(content);
        apply();
    }

    static PickerWindow attach(Activity activity, View content) {
        return new PickerWindow(activity,content);
    }

    boolean fullscreen() { return fullscreen; }

    void toggle() { setFullscreen(!fullscreen); }

    void setFullscreen(boolean full) {
        if(fullscreen==full)return;
        fullscreen=full;
        apply();
    }

    private void apply() {
        final float d=activity.getResources().getDisplayMetrics().density;
        final android.content.res.Configuration config=activity.getResources().getConfiguration();
        int availableWidth=config.screenWidthDp;
        int availableHeight=config.screenHeightDp;
        if(availableWidth<=0)availableWidth=(int)(activity.getResources().getDisplayMetrics().widthPixels/d);
        if(availableHeight<=0)availableHeight=(int)(activity.getResources().getDisplayMetrics().heightPixels/d);
        int width=Math.max(1,Math.min(500,availableWidth-Math.min(28,availableWidth/8)));
        int height=Math.max(1,Math.min(520,availableHeight-Math.min(72,availableHeight/5)));
        activity.getWindow().setLayout(fullscreen?MATCH_PARENT:Ui.dp(activity,width),
                fullscreen?MATCH_PARENT:Ui.dp(activity,height));
        content.setBackground(fullscreen?new ColorDrawable(palette.bg):Ui.shape(activity,palette.bg,22));
        content.setClipToOutline(!fullscreen);
        content.requestApplyInsets();
    }
}
