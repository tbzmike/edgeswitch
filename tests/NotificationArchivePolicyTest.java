package za.co.edgeswitch.sidebar;

import java.util.concurrent.TimeUnit;

public final class NotificationArchivePolicyTest {
    private static final long HOUR = TimeUnit.HOURS.toMillis(1);
    private static final long NOW = 1_797_000_000_000L;
    private static int checks;
    public static void main(String[] args) {
        check(NotificationArchivePolicy.accept(0, 0, NOW, NOW));
        check(NotificationArchivePolicy.accept(10, 10, NOW - 719 * HOUR, NOW));
        check(!NotificationArchivePolicy.accept(0, 0, NOW - 720 * HOUR, NOW));
        check(!NotificationArchivePolicy.accept(0, 10, NOW, NOW));
        check(!NotificationArchivePolicy.accept(-1, -1, NOW, NOW));
        check(!NotificationArchivePolicy.accept(0, 0, NOW + HOUR, NOW));
        check(!NotificationArchivePolicy.accept(0, 0, Long.MAX_VALUE, NOW));
        check(!NotificationArchivePolicy.mayHaveGap(NOW - 23 * HOUR, NOW));
        check(NotificationArchivePolicy.mayHaveGap(NOW - 24 * HOUR, NOW));
        check(NotificationArchivePolicy.mayHaveGap(NOW + HOUR, NOW));
        check(NotificationArchivePolicy.mayHaveGap(0, NOW));
        String first = id(NOW, "A", "B", 0);
        check(first.length() == 64 && first.equals(id(NOW, "A", "B", 0)));
        check(!first.equals(id(NOW + 1, "A", "B", 0)));
        check(!first.equals(id(NOW, "A", "B", 1)));
        check(!id(NOW, "AB", "C", 0).equals(id(NOW, "A", "BC", 0)));
        check(!id(NOW, null, "X", 0).equals(id(NOW, "", "X", 0)));
        check(NotificationArchivePolicy.INTERVAL_MS + NotificationArchivePolicy.FLEX_MS
                < NotificationArchivePolicy.SOURCE_WINDOW_MS);
        System.out.println("Notification archive policy: " + checks + " cases passed");
    }
    private static String id(long time, String title, String text, int occurrence) {
        return NotificationArchivePolicy.id(0, 10123, time, "example.app", "chat", title, text, occurrence);
    }
    private static void check(boolean ok) { if (!ok) throw new AssertionError("check " + (checks+1)); checks++; }
}
