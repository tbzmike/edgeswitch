package za.co.edgeswitch.sidebar;

import java.util.Locale;

/** User-selectable system-managed sticky sidebar recovery. */
final class SidebarRecoveryPolicy {
    private SidebarRecoveryPolicy() {}
    static boolean isHonor(String manufacturer, String brand) {
        return "honor".equals(normalize(manufacturer)) || "honor".equals(normalize(brand));
    }
    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
    static boolean sticky(boolean recoveryEnabled, boolean running, boolean wanted) {
        return recoveryEnabled && running && wanted;
    }
    static boolean recover(boolean recoveryEnabled, boolean wanted, boolean overlayAllowed) {
        return recoveryEnabled && wanted && overlayAllowed;
    }
}
