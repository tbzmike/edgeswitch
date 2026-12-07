package za.co.edgeswitch.sidebar;
import java.util.*;
public final class ShortcutMenuPolicyTest {
    public static void main(String[] args) {
        Map<String,String> list=ShortcutMenuPolicy.published(
                Arrays.asList("freeze","defrost","freeze",null,"bad","empty"),
                Arrays.asList("Freeze all","Defrost all","duplicate","Missing ID"," ",""));
        if(list.size()!=2 || !"Freeze all".equals(list.get("freeze"))
                || !"Defrost all".equals(list.get("defrost"))) throw new AssertionError(list);
        Set<String> merged=ShortcutMenuPolicy.merge(list.keySet(),
                new LinkedHashSet<>(Arrays.asList("defrost","local-only")));
        if(!new ArrayList<>(merged).equals(Arrays.asList("freeze","defrost","local-only")))
            throw new AssertionError(merged);
        if(!ShortcutMenuPolicy.published(Arrays.asList("x"),Collections.emptyList()).isEmpty())
            throw new AssertionError("malformed");
        List<String> fifty=new ArrayList<>();
        for(int i=0;i<50;i++) fifty.add("item"+i);
        if(ShortcutMenuPolicy.published(fifty,fifty).size()!=40) throw new AssertionError("not bounded");
        System.out.println("Shortcut menu: merge, distinct IDs, publisher labels, and payload limits passed.");
    }
}
