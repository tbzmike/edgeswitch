package za.co.edgeswitch.sidebar;

import android.content.Context;

/** The same six scale factors apply to app artwork across EdgeSwitch. */
public final class AppIconSize {
    public static final String PREF = "app_icon_size_step";
    static final int STEPS = 6;

    private AppIconSize() {}

    static boolean valid(int step) {
        return step >= 0 && step < STEPS;
    }

    static int step(Context context) {
        int step = Ui.prefs(context).getInt(PREF, 0);
        return valid(step) ? step : 0;
    }

    static int scaled(int size, int step) {
        return Math.round(size * (1f + step * .4f));
    }

    /** The requested six-step size is preserved whenever the row fits it.
     * Reserve actual adjacent controls and usable text on a narrow panel. */
    static int fitted(int requested,int available,int occupied,int textReserve){
        return Math.max(1,Math.min(requested,Math.max(1,available-Math.max(0,occupied)-Math.max(0,textReserve))));
    }

    static String label(int step) {
        int tenths = 10 + step * 4;
        return tenths % 10 == 0 ? (tenths / 10) + "×" : (tenths / 10) + "." + (tenths % 10) + "×";
    }

    public static int pixels(Context context, int normalDp) {
        return scaled(Ui.dp(context, normalDp), step(context));
    }
}
