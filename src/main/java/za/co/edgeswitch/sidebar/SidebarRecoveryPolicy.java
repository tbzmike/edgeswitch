package za.co.edgeswitch.sidebar;

import java.util.Locale;

/** Only HONOR devices opt into system-managed sticky sidebar recovery. */
final class SidebarRecoveryPolicy {
    private SidebarRecoveryPolicy() {}
    static boolean isHonor(String manufacturer, String brand) {
        return "honor".equals(normalize(manufacturer)) || "honor".equals(normalize(brand));
    }
    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
    static boolean sticky(boolean honor, boolean running, boolean wanted) {
        return honor && running && wanted;
    }
    static boolean recover(boolean honor, boolean wanted, boolean overlayAllowed) {
        return honor && wanted && overlayAllowed;
    }
}
