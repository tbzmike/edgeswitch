package za.co.edgeswitch.sidebar;

import java.net.URI;

/** Exceptions affect Auto links only, and never cross the existing exact origin boundary. */
final class SiteRoutePolicy {
    enum Mode {
        DEFAULT("Follow Auto links"), ASK("Always ask"), BROWSER("Open in browser");
        final String label;
        Mode(String label){this.label=label;}
    }

    private SiteRoutePolicy(){}
    static String origin(String value){
        if(value==null)return null;
        String raw=value.trim();
        URI uri=SharedWebLinks.parse(raw,false);
        return uri==null?null:RouteInput.webKey(uri);
    }
    static Mode read(String value){
        if(value!=null)for(Mode mode:Mode.values())if(mode.name().equals(value))return mode;
        return Mode.DEFAULT;
    }
    static Mode effective(boolean autoLinks,boolean email,Mode mode){
        return autoLinks&&!email&&mode!=null?mode:Mode.DEFAULT;
    }
}
