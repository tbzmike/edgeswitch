package za.co.edgeswitch.sidebar;

/** Private handoff for manual opens or the scanner’s opt-in auto-open. */
public final class ScannedRouteActivity extends IncomingRouteActivity {
    static final String AUTO="scanner_auto_open";
    static final String ORIGINAL_LINK="scanner_original_link";
    @Override boolean fromScanner(){return true;}
}
