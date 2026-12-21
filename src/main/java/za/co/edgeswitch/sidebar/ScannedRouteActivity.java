package za.co.edgeswitch.sidebar;

/** Only reachable by the in-app scanner after the user explicitly taps Open. */
public final class ScannedRouteActivity extends IncomingRouteActivity {
    @Override boolean fromScanner(){return true;}
}
