package za.co.edgeswitch.sidebar;

/** Horizontal panel placement, independent of the position of its edge handle. */
final class SidebarPlacement {
    static final int LEFT=0, CENTER=1, RIGHT=2;
    static final String PREF="panel_position";
    static final int DEFAULT=CENTER;

    private SidebarPlacement() {}

    static int normalize(int value) {
        return value==LEFT||value==CENTER||value==RIGHT?value:DEFAULT;
    }

    /** rawCenterX is relative to the start of the usable screen, not the physical display. */
    static int choose(float rawCenterX,int availableWidth) {
        if(availableWidth<=0 || !Float.isFinite(rawCenterX)) return DEFAULT;
        double third=availableWidth/3.0;
        if(rawCenterX<third) return LEFT;
        if(rawCenterX>=2*third) return RIGHT;
        return CENTER;
    }

    static int next(int value) {
        return (normalize(value)+1)%3;
    }
}
