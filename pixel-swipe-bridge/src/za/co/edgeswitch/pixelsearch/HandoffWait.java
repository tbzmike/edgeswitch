package za.co.edgeswitch.pixelsearch;

/** A few UI callbacks can be late while Pixel Launcher is resuming after Home. */
final class HandoffWait {
    enum Decision { START, WAIT, ABANDON }
    static final int RETRY_MS = 55;
    static final int RETRIES = 8;
    private int queued;
    Decision next(boolean eligible, boolean ready) {
        if (!eligible) return Decision.ABANDON;
        if (ready) return Decision.START;
        return queued++ < RETRIES ? Decision.WAIT : Decision.ABANDON;
    }
}
