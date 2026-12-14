package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.widget.TextView;

final class PanelButtonSize {
    static final String PREF = "panel_button_size";
    static final String[] LABELS = {"Small", "Medium", "Large"};
    private static final int[] HEIGHTS = {32, 40, 48};

    private PanelButtonSize() {}

    static boolean valid(int choice) {
        return choice >= 0 && choice < HEIGHTS.length;
    }

    static int selected(Context context) {
        int choice = Ui.prefs(context).getInt(PREF, 0);
        return valid(choice) ? choice : 0;
    }

    static int pixels(Context context, int usualDp) {
        int height = HEIGHTS[selected(context)];
        return Ui.dp(context, Math.min(usualDp, Math.max(28, Math.round(usualDp * height / 48f))));
    }

    static TextView action(Context context, String label, boolean primary, Ui.Palette colors) {
        TextView button = Ui.action(context, label, primary, colors);
        int choice = selected(context);
        button.setMinHeight(pixels(context, 48));
        button.setTextSize(12 + choice);
        int horizontal = Ui.dp(context, 6 + choice * 2);
        int vertical = Ui.dp(context, 2 + choice);
        button.setPadding(horizontal, vertical, horizontal, vertical);
        return button;
    }
}
