package za.co.edgeswitch.sidebar;

import android.content.SharedPreferences;

/** Keep the legacy Compact preference compatible with settings, backup and upgrade. */
final class PanelModes {
    static final String SIMPLE_PREF="simple_panel", ROLLBACK="panel_mode";
    static final int FULL=0, COMPACT=1, SIMPLE=2;
    static final String[] LABELS={"Full","Compact","Simple"};
    private PanelModes(){}
    static int selected(SharedPreferences prefs){
        if(prefs.getBoolean(SIMPLE_PREF,false))return SIMPLE;
        return prefs.getBoolean(Ui.COMPACT_PANEL,false)?COMPACT:FULL;
    }
    static boolean simple(SharedPreferences prefs){return selected(prefs)==SIMPLE;}
    static int next(int mode){return (mode+1)%LABELS.length;}
    static boolean valid(int mode){return mode>=FULL&&mode<=SIMPLE;}
    static void write(SharedPreferences.Editor editor,int mode){
        editor.putBoolean(Ui.COMPACT_PANEL,mode==COMPACT).putBoolean(SIMPLE_PREF,mode==SIMPLE);
    }
}
