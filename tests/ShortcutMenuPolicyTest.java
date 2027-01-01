package za.co.edgeswitch.sidebar;
import java.util.*;
public final class ShortcutMenuPolicyTest {
    public static void main(String[] args) {
        Map<String,String> list=ShortcutMenuPolicy.published(
                Arrays.asList("freeze","defrost","freeze",null,"bad","empty"),
                Arrays.asList("Freeze all","Defrost all","duplicate","Missing ID"," ",""));
        if(list.size()!=2 || !"Freeze all".equals(list.get("freeze"))
                || !"Defrost all".equals(list.get("defrost"))) throw new AssertionError(list);
        Map<String,String> live=new LinkedHashMap<>();
        live.put("defrost","Old duplicate");
        live.put("local-only","Settings");
        live.put("local-distinct","Settings");
        Map<String,String> cache=new LinkedHashMap<>();
        cache.put("old-freeze","  FREEZE\u00a0  ALL ");
        cache.put("old-settings"," settings ");
        cache.put("saved-only","Downloads");
        Set<String> merged=ShortcutMenuPolicy.merge(list,live,cache);
        if(!new ArrayList<>(merged).equals(Arrays.asList("freeze","defrost","local-only","saved-only")))
            throw new AssertionError(merged);
        if(!new ArrayList<>(ShortcutMenuPolicy.merge(Collections.emptyMap(),live,cache))
                .equals(Arrays.asList("defrost","local-only","old-freeze","saved-only")))
            throw new AssertionError("local fallback did not merge its cached aliases");
        Map<String,String> youtube=ShortcutMenuPolicy.published(
                Arrays.asList("shorts-v2","search-v2","subs-v2"),
                Arrays.asList("Shorts","Search","Subscriptions"));
        youtube.put("search-v3"," SEARCH ");
        youtube.put("search-v4","search");
        Map<String,String> aliases=ShortcutMenuPolicy.published(
                Arrays.asList("shorts-v1","search-v1","subs-v1"),
                Arrays.asList("Shorts","Search","Subscriptions"));
        if(!ShortcutMenuPolicy.merge(youtube,aliases).equals(new LinkedHashSet<>(Arrays.asList("shorts-v2","search-v2","subs-v2"))))
            throw new AssertionError("Each reported YouTube label should appear once across sources");
        if(!ShortcutMenuPolicy.published(Arrays.asList("x"),Collections.emptyList()).isEmpty())
            throw new AssertionError("malformed");
        List<String> fifty=new ArrayList<>();
        for(int i=0;i<50;i++) fifty.add("item"+i);
        if(ShortcutMenuPolicy.published(fifty,fifty).size()!=40) throw new AssertionError("not bounded");
        if(!ShortcutMenuPolicy.sameName(" Grok\u00a0Bot ","grok bot")) throw new AssertionError("app-name duplicate");
        if(ShortcutMenuPolicy.group("one.app","Search").equals(ShortcutMenuPolicy.group("two.app","Search")))
            throw new AssertionError("distinct publishers");
        System.out.println("Shortcut menu: dedup same-source and cross-source aliases, publisher labels, and payload limits passed.");
    }
}
