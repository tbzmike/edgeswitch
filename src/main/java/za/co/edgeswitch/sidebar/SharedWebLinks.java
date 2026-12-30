package za.co.edgeswitch.sidebar;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local extraction only. Never follows redirects, preloads pages or resolves a domain. */
final class SharedWebLinks {
    private static final int LIMIT=8, MAX_URL=8192;
    private static final Pattern URL=Pattern.compile(
            "(?i)(?<![a-z0-9@._-])(?:https?://|www\\.)[^\\s<>\\\"\\u0000-\\u001f\\u007f\\u202a-\\u202e\\u2066-\\u2069]+");
    private static final Pattern BARE=Pattern.compile(
            "(?i)(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\\.)+[a-z]{2,63}(?::[0-9]{1,5})?(?:[/?#][^\\s]*)?");
    private SharedWebLinks() {}

    static List<URI> extract(String text) {
        LinkedHashMap<String,URI> links=new LinkedHashMap<>();
        if(text==null||text.isEmpty())return new ArrayList<>();
        // A whole, valid URL is not prose; retain genuine trailing punctuation.
        URI whole=parse(text,false);
        if(whole!=null){links.put(whole.toASCIIString(),whole);return new ArrayList<>(links.values());}
        Matcher matcher=URL.matcher(text);
        while(links.size()<LIMIT&&matcher.find()) {
            String raw=trimProse(matcher.group());
            URI parsed=parse(raw,true);
            if(parsed!=null)links.putIfAbsent(parsed.toASCIIString(),parsed);
        }
        if(links.isEmpty()){
            String raw=trimProse(text.trim());
            if(BARE.matcher(raw).matches()){
                URI parsed=parse("https://"+raw,false);
                if(parsed!=null)links.put(parsed.toASCIIString(),parsed);
            }
        }
        return new ArrayList<>(links.values());
    }

    /** Exact selected source substring, without URI decoding or ASCII re-encoding. */
    static String original(String text,URI selected){
        if(text==null||selected==null)return null;
        String identity=selected.toASCIIString();
        URI whole=parse(text,false);
        if(whole!=null&&identity.equals(whole.toASCIIString()))return text;
        Matcher matcher=URL.matcher(text);
        while(matcher.find()){
            String raw=trimProse(matcher.group());
            URI parsed=parse(raw,true);
            if(parsed!=null&&identity.equals(parsed.toASCIIString()))return raw;
        }
        String raw=trimProse(text.trim());
        if(BARE.matcher(raw).matches()){
            URI parsed=parse("https://"+raw,false);
            if(parsed!=null&&identity.equals(parsed.toASCIIString()))return raw;
        }
        return null;
    }

    static boolean isExactSource(String raw){
        return raw!=null&&(parse(raw,true)!=null||BARE.matcher(raw).matches()&&parse("https://"+raw,false)!=null);
    }

    static URI parse(String value,boolean addWwwScheme) {
        if(value==null||value.isEmpty()||value.length()>MAX_URL||value.indexOf('\\')>=0)return null;
        if(addWwwScheme&&value.regionMatches(true,0,"www.",0,4))value="https://"+value;
        try{
            URI parsed=new URI(value);
            String scheme=parsed.getScheme(),host=parsed.getHost();
            if(scheme==null||host==null||host.isEmpty()||parsed.getUserInfo()!=null
                    ||parsed.getPort()>65535
                    ||(!scheme.equalsIgnoreCase("https")&&!scheme.equalsIgnoreCase("http")))return null;
            String canonical=scheme.toLowerCase(Locale.ROOT)+value.substring(scheme.length());
            return new URI(canonical);
        }catch(URISyntaxException invalid){return null;}
    }

    private static String trimProse(String in){
        int end=in.length(),round=0,square=0,curly=0;
        for(int i=0;i<end;i++){
            switch(in.charAt(i)){
                case '(':round++;break;case ')':round--;break;
                case '[':square++;break;case ']':square--;break;
                case '{':curly++;break;case '}':curly--;break;
            }
        }
        while(end>0){
            char tail=in.charAt(end-1);
            if((tail==')'&&round++<0)||(tail==']'&&square++<0)||(tail=='}'&&curly++<0)
                    ||".,!?;:'’”".indexOf(tail)>=0)end--;
            else break;
        }
        return in.substring(0,end);
    }
}
