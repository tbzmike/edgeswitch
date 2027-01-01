package za.co.edgeswitch.sidebar;

import android.content.SharedPreferences;

/** Keep the legacy Compact preference compatible with settings, backup and upgrade. */
final class PanelModes {
    static final String SIMPLE_PREF="simple_panel", HORIZONTAL_PREF="simple_panel_horizontal", ROLLBACK="panel_mode";
    static final int FULL=0, COMPACT=1, SIMPLE=2, SIMPLE_HORIZONTAL=3;
    static final String[] LABELS={"Full","Compact","Simple","Simple · Horizontal"};
    private PanelModes(){}
    static int selected(SharedPreferences prefs){
        if(prefs.getBoolean(SIMPLE_PREF,false))return prefs.getBoolean(HORIZONTAL_PREF,false)?SIMPLE_HORIZONTAL:SIMPLE;
        return prefs.getBoolean(Ui.COMPACT_PANEL,false)?COMPACT:FULL;
    }
    static boolean simple(SharedPreferences prefs){return selected(prefs)>=SIMPLE;}
    static boolean horizontal(SharedPreferences prefs){return selected(prefs)==SIMPLE_HORIZONTAL;}
    static int next(int mode){return mode>=SIMPLE_HORIZONTAL?FULL:mode+1;}
    static boolean valid(int mode){return mode>=FULL&&mode<=SIMPLE_HORIZONTAL;}
    static void write(SharedPreferences.Editor editor,int mode){
        editor.putBoolean(Ui.COMPACT_PANEL,mode==COMPACT).putBoolean(SIMPLE_PREF,mode==SIMPLE||mode==SIMPLE_HORIZONTAL).putBoolean(HORIZONTAL_PREF,mode==SIMPLE_HORIZONTAL);
    }
}
