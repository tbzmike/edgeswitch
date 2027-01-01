package za.co.edgeswitch.sidebar;

/** Limits expensive scans caused by repeated panel and keyboard openings. */
final class PanelRefreshPolicy {
    // Opening the keyboard repeatedly must not trigger a phone-wide settings,
    // links, shortcuts and contacts scan. Package add/remove/update separately
    // invalidates the timestamp, and Refresh remains immediate.
    private static final long KEYBOARD_REFRESH_MS=15*60_000L;
    static final int SCROLL_RETRY_MS=1200;
    private PanelRefreshPolicy() {}

    static boolean keyboardDue(long lastSuccess, long now) {
        return lastSuccess<0 || now<lastSuccess || now-lastSuccess>=KEYBOARD_REFRESH_MS;
    }

    static int recentDelay(int unchangedReads) {
        return unchangedReads<2?3500:unchangedReads<4?6000:10000;
    }
}
