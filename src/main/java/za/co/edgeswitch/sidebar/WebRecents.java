package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Device-only history of searches explicitly opened by EdgeSwitch. Nothing is backed up. */
final class WebRecents {
    static final String ENABLED="web_search_recents";
    private static final String PREFS="edge_web_recents", ROWS="rows";
    private static final int CAP=RecentLimit.HISTORY_CAP;
    static final class Item {
        final WebSearchPolicy.Engine engine;
        final String query;
        final long stamp;
        Item(WebSearchPolicy.Engine engine,String query,long stamp){this.engine=engine;this.query=query;this.stamp=stamp;}
    }
    static boolean enabled(Context c){return Ui.prefs(c).getBoolean(ENABLED,false);}
    private static SharedPreferences store(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    static synchronized void toggle(Context c,boolean on) {
        Ui.prefs(c).edit().putBoolean(ENABLED,on).apply();
        if(!on)clear(c);
    }
    static synchronized void clear(Context c){store(c).edit().remove(ROWS).apply();}
    static synchronized List<Item> read(Context c){
        if(!enabled(c))return Collections.emptyList();
        try{
            List<Item> items=new ArrayList<>();
            String raw=store(c).getString(ROWS,"[]");
            if(raw.length()>2_000_000)return items;
            JSONArray data=new JSONArray(raw);
            for(int i=0;i<Math.min(CAP,data.length());i++){
                JSONObject row=data.optJSONObject(i); if(row==null)continue;
                String query=WebSearchPolicy.query(row.optString("q"));
                long stamp=row.optLong("at");
                WebSearchPolicy.Engine kind=null;
                for(WebSearchPolicy.Engine e:WebSearchPolicy.Engine.values())
                    if(e.id.equals(row.optString("engine"))){kind=e;break;}
                if(!query.isEmpty()&&stamp>0&&kind!=null)items.add(new Item(kind,query,stamp));
            }
            return items;
        }catch(Exception ignored){return Collections.emptyList();}
    }
    static synchronized void remember(Context c,WebSearchPolicy.Engine engine,String raw,long timestamp){
        SearchArchive.save(c,engine,raw,timestamp);
        if(!enabled(c))return;
        String query=WebSearchPolicy.query(raw);
        if(query.isEmpty()||timestamp<=0)return;
        List<Item> old=read(c);
        JSONArray items=new JSONArray();
        try{
            items.put(json(new Item(engine,query,timestamp)));
            for(Item i:old){
                if(items.length()>=CAP)break;
                if(i.engine==engine&&i.query.equalsIgnoreCase(query))continue;
                items.put(json(i));
            }
            store(c).edit().putString(ROWS,items.toString()).apply();
        }catch(org.json.JSONException ignored){}
    }
    private static JSONObject json(Item i)throws org.json.JSONException {
        return new JSONObject().put("engine",i.engine.id).put("q",i.query).put("at",i.stamp);
    }
}
