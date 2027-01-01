package za.co.edgeswitch.sidebar;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Bounded, event-driven foreground rule coalescing, scoped to configured owners. */
final class RuleEventBudget {
    static final long SUCCESS_GAP=3000L,FAILURE_GAP=10000L,NOTICE_GAP=60000L;
    private final Map<String,Long> checks=new HashMap<>(), notices=new HashMap<>();
    boolean due(String owner,long now){
        Long after=checks.get(owner);
        return after==null||now>=after;
    }
    void completed(String owner,long now,boolean failed){
        checks.put(owner,now+(failed?FAILURE_GAP:SUCCESS_GAP));
        if(!failed)notices.remove(owner);
    }
    boolean notice(String owner,long now){
        Long after=notices.get(owner);
        if(after!=null&&now<after)return false;
        notices.put(owner,now+NOTICE_GAP);
        return true;
    }
    void invalidate(String owner){checks.remove(owner);}
    void retain(Set<String> owners){checks.keySet().retainAll(owners);notices.keySet().retainAll(owners);}
    void reset(){checks.clear();notices.clear();}
}
