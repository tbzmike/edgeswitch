package za.co.edgeswitch.sidebar;

/** Opening motion applied to the panel surface while its window stays docked. */
final class PanelEntrance {
    static final String PREF="panel_entrance";
    static final String FROM_TOP="panel_enters_from_top";
    static final int BOTTOM=0, TOP=1, LEFT=2, RIGHT=3, FADE=4, NONE=5;
    static final String[] OPTIONS={"Slide up from bottom","Slide down from top","Slide in from left",
            "Slide in from right","Fade in","No entrance animation"};
    static final String SPEED_PREF="panel_entrance_speed";
    static final int NORMAL_SPEED=2;
    static final String[] SPEEDS={"0.5×","1×","1.5×","2×","2.5×","3×","3.5×","4×","4.5×","5×",
            "5.5×","6×","6.5×","7×","7.5×","8×","8.5×","9×","9.5×","10×"};
    private static final int BASE_DURATION_MS=360;

    private PanelEntrance() {}

    // Store twice the speed as an integer, so backup validation can use exact values.
    static boolean validSpeed(int speed) { return speed>=1 && speed<=SPEEDS.length; }

    static boolean opensImmediately(int speed) {
        // Avoid holding a partial frame at the fastest setting when a redraw misses its deadline.
        return speed==20;
    }

    static int durationMs(int speed) {
        return Math.round(BASE_DURATION_MS * 2f / (validSpeed(speed)?speed:NORMAL_SPEED));
    }

    static boolean valid(int choice) { return choice>=BOTTOM && choice<=NONE; }

    static int selected(int choice, boolean legacyTop) {
        return valid(choice)?choice:legacyTop?TOP:BOTTOM;
    }

    static int travel(int panelExtent) {
        return Math.round(Math.max(0,panelExtent)*.60f);
    }

    /** One shared timeline. Later visible cards start slightly later; all end
     * within the selected panel duration. No new per-item timer. */
    static float cardProgress(float progress,int index,int count,int direction) {
        if(!Float.isFinite(progress))return 1f;
        if(count<=1)return Math.max(0f,Math.min(1f,progress));
        int rank=Math.max(0,Math.min(count-1,index));
        if(direction==BOTTOM)rank=count-1-rank;
        float delay=.34f*rank/(count-1);
        return Math.max(0f,Math.min(1f,(progress-delay)/(1f-.34f)));
    }
    static float fadeOpacity(float progress) {
        return easedProgress(progress);
    }

    static float offset(int direction, boolean horizontal, int distance, float progress) {
        if(!Float.isFinite(progress))return 0f;
        int sign=horizontal?(direction==LEFT?-1:direction==RIGHT?1:0)
                :(direction==TOP?-1:direction==BOTTOM?1:0);
        float remaining=1f-easedProgress(progress);
        return sign*Math.max(0,distance)*remaining;
    }

    private static float easedProgress(float progress) {
        float t=Math.max(0f,Math.min(1f,progress));
        return t*t*(3f-2f*t);
    }
}
