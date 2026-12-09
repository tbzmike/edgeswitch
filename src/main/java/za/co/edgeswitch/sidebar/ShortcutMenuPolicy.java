package za.co.edgeswitch.sidebar;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.Locale;
import java.util.regex.Pattern;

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
    private static final Pattern SPACES=Pattern.compile("[\\p{Z}\\s]+");
    private static String normalized(String label) {
        return SPACES.matcher(label).replaceAll(" ").trim().toLowerCase(Locale.ROOT);
    }

    /** A current launcher result takes priority over a local alias, and a live
     * local action over a cached alias. Keep distinct same-source IDs intact. */
    @SafeVarargs
    static Set<String> merge(Map<String,String>... sources) {
        Set<String> result=new LinkedHashSet<>();
        Set<String> seenIds=new LinkedHashSet<>();
        Set<String> higherPriorityLabels=new LinkedHashSet<>();
        for(Map<String,String> source:sources) {
            Set<String> labels=new LinkedHashSet<>();
            for(Map.Entry<String,String> row:source.entrySet()) {
                if(row.getValue()==null||!seenIds.add(row.getKey())) continue;
                String label=normalized(row.getValue());
                if(!label.isEmpty()&&!higherPriorityLabels.contains(label)&&result.add(row.getKey()))
                    labels.add(label);
            }
            higherPriorityLabels.addAll(labels);
        }
        return result;
    }
}
