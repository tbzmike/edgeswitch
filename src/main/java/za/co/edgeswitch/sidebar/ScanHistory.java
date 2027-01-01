package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import com.google.zxing.BarcodeFormat;
import java.util.ArrayList;
import java.util.List;

/** Optional app-private history; separate from exports and EdgeSwitch search history. */
final class ScanHistory {
    private static final String ENABLED="enabled", ROWS="scans";
    private static SharedPreferences prefs(Context c){
        return c.getSharedPreferences("barcode_scan_history",Context.MODE_PRIVATE);
    }
    static boolean enabled(Context c){return prefs(c).getBoolean(ENABLED,false);}
    static synchronized void enable(Context c,boolean enabled){prefs(c).edit().putBoolean(ENABLED,enabled).apply();}

    static final class Entry{
        final BarcodeFormat format;
        final String value;
        final long at;
        Entry(BarcodeFormat format,String value,long at){this.format=format;this.value=value;this.at=at;}
    }

    static synchronized List<Entry> list(Context c){
        List<Entry> items=new ArrayList<>();
        String saved=prefs(c).getString(ROWS,"[]");
        if(saved==null||saved.length()>ScanHistoryPolicy.LIMIT*(ScanHistoryPolicy.MAX_PAYLOAD*6+256))return items;
        try{
            JSONArray rows=new JSONArray(saved);
            for(int i=0;i<rows.length()&&i<ScanHistoryPolicy.LIMIT;i++){
                JSONObject row=rows.optJSONObject(i);
                if(row==null)continue;
                String text=row.optString("text",null);
                if(!ScanHistoryPolicy.mayKeep(true,text))continue;
                try{items.add(new Entry(BarcodeFormat.valueOf(row.optString("format")),text,row.optLong("at")));}
                catch(IllegalArgumentException invalid){/* Unsupported old or damaged entry. */}
            }
        }catch(JSONException invalid){/* A damaged journal is treated as empty. */}
        return items;
    }

    static synchronized void remember(Context c,BarcodeFormat format,String value){
        if(format==null||!ScanHistoryPolicy.mayKeep(enabled(c),value))return;
        List<Entry> items=list(c);
        items.removeIf(entry->entry.format==format&&entry.value.equals(value));
        items.add(0,new Entry(format,value,System.currentTimeMillis()));
        if(items.size()>ScanHistoryPolicy.LIMIT)items.remove(items.size()-1);
        store(c,items);
    }

    static synchronized void remove(Context c,Entry target){
        List<Entry> remaining=list(c);
        if(remaining.removeIf(e->e.at==target.at&&e.format==target.format&&e.value.equals(target.value)))
            store(c,remaining);
    }

    static synchronized void clear(Context c){prefs(c).edit().remove(ROWS).apply();}

    private static void store(Context c,List<Entry> items){
        try{
            JSONArray rows=new JSONArray();
            for(Entry e:items)rows.put(new JSONObject().put("format",e.format.name()).put("text",e.value).put("at",e.at));
            prefs(c).edit().putString(ROWS,rows.toString()).apply();
        }catch(JSONException invalid){/* Never prevent the immediate scan result. */}
    }
    private ScanHistory(){}
}
