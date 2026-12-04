package za.co.edgeswitch.sidebar;

/** Sizing is computed in pixels in the overlay's usable display area. */
final class SidebarGeometry {
    private SidebarGeometry() {}

    static boolean widePanel(int width, int height, int minimumWidth) {
        return width >= minimumWidth && width > height;
    }

    static boolean settingsColumns(int usableWidthDp, int usableHeightDp) {
        return usableWidthDp >= 584 && usableWidthDp > usableHeightDp;
    }

    static int width(int usableWidth, int margin, int portraitCap, int landscapeCap, boolean wide) {
        int capped=wide ? Math.min(landscapeCap,(int)(usableWidth*.72f)) : portraitCap;
        return Math.max(1,Math.min(capped,usableWidth-margin));
    }

    static int height(int usableHeight, int margin, int heightCap) {
        return Math.max(1,Math.min(heightCap,usableHeight-margin));
    }

    static int menuLimit(int visibleHeight, int maximum) {
        return Math.max(1,Math.min(maximum,(int)(visibleHeight*.43f)));
    }
}
