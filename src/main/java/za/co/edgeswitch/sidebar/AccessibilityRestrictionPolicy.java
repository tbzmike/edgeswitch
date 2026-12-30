package za.co.edgeswitch.sidebar;

/** Read-only Android restricted-settings decision. Integer AppOps modes are
 * platform constants MODE_ALLOWED=0 and MODE_DEFAULT=3; every other mode fails
 * closed. From Android 15, verified legacy Settings permits DEFAULT. If ECM is
 * active, only Android's actual isRestricted=false decision can allow it. */
final class AccessibilityRestrictionPolicy {
    static final int DENIED=0, ALLOWED=1, UNKNOWN=2;
    private AccessibilityRestrictionPolicy(){}
    static int decide(int sdk,int mode,Boolean enhanced,Boolean restricted){
        if(sdk<33)return ALLOWED;
        if(mode!=0&&mode!=3)return DENIED;
        if(Boolean.TRUE.equals(enhanced))
            return restricted==null?UNKNOWN:restricted?DENIED:ALLOWED;
        // The Settings-only flag classes can be absent from app_process.
        // On API35+ the legacy gate permits these two modes; require the
        // actual native ECM verdict as well when the branch is unknown.
        // An explicit restriction or inability to read it remains closed.
        if(sdk>=35&&enhanced==null)
            return restricted==null?UNKNOWN:restricted?DENIED:ALLOWED;
        if(mode==0)return ALLOWED;
        return sdk>=35&&Boolean.FALSE.equals(enhanced)?ALLOWED:DENIED;
    }
}
