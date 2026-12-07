package za.co.edgeswitch.sidebar;

final class NotificationArchivePowerPolicy {
    static final long RECONNECT_GUARD_MS=60_000L;
    private NotificationArchivePowerPolicy(){}
    static boolean mayRead(boolean optedIn,int plugged,long lastAttempt,long elapsed){
        return optedIn&&plugged!=0&&(lastAttempt<0 ||
                (elapsed>=lastAttempt&&elapsed-lastAttempt>=RECONNECT_GUARD_MS));
    }
}
