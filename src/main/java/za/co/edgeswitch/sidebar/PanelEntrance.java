package za.co.edgeswitch.sidebar;

/** Opening motion applied to the panel surface while its window stays docked. */
final class PanelEntrance {
    static final String PREF="panel_entrance";
    static final String FROM_TOP="panel_enters_from_top";
    static final int BOTTOM=0, TOP=1, LEFT=2, RIGHT=3, FADE=4, NONE=5;
    static final String[] OPTIONS={"Slide up from bottom","Slide down from top","Slide in from left",
            "Slide in from right","Fade in","No entrance animation"};
    private PanelEntrance() {}

    static boolean valid(int choice) { return choice>=BOTTOM && choice<=NONE; }

    static int selected(int choice, boolean legacyTop) {
        return valid(choice)?choice:legacyTop?TOP:BOTTOM;
    }

    static float offset(int direction, boolean horizontal, int distance, float progress) {
        if(!Float.isFinite(progress))return 0f;
        int sign=horizontal?(direction==LEFT?-1:direction==RIGHT?1:0)
                :(direction==TOP?-1:direction==BOTTOM?1:0);
        float remaining=1f-ExpressiveMotion.spatial(Math.max(0f,Math.min(1f,progress)));
        return sign*Math.max(0,distance)*remaining;
    }
}
