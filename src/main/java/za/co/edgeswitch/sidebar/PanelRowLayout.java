package za.co.edgeswitch.sidebar;

import android.content.Context;

enum PanelRowLayout {
    GROUPED("A · Actions under the app name"),
    STACKED("B · Actions at the left edge"),
    MENU("C · One menu on the left");

    static final String PREF = "panel_row_layout";
    final String label;

    PanelRowLayout(String label) {
        this.label = label;
    }

    static boolean valid(int choice) {
        return choice >= 0 && choice < values().length;
    }

    static PanelRowLayout selected(Context context) {
        int choice = Ui.prefs(context).getInt(PREF, 0);
        return valid(choice) ? values()[choice] : GROUPED;
    }
}
