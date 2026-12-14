package za.co.edgeswitch.sidebar;

/** Limits expensive scans caused by repeated panel and keyboard openings. */
final class PanelRefreshPolicy {
    private static final long KEYBOARD_REFRESH_MS=120_000L;
    private PanelRefreshPolicy() {}

    static boolean keyboardDue(long lastSuccess, long now) {
        return lastSuccess<0 || now<lastSuccess || now-lastSuccess>=KEYBOARD_REFRESH_MS;
    }

    static int recentDelay(int unchangedReads) {
        return unchangedReads<2?3500:unchangedReads<4?6000:10000;
    }
}
