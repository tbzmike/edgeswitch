package za.co.edgeswitch.sidebar;

final class SidebarImePolicy {
    private SidebarImePolicy() {}

    /** Older overlays lack typed insets. Ignore normal system bars and invalid frames. */
    static boolean legacyVisible(int displayBottom,int visibleBottom,int systemBottom,int minimumOcclusion) {
        if(displayBottom<=0||visibleBottom<=0||visibleBottom>displayBottom||minimumOcclusion<=0) return false;
        return displayBottom-visibleBottom-Math.max(0,systemBottom)>=minimumOcclusion;
    }
}
