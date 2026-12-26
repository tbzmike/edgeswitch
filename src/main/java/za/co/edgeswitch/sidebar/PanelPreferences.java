package za.co.edgeswitch.sidebar;

import android.content.SharedPreferences;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Panel-only presentation preferences. App identities never depend on the display name. */
final class PanelPreferences {
    static final String BOTTOM_UP="panel_search_bottom_up", SEARCH_BOTTOM="panel_search_bar_bottom",
            BUTTONS_TOP="panel_bottom_buttons_top";
    static boolean isArrangement(String key){
        return BOTTOM_UP.equals(key)||SEARCH_BOTTOM.equals(key)||BUTTONS_TOP.equals(key);
    }
    static final String BACK_NAVIGATION="panel_back_navigation";
    static final String SHOW_APP_SHORTCUTS="panel_show_app_shortcuts";
    static boolean showAppShortcuts(SharedPreferences prefs){return prefs.getBoolean(SHOW_APP_SHORTCUTS,true);}
    static final int NAME_LIMIT=80;
    private static final String APP_NAME="app_name:";
    private static final Pattern PACKAGE=Pattern.compile("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)*");
    static final ColorMatrixColorFilter FROZEN_FILTER;
    static {
        ColorMatrix grayscale=new ColorMatrix();
        grayscale.setSaturation(0);
        FROZEN_FILTER=new ColorMatrixColorFilter(grayscale);
    }
    private PanelPreferences() {}
    static String appNameKey(String pkg) { return APP_NAME+pkg; }
    static boolean isAppName(String key) {
        return key!=null && key.startsWith(APP_NAME) && key.length()<=APP_NAME.length()+255
                && PACKAGE.matcher(key.substring(APP_NAME.length())).matches();
    }
    static Map<String,String> names(SharedPreferences prefs) {
        Map<String,String> result=new HashMap<>();
        for(Map.Entry<String,?> entry:prefs.getAll().entrySet()) {
            if(isAppName(entry.getKey()) && entry.getValue() instanceof String
                    && validName((String)entry.getValue()))
                result.put(entry.getKey().substring(APP_NAME.length()),(String)entry.getValue());
        }
        return result;
    }
    static boolean validName(String name) {
        if(name==null || name.trim().isEmpty() || name.length()>NAME_LIMIT) return false;
        boolean visible=false;
        for(int i=0;i<name.length();) {
            int c=name.codePointAt(i);
            int type=Character.getType(c);
            if(Character.isISOControl(c)||type==Character.SURROGATE||type==Character.LINE_SEPARATOR
                    ||type==Character.PARAGRAPH_SEPARATOR||c==0xfffe||c==0xffff) return false;
            visible|=!Character.isSpaceChar(c)&&type!=Character.FORMAT;
            i+=Character.charCount(c);
        }
        return visible;
    }
}
