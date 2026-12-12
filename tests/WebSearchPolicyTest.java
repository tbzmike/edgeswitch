package za.co.edgeswitch.sidebar;
final class WebSearchPolicyTest {
    private static void check(boolean yes){if(!yes)throw new AssertionError();}
    public static void main(String[] args){
        WebSearchPolicy.Engine g=WebSearchPolicy.Engine.GOOGLE,b=WebSearchPolicy.Engine.BING,d=WebSearchPolicy.Engine.DUCKDUCKGO;
        check(WebSearchPolicy.Engine.from("invalid")==g);
        check(WebSearchPolicy.resultUrl(g,"  C++ & 日本  ").equals("https://www.google.com/search?q=C%2B%2B+%26+%E6%97%A5%E6%9C%AC"));
        check(WebSearchPolicy.resultUrl(b,"x").equals("https://www.bing.com/search?q=x"));
        check(WebSearchPolicy.resultUrl(d,"x").equals("https://duckduckgo.com/?q=x"));
        check(WebSearchPolicy.suggestionsUrl(b,"abc").equals("https://www.bing.com/osjson.aspx?query=abc"));
        check(WebSearchPolicy.suggestionsUrl(d,"ab")==null&&WebSearchPolicy.resultUrl(g," \t")==null);
        check(WebSearchPolicy.resultUrl(g,"a\nb")==null);
        check(WebSearchPolicy.shouldSuggest(true,true,true,true,0,"abc"));
        check(!WebSearchPolicy.shouldSuggest(true,true,true,true,1,"abc"));
        check(!WebSearchPolicy.shouldSuggest(true,true,true,false,0,"abc"));
        check(!WebSearchPolicy.shouldSuggest(true,true,false,true,0,"abc"));
        check(!WebSearchPolicy.shouldSuggest(true,false,true,true,0,"abc"));
        check(!WebSearchPolicy.shouldSuggest(false,true,true,true,0,"abc"));
        System.out.println("PASS: encoded provider routes; online suggestions only with consent and no local match.");
    }
}
