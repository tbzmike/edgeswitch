package za.co.edgeswitch.sidebar;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Strict, non-destructive authorization-list comparison. No Android or privileged APIs. */
final class AccessibilityKeepAlivePolicy {
    static final int MAX_RAW=16384,MAX_SERVICES=128;
    private AccessibilityKeepAlivePolicy(){}
    static String component(String value){
        if(value==null||value.length()>512)return null;
        String[] p=value.split("/",-1);
        if(p.length!=2||!p[0].matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"))return null;
        String cl=p[1].startsWith(".")?p[0]+p[1]:p[1];
        return cl.matches("[A-Za-z_$][A-Za-z0-9_.$]*")?p[0]+"/"+cl:null;
    }
    static String pkg(String c){String n=component(c);return n==null?null:n.substring(0,n.indexOf('/'));}
    static LinkedHashMap<String,String> parse(String raw){
        if(raw==null||raw.length()>MAX_RAW)return null;
        LinkedHashMap<String,String> out=new LinkedHashMap<>();
        if(raw.isEmpty())return out;
        for(String token:raw.split(":",-1)){
            String key=component(token);
            if(key==null||out.size()>=MAX_SERVICES||out.put(key,token)!=null)return null;
        }
        return out;
    }
    /** Exact target-only removal after a verified freeze. No additions or unrelated removals. */
    static Set<String> loss(String before,String after,String pkg,Set<String> selected){
        Map<String,String> old=parse(before),now=parse(after);
        if(old==null||now==null||!old.keySet().containsAll(now.keySet()))return null;
        Set<String> removed=new LinkedHashSet<>(old.keySet());removed.removeAll(now.keySet());
        for(String c:removed)if(!pkg.equals(pkg(c)))return null;
        removed.retainAll(selected);return removed;
    }
    /** Only monotonically removed target components within the same verified
     * frozen transaction. Never accept unrelated removals or re-additions
     * between successive observations, even if the original subset matches. */
    static Set<String> accumulatedLoss(String original,String last,String current,String pkg,Set<String> selected){
        if(loss(last,current,pkg,selected)==null)return null;
        return loss(original,current,pkg,selected);
    }
    /** Restart-only witness: exact original authorization formatting and
     * complete unchanged authorized target list. Never use this for a missing
     * authorization or after a global-off event. */
    static boolean unchangedRetained(String before,String current,String pkg,Set<String> selected){
        if(before==null||!before.equals(current)||selected==null||selected.isEmpty())return false;
        Map<String,String> names=parse(current);
        if(names==null||!names.keySet().containsAll(selected))return false;
        for(String id:selected)if(!pkg.equals(pkg(id)))return false;
        return true;
    }
    /** Remove one selected disconnected service only if another authorized
     * service remains connected. Never disable the global accessibility switch. */
    static String restartRemoval(String expected,String target,Set<String> bound){
        Map<String,String> current=parse(expected);
        if(current==null||bound==null||!current.containsKey(target)||bound.contains(target))return null;
        boolean other=false;
        for(String id:bound)if(!target.equals(id)&&current.containsKey(id)){other=true;break;}
        if(!other)return null;
        current.remove(target);
        return String.join(":",current.values());
    }
    /** Explicit user-selected stop, or the exact prior authorization of a
     * genuinely frozen package. No other raw entry or order is modified. */
    static String removeExact(String expected,String pkg,Set<String> chosen){
        Map<String,String> current=parse(expected);
        if(current==null||chosen==null||chosen.isEmpty()||!current.keySet().containsAll(chosen))return null;
        for(String id:chosen)if(!pkg.equals(pkg(id)))return null;
        for(String id:chosen)current.remove(id);
        return String.join(":",current.values());
    }
    /** Append only the explicitly approved missing components; preserve all other raw entries. */
    static String append(String expected,String pkg,Set<String> chosen){
        Map<String,String> current=parse(expected);
        if(current==null||chosen.isEmpty()||chosen.size()>MAX_SERVICES)return null;
        StringBuilder out=new StringBuilder(expected);
        for(String c:chosen){
            String key=component(c);
            if(key==null||!pkg.equals(pkg(key))||current.containsKey(key))return null;
            if(out.length()>0)out.append(':');out.append(key);
        }
        return out.length()<=MAX_RAW&&parse(out.toString())!=null?out.toString():null;
    }
}
