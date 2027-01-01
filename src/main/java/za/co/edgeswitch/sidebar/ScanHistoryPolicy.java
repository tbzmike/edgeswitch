package za.co.edgeswitch.sidebar;

/** Shared by storage and tests. No scanning or persistence side effects. */
final class ScanHistoryPolicy {
    static final int LIMIT=50, MAX_PAYLOAD=4096;

    static boolean mayKeep(boolean enabled,String payload){
        if(!enabled||payload==null||payload.isEmpty()||payload.length()>MAX_PAYLOAD)return false;
        String value=payload.trim();
        for(String reserved:new String[]{"wifi:","dpp:","otpauth:","otpauth-migration:"})
            if(value.regionMatches(true,0,reserved,0,reserved.length()))return false;
        return !value.isEmpty();
    }

    private ScanHistoryPolicy(){}
}
