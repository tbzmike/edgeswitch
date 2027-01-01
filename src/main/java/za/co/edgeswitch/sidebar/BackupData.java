package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;
import android.util.AtomicFile;
import android.util.JsonReader;
import android.util.JsonToken;
import android.util.JsonWriter;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import fr.neamar.kiss.freeform.FloatingHoldTimes;

/** A versioned, explicitly allowlisted document. Never accepts Android grants, role state, or task IDs. */
final class BackupData {
    private BackupData() {}
    private static final String FORMAT = "za.co.edgeswitch.sidebar.backup";
    private static final int VERSION = 1;
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_TOTAL_KEYS = 20000;
    private static final int MAX_KEY_LENGTH = 4096;
    private static final String SIDEBAR = "sidebar", TAGS = "search_tags",
            WINDOWS = "window_layouts", PRESENTATION = "floating-window-presentation",
            FOLDERS = "switch-folder-layouts";
    private static final String[] GROUPS = {TAGS,SIDEBAR,WINDOWS,PRESENTATION,FOLDERS};
    private static final Pattern COMPONENT_LAYOUT = Pattern.compile(
            "floating-layout:[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+(?::[xy])?");
    private static final Pattern PACKAGE = Pattern.compile("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)+");
    private static final String ROLLBACK_FILE = "settings-restore-journal.json";
    private enum Kind { STRING, INTEGER, BOOLEAN }

    static final class Snapshot {
        private final Map<String,Map<String,Object>> groups = new LinkedHashMap<>();
        private Snapshot() { for (String group:GROUPS) groups.put(group,new LinkedHashMap<>()); }
    }

    private static SharedPreferences prefs(Context c, String group) {
        return group.equals(WINDOWS) ? PreferenceManager.getDefaultSharedPreferences(c)
                : c.getSharedPreferences(group,Context.MODE_PRIVATE);
    }

    private static Kind kind(String group, String key) {
        switch (group) {
            case SIDEBAR:
                switch (key) {
                    case "sidebar_handle_horizontal": case "sidebar_handle_lock": case "sidebar_handle_snap":
                    case "sidebar_handle_haptic": case "sidebar_handle_running_on_swipe_down":
                    case "left": case Ui.REDUCE_MOTION: case Ui.KEYBOARD_ON_LAUNCH: case ContactSearch.OPT_IN:
                    case PanelPreferences.BACK_NAVIGATION: case PanelPreferences.SHOW_APP_SHORTCUTS: case PanelPreferences.BOTTOM_UP:
                    case PanelPreferences.SEARCH_BOTTOM: case PanelPreferences.BUTTONS_TOP:
                    case SidebarStartupReceiver.OPT_IN: case PixelSwipePolicy.PREF: case PanelEntrance.FROM_TOP: case Ui.COMPACT_PANEL: case PanelModes.SIMPLE_PREF: case PanelModes.HORIZONTAL_PREF:
                        return Kind.BOOLEAN;
                    case "sidebar_handle_x": case "sidebar_handle_y": case "sidebar_handle_length":
                    case "sidebar_handle_thickness": case "sidebar_handle_style": case "sidebar_handle_open":
                    case "sidebar_handle_color": case "sidebar_handle_opacity": case HandleActionsPolicy.PREF:
                    case "handle_y": case SidebarPlacement.PREF: case "tab": case RecentLimit.PREF: case AppIconSize.PREF: case PanelButtonSize.PREF: case PanelRowLayout.PREF: case PanelEntrance.PREF: case PanelEntrance.SPEED_PREF: case SidebarIdle.PREF:
                    case "panel_portrait_width": case "panel_portrait_height": case "panel_portrait_dock":
                    case "panel_portrait_x": case "panel_portrait_y":
                    case "panel_landscape_width": case "panel_landscape_height": case "panel_landscape_dock":
                    case "panel_landscape_x": case "panel_landscape_y":
                    case "simple_panel_portrait_width": case "simple_panel_portrait_height": case "simple_panel_portrait_dock":
                    case "simple_panel_portrait_x": case "simple_panel_portrait_y":
                    case "simple_panel_landscape_width": case "simple_panel_landscape_height": case "simple_panel_landscape_dock":
                    case "simple_panel_landscape_x": case "simple_panel_landscape_y":
                    case "horizontal_panel_portrait_width": case "horizontal_panel_portrait_height": case "horizontal_panel_portrait_dock":
                    case "horizontal_panel_portrait_x": case "horizontal_panel_portrait_y":
                    case "horizontal_panel_landscape_width": case "horizontal_panel_landscape_height": case "horizontal_panel_landscape_dock":
                    case "horizontal_panel_landscape_x": case "horizontal_panel_landscape_y":
                        return Kind.INTEGER;
                    case PinnedFolders.PREF: case "pins": case "recent": case SavedShortcuts.PREF: case "icon_pack": case AppearanceSpec.KEY:
                        return Kind.STRING;
                    default: return PanelPreferences.isAppName(key)||RecentLaunchTime.isKey(key)?Kind.STRING:null;
                }
            case TAGS: return key.isEmpty() ? null : Kind.STRING;
            case FOLDERS:
                switch (key) {
                    case "fullscreen": case "windows": return Kind.BOOLEAN;
                    case "fullscreenX": case "fullscreenY": case "windowsX": case "windowsY":
                        return Kind.INTEGER;
                    default: return null;
                }
            case PRESENTATION: return key.equals("live_miniature") ? Kind.BOOLEAN : null;
            case WINDOWS:
                if (key.equals(FloatingHoldTimes.MENU_KEY) || key.equals(FloatingHoldTimes.HIDE_KEY))
                    return Kind.INTEGER;
                if (!COMPONENT_LAYOUT.matcher(key).matches()) return null;
                return key.endsWith(":x") || key.endsWith(":y") ? Kind.INTEGER : Kind.STRING;
            default: return null;
        }
    }

    private static boolean safeKey(String key) {
        if (key.isEmpty() || key.length()>MAX_KEY_LENGTH) return false;
        return safeSingleLine(key);
    }

    private static boolean safeSingleLine(String value) {
        for (int i=0;i<value.length();i++) {
            char ch=value.charAt(i);
            if(Character.isISOControl(ch)||ch=='\u2028'||ch=='\u2029'||ch=='\ufffe'||ch=='\uffff') return false;
            if(Character.isHighSurrogate(ch)) {
                if(++i>=value.length()||!Character.isLowSurrogate(value.charAt(i))) return false;
            } else if(Character.isLowSurrogate(ch)) return false;
        }
        return true;
    }

    private static boolean validOrder(String countDelimited,int maxLength,int maxCount) {
        if(countDelimited.isEmpty()) return true;
        String[] rows=countDelimited.split("\n",-1);
        if(rows.length>maxCount) return false;
        java.util.Set<String> seen=new java.util.HashSet<>();
        for(String row:rows) {
            if(row.isEmpty()||row.length()>maxLength||!safeSingleLine(row)||!seen.add(row)) return false;
        }
        return true;
    }

    private static boolean validShortcuts(String rows) {
        try(JsonReader r=new JsonReader(new java.io.StringReader(rows))) {
            int captured=0, indexed=0;
            java.util.Set<String> identities=new java.util.HashSet<>();
            r.beginArray();
            while(r.hasNext()) {
                String pkg=null,id=null,label=null,type=null;
                r.beginObject();
                while(r.hasNext()) {
                    String name=r.nextName();
                    if(r.peek()!=JsonToken.STRING) return false;
                    String value=r.nextString();
                    switch(name) {
                        case "pkg": if(pkg!=null) return false; pkg=value; break;
                        case "id": if(id!=null) return false; id=value; break;
                        case "label": if(label!=null) return false; label=value; break;
                        case "type": if(type!=null || !"shortcut".equals(value)) return false; type=value; break;
                        default: return false;
                    }
                }
                r.endObject();
                if(pkg==null||pkg.length()>255||!PACKAGE.matcher(pkg).matches()
                        ||id==null||id.isEmpty()||id.length()>1024||!safeSingleLine(id)
                        ||label==null||label.trim().isEmpty()||label.length()>160||!safeSingleLine(label)) return false;
                if(type==null ? ++captured>SavedShortcuts.CAPTURE_LIMIT : ++indexed>SavedShortcuts.INDEX_LIMIT) return false;
                if(!identities.add((type==null?"c:":"s:")+pkg+":"+id)) return false;
            }
            r.endArray();
            return r.peek()==JsonToken.END_DOCUMENT;
        } catch(IOException|IllegalStateException malformed) { return false; }
    }

    private static boolean valid(String group,String key,Object value) {
        switch (kind(group,key)) {
            case BOOLEAN: return value instanceof Boolean;
            case STRING:
                if (!(value instanceof String)) return false;
                String s=(String)value;
                if (s.indexOf('\u0000')>=0 || s.length()>MAX_BYTES) return false;
                if (group.equals(SIDEBAR) && AppearanceSpec.KEY.equals(key)) return AppearanceSpec.decode(s)!=null;
                if (group.equals(SIDEBAR) && PanelPreferences.isAppName(key)) return PanelPreferences.validName(s);
                if (group.equals(SIDEBAR) && RecentLaunchTime.isKey(key)) return RecentLaunchTime.parse(s)>0;
                if (group.equals(TAGS)) return s.length()<=16*49 && validOrder(s,48,16);
                if (key.equals(SavedShortcuts.PREF)) return validShortcuts(s);
                if (key.equals(PinnedFolders.PREF)) return PinnedFolders.decode(s)!=null;
                if (key.equals("pins")||key.equals("recent")) return validOrder(s,MAX_KEY_LENGTH,MAX_TOTAL_KEYS);
                if (group.equals(WINDOWS)) return s.length()<=64 &&
                        s.matches("-?[0-9]{1,5}(?: -?[0-9]{1,5}){3}");
                if (key.equals("icon_pack")) return s.isEmpty() ||
                        (s.length()<=255 && PACKAGE.matcher(s).matches());
                return true;
            case INTEGER:
                if (!(value instanceof Integer)) return false;
                int n=(Integer)value;
                if (group.equals(SIDEBAR)) switch (key) {
                    case "sidebar_handle_x": case "sidebar_handle_y": return n>=0&&n<=1000;
                    case "sidebar_handle_length": return n>=20&&n<=110;
                    case "sidebar_handle_thickness": return n>=3&&n<=22;
                    case "sidebar_handle_style": return n>=0&&n<=3;
                    case "sidebar_handle_open": return n>=0&&n<=2;
                    case "sidebar_handle_color": return n==0||(n>>>24)==255;
                    case "sidebar_handle_opacity": return n>=0&&n<=100;
                    case HandleActionsPolicy.PREF: return HandleActionsPolicy.valid(n);
                    default: break;
                }
                if (key.equals("handle_y")) return n>=-1000&&n<=1000;
                if (key.equals(SidebarPlacement.PREF)) return n>=0&&n<=2;
                if (group.equals(SIDEBAR)&&(key.startsWith("panel_portrait_")||key.startsWith("panel_landscape_")||key.startsWith("simple_panel_portrait_")||key.startsWith("simple_panel_landscape_")||key.startsWith("horizontal_panel_portrait_")||key.startsWith("horizontal_panel_landscape_"))) {
                    if(key.endsWith("_dock")) return n>=0&&n<=2;
                    if(key.endsWith("_x")||key.endsWith("_y")) return n>=0&&n<=10000;
                    return n>=1&&n<=65536;
                }
                if (key.equals("tab")) return (n>=0&&n<=4)||n==7;
                if (key.equals(RecentLimit.PREF)) return RecentLimit.valid(n);
                if (key.equals(AppIconSize.PREF)) return AppIconSize.valid(n);
                if (key.equals(PanelButtonSize.PREF)) return PanelButtonSize.valid(n);
                if (key.equals(PanelRowLayout.PREF)) return PanelRowLayout.valid(n);
                if (key.equals(PanelEntrance.PREF)) return PanelEntrance.valid(n);
                if (key.equals(PanelEntrance.SPEED_PREF)) return PanelEntrance.validSpeed(n);
                if (key.equals(SidebarIdle.PREF)) return SidebarIdle.index(n)>=0;
                if (key.equals(FloatingHoldTimes.MENU_KEY)) return n>=1&&n<=9;
                if (key.equals(FloatingHoldTimes.HIDE_KEY)) return n>=2&&n<=10;
                return n>=-65536&&n<=65536;
            default: return false;
        }
    }

    static synchronized Snapshot readCurrent(Context c) throws IOException {
        Snapshot snapshot=new Snapshot();
        int keys=0;
        for(String group:GROUPS) for(Map.Entry<String,?> e:prefs(c,group).getAll().entrySet()) {
            String key=e.getKey();
            if (kind(group,key)==null) continue;
            if (++keys>MAX_TOTAL_KEYS || !safeKey(key) || !valid(group,key,e.getValue()))
                throw new IOException("Stored settings do not fit the backup format");
            snapshot.groups.get(group).put(key,e.getValue());
        }
        return snapshot;
    }

    static byte[] encode(Snapshot s) throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try (JsonWriter w=new JsonWriter(new OutputStreamWriter(bytes,StandardCharsets.UTF_8))) {
            w.beginObject();
            w.name("format").value(FORMAT);
            w.name("version").value(VERSION);
            w.name("preferences").beginObject();
            for (String group:GROUPS) {
                w.name(group).beginObject();
                for (Map.Entry<String,Object> e:s.groups.get(group).entrySet()) {
                    w.name(e.getKey());
                    Object value=e.getValue();
                    if(value instanceof Boolean) w.value((Boolean)value);
                    else if(value instanceof Integer) w.value(((Integer)value).longValue());
                    else w.value((String)value);
                }
                w.endObject();
            }
            w.endObject();
            w.endObject();
        }
        if (bytes.size()>MAX_BYTES) throw new IOException("Settings exceed the backup size limit");
        return bytes.toByteArray();
    }

    private static byte[] bounded(InputStream in) throws IOException {
        if (in==null) throw new IOException("No backup file");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buffer=new byte[8192];
        for(int n;(n=in.read(buffer))!=-1;) {
            if (n>MAX_BYTES-out.size()) throw new IOException("Backup file is too large");
            out.write(buffer,0,n);
        }
        return out.toByteArray();
    }

    private static IOException invalid() { return new IOException("Not a supported EdgeSwitch backup"); }

    static Snapshot decode(InputStream in) throws IOException {
        Snapshot s=new Snapshot();
        try (JsonReader r=new JsonReader(new InputStreamReader(new ByteArrayInputStream(bounded(in)),
                StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)))) {
            boolean format=false, version=false, preferences=false;
            r.beginObject();
            while(r.hasNext()) switch(r.nextName()) {
                case "format":
                    if (format || r.peek()!=JsonToken.STRING || !FORMAT.equals(r.nextString())) throw invalid();
                    format=true;
                    break;
                case "version":
                    if (version || r.peek()!=JsonToken.NUMBER || !Integer.toString(VERSION).equals(r.nextString()))
                        throw invalid();
                    version=true;
                    break;
                case "preferences":
                    if(preferences) throw invalid();
                    preferences=true;
                    readGroups(r,s);
                    break;
                default: throw invalid();
            }
            r.endObject();
            if (!format || !version || !preferences || r.peek()!=JsonToken.END_DOCUMENT) throw invalid();
        } catch (IllegalStateException | NumberFormatException malformed) { throw invalid(); }
        return s;
    }

    private static void readGroups(JsonReader r, Snapshot s) throws IOException {
        java.util.Set<String> seen=new java.util.HashSet<>();
        int keys=0;
        r.beginObject();
        while (r.hasNext()) {
            String group=r.nextName();
            Map<String,Object> dest=s.groups.get(group);
            if(dest==null || !seen.add(group)) throw invalid();
            r.beginObject();
            while(r.hasNext()) {
                String key=r.nextName();
                if (!safeKey(key) || dest.containsKey(key) || ++keys>MAX_TOTAL_KEYS) throw invalid();
                Kind k=kind(group,key);
                if(k==null) throw invalid();
                Object value;
                switch(k) {
                    case STRING:
                        if(r.peek()!=JsonToken.STRING) throw invalid();
                        value=r.nextString();
                        break;
                    case BOOLEAN:
                        if(r.peek()!=JsonToken.BOOLEAN) throw invalid();
                        value=r.nextBoolean();
                        break;
                    case INTEGER:
                        if(r.peek()!=JsonToken.NUMBER) throw invalid();
                        value=Integer.valueOf(r.nextString());
                        break;
                    default: throw invalid();
                }
                if(!valid(group,key,value)) throw invalid();
                dest.put(key,value);
            }
            r.endObject();
        }
        r.endObject();
        if(seen.size()!=GROUPS.length) throw invalid();
        Map<String,Object> win=s.groups.get(WINDOWS);
        if(!FloatingHoldTimes.valid((Integer)win.getOrDefault(FloatingHoldTimes.MENU_KEY,FloatingHoldTimes.DEFAULT_MENU),
                (Integer)win.getOrDefault(FloatingHoldTimes.HIDE_KEY,FloatingHoldTimes.DEFAULT_HIDE))) throw invalid();
    }

    interface ArchiveMerge { int apply() throws IOException; }

    static synchronized void restore(Context c,Snapshot replacement) throws IOException {
        restore(c,replacement,()->0);
    }

    static synchronized int restore(Context c,Snapshot replacement,ArchiveMerge archive) throws IOException {
        AtomicFile journal=journal(c);
        recoverPending(c);
        Snapshot before=readCurrent(c);
        byte[] previous=encode(before);
        FileOutputStream out=journal.startWrite();
        try {
            out.write(previous);
            journal.finishWrite(out);
        } catch(IOException|RuntimeException failure) {
            journal.failWrite(out);
            throw new IOException("Could not prepare restore",failure);
        }
        // AtomicFile reports some platform write/rename failures only through logging.
        // Confirm that a readable copy exists before committing any replacement preferences.
        try(InputStream saved=journal.openRead()) {
            if(!java.util.Arrays.equals(previous,bounded(saved))) throw new IOException("Incomplete rollback copy");
        } catch(IOException failure) {
            journal.delete();
            throw new IOException("Could not verify the restore rollback copy",failure);
        }
        try {
            replace(c,replacement);
            int restored=archive.apply();
            journal.delete();
            return restored;
        } catch(IOException|RuntimeException failure) {
            try { replace(c,before); journal.delete(); }
            catch(IOException|RuntimeException rollback) { failure.addSuppressed(rollback); }
            throw new IOException("Could not restore EdgeSwitch settings",failure);
        }
    }

    private static AtomicFile journal(Context c) {
        return new AtomicFile(new File(c.getNoBackupFilesDir(),ROLLBACK_FILE));
    }

    static boolean hasPending(Context c) {
        File base=journal(c).getBaseFile();
        return base.exists() || new File(base.getPath()+".bak").exists();
    }

    static synchronized void recoverPending(Context c) throws IOException {
        if(!hasPending(c)) return;
        AtomicFile journal=journal(c);
        Snapshot before;
        try (InputStream in=journal.openRead()) { before=decode(in); }
        replace(c,before);
        journal.delete();
    }

    private static void replace(Context c,Snapshot snapshot) throws IOException {
        // The shortcut catalog prunes records not protected by pins/tags. Keep its worker
        // out of this operation until both sets and their saved shortcut metadata agree.
        synchronized(SavedShortcuts.class) {
            for (String group:GROUPS) {
                SharedPreferences p=prefs(c,group);
                Map<String,Object> wanted=snapshot.groups.get(group);
                SharedPreferences.Editor e=p.edit();
                // Import is not a user setting edit; any old undo card would describe pre-import data.
                if(SIDEBAR.equals(group)) e.remove(SettingsRollback.RECORD);
                for (String key:p.getAll().keySet())
                    if(kind(group,key)!=null && !wanted.containsKey(key)) e.remove(key);
                for (Map.Entry<String,Object> row:wanted.entrySet()) {
                    String key=row.getKey();
                    Object v=row.getValue();
                    if(v instanceof Boolean) e.putBoolean(key,(Boolean)v);
                    else if(v instanceof Integer) e.putInt(key,(Integer)v);
                    else e.putString(key,(String)v);
                }
                if(!e.commit()) throw new IOException("Could not write restored settings");
            }
        }
    }
}
