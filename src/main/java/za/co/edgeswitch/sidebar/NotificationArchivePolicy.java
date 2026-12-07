package za.co.edgeswitch.sidebar;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.TimeUnit;

/** No privileges, scheduling or side effects. Shared by timed and manual import. */
final class NotificationArchivePolicy {
    static final long RETENTION_MS = TimeUnit.DAYS.toMillis(30);
    static final long INTERVAL_MS = TimeUnit.HOURS.toMillis(12);
    static final long FLEX_MS = TimeUnit.HOURS.toMillis(1);
    static final long SOURCE_WINDOW_MS = TimeUnit.HOURS.toMillis(24);
    static final long MAX_FUTURE_SKEW_MS = TimeUnit.MINUTES.toMillis(5);

    private NotificationArchivePolicy() {}

    static boolean accept(int localUser, int sourceUser, long postedMs, long nowMs) {
        return localUser >= 0 && localUser == sourceUser && postedMs > 0 &&
                nowMs >= RETENTION_MS && postedMs > nowMs - RETENTION_MS &&
                (postedMs <= nowMs || postedMs - nowMs <= MAX_FUTURE_SKEW_MS);
    }

    static boolean mayHaveGap(long lastSuccessMs, long nowMs) {
        return lastSuccessMs <= 0 || nowMs < lastSuccessMs || nowMs - lastSuccessMs >= SOURCE_WINDOW_MS;
    }

    static String id(int user, int uid, long postedMs, String packageName,
                     String channelId, String title, String text, int occurrence) {
        if (user < 0 || uid < 0 || postedMs <= 0 || packageName == null ||
                packageName.isEmpty() || occurrence < 0) throw new IllegalArgumentException();
        final MessageDigest digest;
        try { digest = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException ex) { throw new AssertionError(ex); }
        digest.update(ByteBuffer.allocate(21).put((byte) 1).putInt(user).putInt(uid)
                .putLong(postedMs).putInt(occurrence).array());
        append(digest, packageName);
        append(digest, channelId);
        append(digest, title);
        append(digest, text);
        byte[] bytes = digest.digest();
        char[] out = new char[bytes.length * 2];
        final String hex = "0123456789abcdef";
        for (int i = 0; i < bytes.length; i++) {
            out[2 * i] = hex.charAt((bytes[i] & 255) >>> 4);
            out[2 * i + 1] = hex.charAt(bytes[i] & 15);
        }
        return new String(out);
    }

    private static void append(MessageDigest digest, String value) {
        byte[] bytes = value == null ? null : value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(4).putInt(bytes == null ? -1 : bytes.length).array());
        if (bytes != null) digest.update(bytes);
    }
}
