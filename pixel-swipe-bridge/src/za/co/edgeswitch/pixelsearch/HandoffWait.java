package za.co.edgeswitch.pixelsearch;

/** An elapsed-time gate scoped to one committed drawer open. No idle observation. */
final class HandoffWait {
    enum Policy { PENDING, ALLOW, DENY }
    enum Decision { START, WAIT, ABANDON }
    static final long RETRY_MS = 55;
    static final long WINDOW_MS = 1500;

    static Decision next(long elapsedMs, boolean eligible, boolean ready, Policy policy) {
        if (!eligible || elapsedMs >= WINDOW_MS || policy == Policy.DENY)
            return Decision.ABANDON;
        return ready && policy == Policy.ALLOW ? Decision.START : Decision.WAIT;
    }

    static long delay(long elapsedMs, boolean ready) {
        long left = Math.max(0, WINDOW_MS - elapsedMs);
        return ready ? left : Math.min(RETRY_MS, left);
    }
}
