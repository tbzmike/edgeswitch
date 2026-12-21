package za.co.edgeswitch.sidebar;

/** Private handoff for manual opens or the scanner’s opt-in auto-open. */
public final class ScannedRouteActivity extends IncomingRouteActivity {
    static final String AUTO="scanner_auto_open";
    @Override boolean fromScanner(){return true;}
}
