package za.co.edgeswitch.sidebar;

/** One-shot spatial curves with a bounded overshoot. Opacity uses a separate easing. */
final class ExpressiveMotion {
    private ExpressiveMotion() {}
    static float spatial(float t) { return curve(t,11.0,10.3); }
    static float fast(float t) { return curve(t,10.5,10.8); }
    private static float curve(float t,double damping,double omega) {
        if(t<=0) return 0f;
        if(t>=1) return 1f;
        return (float)(1 - Math.exp(-damping*t)*(Math.cos(omega*t)+(damping/omega)*Math.sin(omega*t)));
    }
}
