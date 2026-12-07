package za.co.edgeswitch.sidebar;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.Set;

final class ShortcutMenuPolicy {
    private ShortcutMenuPolicy(){}
    static Map<String,String> published(List<String> ids,List<String> labels) {
        Map<String,String> rows=new LinkedHashMap<>();
        if(ids==null||labels==null||ids.size()!=labels.size()) return rows;
        for(int i=0;i<Math.min(40,ids.size());i++){
            String id=ids.get(i), label=labels.get(i);
            if(id!=null && !id.isEmpty() && id.length()<=512 && label!=null && !label.trim().isEmpty() && label.length()<=180)
                rows.putIfAbsent(id,label);
        }
        return rows;
    }
    static Set<String> merge(Set<String> primary,Set<String> cached) {
        Set<String> result=new LinkedHashSet<>(primary);
        result.addAll(cached);
        return result;
    }
}
