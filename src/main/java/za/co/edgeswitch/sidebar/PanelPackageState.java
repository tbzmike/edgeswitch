package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Main-thread owned UI hints only. A launch/freezer operation must still
 * validate against Android, never use this presentation snapshot for access. */
final class PanelPackageState {
    enum State { ENABLED, DISABLED, ABSENT, UNKNOWN }
    static final int BATCH=12;
    static final class Request {
        final String pkg;
        final Boolean hint;
        boolean submitted;
        Request(String pkg,Boolean hint){this.pkg=pkg;this.hint=hint;}
    }
    private final Map<String,State> known=new LinkedHashMap<>();
    private final Map<String,Request> requests=new LinkedHashMap<>();
    State get(String pkg){return known.get(pkg);}
    boolean request(String pkg,Boolean hint){
        if(known.containsKey(pkg)||requests.containsKey(pkg))return false;
        requests.put(pkg,new Request(pkg,hint));return true;
    }
    void invalidate(String pkg){known.remove(pkg);requests.remove(pkg);}
    boolean hasUnsubmitted(){
        for(Request r:requests.values())if(!r.submitted)return true;
        return false;
    }
    List<Request> take(){
        List<Request> result=new ArrayList<>();
        for(Request r:requests.values())if(!r.submitted){
            r.submitted=true;result.add(r);if(result.size()==BATCH)break;
        }
        return result;
    }
    boolean deliver(Request request,State state){
        if(requests.get(request.pkg)!=request)return false; // late result after package change or panel close
        requests.remove(request.pkg);known.put(request.pkg,state);return true;
    }
    Map<String,State> snapshot(){return new LinkedHashMap<>(known);}
    void clear(){known.clear();requests.clear();}
    static boolean disabled(State read,boolean fallback){
        if(read==State.DISABLED)return true;
        if(read==State.ENABLED)return false;
        return fallback;
    }
    static boolean changed(Request r,State read){
        return r.hint==null||read==State.ABSENT||read==State.ENABLED&&r.hint||read==State.DISABLED&&!r.hint;
    }
}
