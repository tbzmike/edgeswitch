package za.co.edgeswitch.sidebar;

import java.util.*;

/** A select-all checkbox on a very large list must not allocate an object per row.
 * The owner resets it on any scope change and supplies only identities from the live list. */
final class ScopedFileSelection<K,V> {
    private final Map<K,V> picked=new LinkedHashMap<>();
    private final Set<K> excluded=new HashSet<>();
    private boolean all;
    int count(int total){return all?Math.max(0,total-excluded.size()):picked.size();}
    boolean contains(K key){return all?!excluded.contains(key):picked.containsKey(key);}
    boolean all(){return all;}
    boolean explicit(){return !all&&!picked.isEmpty();}
    void toggle(K key,V value,int total){
        if(total<=0||key==null)return;
        if(all){if(!excluded.remove(key))excluded.add(key);if(count(total)==0)clear();}
        else if(picked.containsKey(key))picked.remove(key);else picked.put(key,value);
    }
    void toggleAll(int total){boolean choose=count(total)!=total&&total>0;clear();all=choose;}
    void clear(){picked.clear();excluded.clear();all=false;}
    void retain(Set<K> remaining){if(!all)picked.keySet().retainAll(remaining);}
    List<V> explicitValues(){return new ArrayList<>(picked.values());}
}
