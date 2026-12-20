package za.co.edgeswitch.sidebar;

import java.util.LinkedHashMap;
import java.util.Set;

/** Transient observation order. No persistence, Android discovery or package state changes. */
final class BluetoothPanelProfilePolicy {
    private final LinkedHashMap<String,Integer> observed=new LinkedHashMap<>();

    void link(String id,int transport,boolean connected) {
        id=BluetoothRulePolicy.address(id);
        if(id==null)return;
        int after=BluetoothRulePolicy.update(observed.getOrDefault(id,0),transport,connected);
        if(after==0)observed.remove(id);
        else observed.put(id,after);
    }

    void remove(String id){observed.remove(id);}
    void clear(){observed.clear();}
    void retain(Set<String> watched){observed.keySet().retainAll(watched);}

    String active(Set<String> profiles) {
        String chosen=null;
        for(String id:observed.keySet())if(profiles.contains(id))chosen=id;
        return chosen;
    }
}
