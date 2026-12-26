package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Toast;
import java.util.Objects;
import java.util.UUID;

/** Single-use undo for explicit edits of allowlisted preferences; never observes settings writes. */
final class SettingsRollback {
    static final String RECORD = "last_safe_setting_edit";
    private static final String ARRANGEMENT = "panel_arrangement";
    private static final String[] ARRANGEMENT_KEYS={PanelPreferences.BOTTOM_UP,PanelPreferences.SEARCH_BOTTOM,PanelPreferences.BUTTONS_TOP};
    private static final String[] ARRANGEMENT_LABELS={"results bottom-to-top","search bar at bottom","buttons at top"};
    private SettingsRollback() {}

    static void setArrangement(Context c,boolean[] values) {
        if(values.length!=ARRANGEMENT_KEYS.length) throw new IllegalArgumentException("Wrong arrangement length");
        int mask=0;
        for(int i=0;i<values.length;i++) if(values[i]) mask|=1<<i;
        set(c,ARRANGEMENT,mask);
    }

    static synchronized void set(Context c,String key,Object value) {
        if(label(key,value)==null) throw new IllegalArgumentException("Unsupported rollback preference");
        SharedPreferences p=Ui.prefs(c);
        Object before=current(c,key);
        if(Objects.equals(before,value)) return;
        SharedPreferences.Editor edit=p.edit();
        write(edit,key,value);
        if(label(key,before)!=null)
            edit.putString(RECORD,UUID.randomUUID()+"\n"+key+"\n"+before+"\n"+value);
        else edit.remove(RECORD);
        edit.apply();
    }

    static void show(Activity activity,Runnable refresh) {
        String raw=Ui.prefs(activity).getString(RECORD,"");
        String[] parts=raw.split("\n",-1);
        if(parts.length!=4) {notice(activity,"No recent settings change to undo.");return;}
        String key=parts[1];
        Object before=parse(parts[2]), after=parse(parts[3]);
        String oldLabel=label(key,before);
        String newLabel=label(key,after);
        if(oldLabel==null||newLabel==null||!matches(activity,raw,key,after)) {
            notice(activity,"That settings change is no longer available to undo.");
            return;
        }
        new AlertDialog.Builder(activity).setTitle("Undo "+title(key)+"?")
                .setMessage("Current: "+newLabel+"\nRestore: "+oldLabel)
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Restore",(d,w)->{
                    if(!undo(activity,raw,key,before,after)) {
                        notice(activity,"This setting changed after you opened the confirmation.");
                        return;
                    }
                    notice(activity,"Setting restored.");
                    refresh.run();
                }).show();
    }

    private static synchronized boolean matches(Context c,String raw,String key,Object after) {
        return raw.equals(Ui.prefs(c).getString(RECORD,"")) && Objects.equals(after,current(c,key));
    }

    private static synchronized boolean undo(Context c,String raw,String key,Object before,Object after) {
        if(!matches(c,raw,key,after)) return false;
        SharedPreferences.Editor edit=Ui.prefs(c).edit().remove(RECORD);
        write(edit,key,before);
        edit.apply();
        return true;
    }

    private static Object parse(String value) {
        if("true".equals(value)||"false".equals(value)) return Boolean.valueOf(value);
        try {return Integer.valueOf(value);} catch(NumberFormatException ignored) {return value;}
    }

    private static Object current(Context c,String key) {
        SharedPreferences p=Ui.prefs(c);
        switch(key) {
            case PanelModes.ROLLBACK: return PanelModes.selected(p);
            case ARRANGEMENT:
                int mask=0;
                for(int i=0;i<ARRANGEMENT_KEYS.length;i++) if(p.getBoolean(ARRANGEMENT_KEYS[i],false)) mask|=1<<i;
                return mask;
            case WebSearch.ENGINE: return WebSearch.engine(p).id;
            case RecentLimit.PREF: return RecentLimit.normalized(p.getInt(key,RecentLimit.DEFAULT));
            case SidebarPlacement.PREF: return SidebarPlacement.normalize(p.getInt(key,SidebarPlacement.DEFAULT));
            case PanelEntrance.PREF: return Ui.panelEntrance(c);
            case PanelEntrance.SPEED_PREF: return Ui.panelEntranceSpeed(c);
            case SidebarIdle.PREF: return SidebarIdle.MINUTES[SidebarIdle.selected(p.getInt(key,SidebarIdle.DEFAULT_MINUTES))];
            case AppIconSize.PREF: return AppIconSize.step(c);
            case PanelButtonSize.PREF: return PanelButtonSize.selected(c);
            case PanelRowLayout.PREF: return PanelRowLayout.selected(c).ordinal();
            case Ui.COMPACT_PANEL: case Ui.KEYBOARD_ON_LAUNCH: case Ui.REDUCE_MOTION:
                return p.getBoolean(key,false);
            case PanelPreferences.BACK_NAVIGATION: case PanelPreferences.SHOW_APP_SHORTCUTS: case PixelSwipePolicy.PREF:
                return p.getBoolean(key,true);
            default: return null;
        }
    }

    private static void write(SharedPreferences.Editor edit,String key,Object value) {
        if(PanelModes.ROLLBACK.equals(key)){PanelModes.write(edit,(Integer)value);return;}
        if(ARRANGEMENT.equals(key)) {
            int mask=(Integer)value;
            for(int i=0;i<ARRANGEMENT_KEYS.length;i++) edit.putBoolean(ARRANGEMENT_KEYS[i],(mask&(1<<i))!=0);
            return;
        }
        if(value instanceof String) edit.putString(key,(String)value);
        else if(value instanceof Integer) edit.putInt(key,(Integer)value);
        else edit.putBoolean(key,(Boolean)value);
        if(PanelEntrance.PREF.equals(key)) edit.remove(PanelEntrance.FROM_TOP);
    }

    private static String label(String key,Object value) {
        if(title(key)==null) return null;
        switch(key) {
            case Ui.COMPACT_PANEL: case Ui.KEYBOARD_ON_LAUNCH: case Ui.REDUCE_MOTION:
            case PanelPreferences.BACK_NAVIGATION: case PanelPreferences.SHOW_APP_SHORTCUTS: case PixelSwipePolicy.PREF:
                return value instanceof Boolean ? ((Boolean)value?"On":"Off") : null;
            default: break;
        }
        if(WebSearch.ENGINE.equals(key)) {
            for(WebSearchPolicy.Engine engine:WebSearchPolicy.Engine.values()) if(engine.id.equals(value)) return engine.label;
            return null;
        }
        if(!(value instanceof Integer)) return null;
        int n=(Integer)value;
        switch(key) {
            case ARRANGEMENT:
                if(n<0||n>=1<<ARRANGEMENT_KEYS.length) return null;
                StringBuilder list=new StringBuilder();
                for(int i=0;i<ARRANGEMENT_KEYS.length;i++) if((n&(1<<i))!=0) {
                    if(list.length()>0) list.append(", ");
                    list.append(ARRANGEMENT_LABELS[i]);
                }
                return list.length()==0?"Default arrangement":list.toString();
            case PanelModes.ROLLBACK: return PanelModes.valid(n)?PanelModes.LABELS[n]:null;
            case RecentLimit.PREF: return RecentLimit.valid(n)?n+" items":null;
            case SidebarPlacement.PREF: return n>=0&&n<=2 ? new String[]{"Left","Centre","Right"}[n] : null;
            case PanelEntrance.PREF: return PanelEntrance.valid(n)?PanelEntrance.OPTIONS[n]:null;
            case PanelEntrance.SPEED_PREF: return PanelEntrance.validSpeed(n)?PanelEntrance.SPEEDS[n-1]:null;
            case SidebarIdle.PREF: return SidebarIdle.index(n)>=0?SidebarIdle.LABELS[SidebarIdle.index(n)]:null;
            case AppIconSize.PREF: return AppIconSize.valid(n)?AppIconSize.label(n):null;
            case PanelButtonSize.PREF: return PanelButtonSize.valid(n)?PanelButtonSize.LABELS[n]:null;
            case PanelRowLayout.PREF: return PanelRowLayout.valid(n)?PanelRowLayout.values()[n].label:null;
            default: return null;
        }
    }

    private static String title(String key) {
        switch(key) {
            case ARRANGEMENT: return "panel arrangement";
            case WebSearch.ENGINE: return "search engine";
            case RecentLimit.PREF: return "Recents display limit";
            case SidebarPlacement.PREF: return "panel position";
            case PanelEntrance.PREF: return "panel entrance";
            case PanelEntrance.SPEED_PREF: return "panel entrance speed";
            case SidebarIdle.PREF: return "idle sleep";
            case AppIconSize.PREF: return "app icon size";
            case PanelButtonSize.PREF: return "panel button size";
            case PanelRowLayout.PREF: return "panel row layout";
            case PanelModes.ROLLBACK: return "panel mode";
            case Ui.COMPACT_PANEL: return "compact panel";
            case Ui.KEYBOARD_ON_LAUNCH: return "keyboard on launch";
            case Ui.REDUCE_MOTION: return "reduce motion";
            case PanelPreferences.BACK_NAVIGATION: return "panel Back navigation";
            case PanelPreferences.SHOW_APP_SHORTCUTS: return "panel app shortcuts";
            case PixelSwipePolicy.PREF: return "swipe up to search";
            default: return null;
        }
    }
    private static void notice(Activity activity,String text) {
        Toast.makeText(activity,text,Toast.LENGTH_SHORT).show();
    }
}
