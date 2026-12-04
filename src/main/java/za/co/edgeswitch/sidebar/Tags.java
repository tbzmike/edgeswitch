package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class Tags {
    private final SharedPreferences values;
    Tags(Context context) { values=context.getSharedPreferences("search_tags",Context.MODE_PRIVATE); }
    void listen(SharedPreferences.OnSharedPreferenceChangeListener listener) { values.registerOnSharedPreferenceChangeListener(listener); }
    void unlisten(SharedPreferences.OnSharedPreferenceChangeListener listener) { values.unregisterOnSharedPreferenceChangeListener(listener); }
    List<String> get(String key) { return AppOrder.decode(values.getString(key,"")); }
    void add(String key,List<String> newTags) {
        store(key,TagRules.merge(get(key),newTags));
    }
    void remove(String key,String tag) {
        List<String> list=get(key);
        list.remove(tag);
        store(key,list);
    }
    private void store(String key,List<String> tags) {
        if(tags.isEmpty()) values.edit().remove(key).apply();
        else values.edit().putString(key,AppOrder.encode(tags)).apply();
    }
    Map<String,List<String>> snapshot() {
        Map<String,List<String>> result=new java.util.HashMap<>();
        for(Map.Entry<String,?> item:values.getAll().entrySet())
            if(item.getValue() instanceof String)
                result.put(item.getKey(),AppOrder.decode((String)item.getValue()));
        return result;
    }
    static Map<String,Integer> matchingContacts(String query,Map<String,List<String>> tags) {
        List<Map.Entry<String,List<String>>> sorted=new ArrayList<>(tags.entrySet());
        sorted.sort(Map.Entry.comparingByKey());
        Map<String,Integer> result=new java.util.LinkedHashMap<>();
        for(Map.Entry<String,List<String>> e:sorted) {
            if(!e.getKey().startsWith("ct:")) continue;
            int rank=TagRules.rank(query,e.getValue());
            if(rank!=SearchRank.NO_MATCH) result.put(e.getKey(),rank);
            if(result.size()==16) break;
        }
        return result;
    }
}
