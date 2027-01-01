package za.co.edgeswitch.sidebar;

/** Pure decision for the selected/default/active data subscription, no identifiers retained. */
final class KeepDataPolicy {
    private KeepDataPolicy(){}
    static boolean exact(int requested,int selected,int active,boolean requestedActive,int count,int modems){
        if(requested<0||selected!=requested||!requestedActive)return false;
        if(active>=0)return active==requested;
        return count==1&&modems==1;
    }
    static boolean canRestore(boolean optedIn,boolean aircraft,boolean restricted,boolean roaming,boolean networkKnown,boolean exact){
        return optedIn&&!aircraft&&!restricted&&!roaming&&networkKnown&&exact;
    }
}
