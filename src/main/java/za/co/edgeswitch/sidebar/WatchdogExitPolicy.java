package za.co.edgeswitch.sidebar;

/** Only an observed low-memory or SIGKILL exit can request a recovery; all other
 * reasons (including unknown, user stop, crash, update, permission change) fail closed. */
final class WatchdogExitPolicy {
    private WatchdogExitPolicy(){}
    static boolean recover(int reason,int status){
        // ApplicationExitInfo.REASON_LOW_MEMORY=3, REASON_SIGNALED=2
        return reason==3||(reason==2&&status==9);
    }
}
