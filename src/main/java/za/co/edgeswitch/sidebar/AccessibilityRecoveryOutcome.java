package za.co.edgeswitch.sidebar;

/** Fixed outcome vocabulary. Only a confirmed pre-write incompatibility may
 * enter a different already-authorized backend. An uncertain write, explicit
 * restriction, changed proof or target denial must never be retried/fallback. */
final class AccessibilityRecoveryOutcome {
    static final int RESTORED=1,INVALID=2,STATE_CHANGED=3,TARGET_UNAVAILABLE=4,
            POLICY_RESTRICTED=5,POLICY_UNAVAILABLE=6,PROVIDER_UNAVAILABLE=7,
            OUTCOME_UNVERIFIED=8,LOCAL_RECHECK_REQUIRED=9;
    private AccessibilityRecoveryOutcome(){}
    static boolean rootFallback(int outcome,boolean explicitlyAuthorized){
        return explicitlyAuthorized&&(outcome==PROVIDER_UNAVAILABLE||outcome==POLICY_UNAVAILABLE);
    }
    static boolean localRetry(int outcome,int attempts,boolean unchanged,long remaining,long delay){
        return (outcome==PROVIDER_UNAVAILABLE||outcome==LOCAL_RECHECK_REQUIRED)
                &&attempts<2&&unchanged&&remaining>delay;
    }
}
