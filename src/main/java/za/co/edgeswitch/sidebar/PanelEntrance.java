package za.co.edgeswitch.sidebar;

/** Starts near a safe display edge; ends at the exact centre with signed movement. */
final class PanelEntrance {
    static final String FROM_TOP="panel_enters_from_top";
    private PanelEntrance() {}

    static int distance(int visibleHeight,int panelHeight,int limit) {
        return Math.min(Math.max(0,limit),Math.max(0,(visibleHeight-panelHeight)/2));
    }
    static int offset(boolean top,int distance,float progress) {
        if (!Float.isFinite(progress)) return 0;
        float remaining=1f-ExpressiveMotion.spatial(Math.max(0f,Math.min(1f,progress)));
        return Math.round((top?-1:1)*Math.max(0,distance)*remaining);
    }
}
