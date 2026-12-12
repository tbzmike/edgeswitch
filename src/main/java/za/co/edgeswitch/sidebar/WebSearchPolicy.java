package za.co.edgeswitch.sidebar;

import java.net.URLEncoder;
import java.io.UnsupportedEncodingException;

final class WebSearchPolicy {
    static final int MAX_QUERY=256, MIN_SUGGEST=3;
    enum Engine {
        GOOGLE("google","Google","https://www.google.com/search?q=","https://www.google.com/complete/search?client=firefox&q="),
        BING("bing","Bing","https://www.bing.com/search?q=","https://www.bing.com/osjson.aspx?query="),
        DUCKDUCKGO("duckduckgo","DuckDuckGo","https://duckduckgo.com/?q=","https://ac.duckduckgo.com/ac/?type=list&q=");
        final String id,label,result,suggest;
        Engine(String id,String label,String result,String suggest){this.id=id;this.label=label;this.result=result;this.suggest=suggest;}
        static Engine from(String id){for(Engine e:values())if(e.id.equals(id))return e;return GOOGLE;}
    }
    static String query(CharSequence raw){
        if(raw==null)return "";
        String v=raw.toString().trim();
        if(v.length()>MAX_QUERY)return "";
        for(int i=0;i<v.length();i++)if(Character.isISOControl(v.charAt(i)))return "";
        return v;
    }
    static boolean shouldSuggest(boolean enabled,boolean suggestions,boolean panelActive,boolean localLoaded,int localMatches,String query){
        return enabled&&suggestions&&panelActive&&localLoaded&&localMatches==0&&query(query).length()>=MIN_SUGGEST;
    }
    private static String encoded(String query){
        try{return URLEncoder.encode(query,"UTF-8");}
        catch(UnsupportedEncodingException impossible){throw new AssertionError(impossible);}
    }
    static String resultUrl(Engine e,String raw){String q=query(raw);return q.isEmpty()?null:e.result+encoded(q);}
    static String suggestionsUrl(Engine e,String raw){String q=query(raw);return q.length()<MIN_SUGGEST?null:e.suggest+encoded(q);}
}
