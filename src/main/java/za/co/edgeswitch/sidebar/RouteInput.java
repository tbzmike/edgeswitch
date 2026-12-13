package za.co.edgeswitch.sidebar;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Only URI data is trusted enough to inspect. Never consume a nested intent or a grant. */
final class RouteInput {
    private RouteInput() {}
    static URI mail(String value) {
        if(value==null||value.length()>8192||value.indexOf('\\')>=0)return null;
        try {
            if("mailto:".equalsIgnoreCase(value))return URI.create("mailto:?");
            URI u=new URI(value);
            if(!"mailto".equalsIgnoreCase(u.getScheme())||!u.isOpaque()||
                    u.getRawFragment()!=null||u.getRawSchemeSpecificPart().startsWith("//"))return null;
            return new URI("mailto:"+u.getRawSchemeSpecificPart());
        }catch(URISyntaxException invalid){return null;}
    }
    static String webKey(URI u) {
        if(u==null||u.getHost()==null)return null;
        // Never reuse approval on another scheme, port, or subdomain.
        int port=u.getPort();
        return "website:"+u.getScheme()+"://"+u.getHost().toLowerCase(Locale.ROOT)
                +(port==-1?"":":"+port);
    }
}
