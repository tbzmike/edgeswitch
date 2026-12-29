package za.co.edgeswitch.sidebar;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Pure event-driven policy. Grants live in RAM only and never survive leaving a target or screen off. */
final class AppLockPolicy {
    private Set<String> apps=Collections.emptySet(),features=Collections.emptySet();
    private boolean enabled,advanced;
    private String grant,observed;
    private final java.util.Map<String,Long> grace=new java.util.HashMap<>();
    void configure(boolean on,boolean detail,Set<String> whole,Set<String> selected){
        enabled=on;advanced=detail;apps=new HashSet<>(whole);features=new HashSet<>(selected);
        reset();
    }
    static String feature(String pkg,String klass){
        if(pkg==null||klass==null||pkg.isEmpty()||klass.isEmpty())return null;
        return pkg+"/"+(klass.startsWith(".")?pkg+klass:klass);
    }
    String target(String pkg,String klass){
        if(!enabled||pkg==null)return null;
        if(apps.contains(pkg))return pkg;
        String key=feature(pkg,klass);
        return advanced&&key!=null&&features.contains(key)?key:null;
    }
    /** Called for actual activities, not keyboards, notifications or arbitrary dialog classes. */
    String activity(String pkg,String klass){return observe(target(pkg,klass),0,0);}
    String observed(){return observed;}
    /** The grace belongs to the exact authenticated route and runs only after leaving. */
    String observe(String next,long now,int leavingSeconds){
        if(!java.util.Objects.equals(grant,next)&&grant!=null){
            if(leavingSeconds>0)grace.put(grant,now+leavingSeconds*1000L);
            grant=null;
        }
        observed=next;
        grace.entrySet().removeIf(e->e.getValue()<=now);
        if(next!=null&&grace.remove(next)!=null)grant=next;
        return next!=null&&!next.equals(grant)?next:null;
    }
    boolean authorize(String key){
        if(!enabled||key==null||!key.equals(observed))return false;
        grant=key;return true;
    }
    boolean authorized(String key,long now){return key!=null&&(key.equals(grant)||(grace.get(key)!=null&&grace.get(key)>now));}
    boolean current(String key){return enabled&&key!=null&&key.equals(observed);}
    void reset(){grant=null;observed=null;grace.clear();}
}
