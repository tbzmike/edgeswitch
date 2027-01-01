package za.co.edgeswitch.sidebar;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Exact ownership records approved by one read-only review. */
final class UseOnceReviewGate {
    private final long revision;
    private final Map<String,Object> eligible, stale;

    UseOnceReviewGate(long revision,Map<String,?> eligible,Map<String,?> stale) {
        this.revision=revision;
        this.eligible=Collections.unmodifiableMap(new HashMap<>(eligible));
        this.stale=Collections.unmodifiableMap(new HashMap<>(stale));
    }

    boolean isCurrent(long revision) {return this.revision>=0&&this.revision==revision;}
    boolean mayFreeze(String pkg,Object raw) {return same(eligible,pkg,raw);}
    boolean mayDiscard(String pkg,Object raw) {return same(stale,pkg,raw);}
    private static boolean same(Map<String,Object> records,String pkg,Object raw) {
        return raw!=null&&raw.equals(records.get(pkg));
    }
}
