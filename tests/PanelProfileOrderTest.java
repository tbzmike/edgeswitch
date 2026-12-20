package za.co.edgeswitch.sidebar;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class PanelProfileOrderTest {
    private static String pkg(String key){return key.startsWith("setting:")?null:key.split("/")[0];}
    private static void require(boolean ok){if(!ok)throw new AssertionError("Panel profile order");}
    public static void main(String[] args){
        List<String> normal=Collections.unmodifiableList(Arrays.asList("setting:display","b/Recent","a/Other"));
        List<String> catalog=Arrays.asList("a/Canonical","b/Other","c/Default");
        PanelProfileOrder.Layout<String> profile=PanelProfileOrder.apply(normal,catalog,
                Arrays.asList("c","missing","b","a","b"),PanelProfileOrderTest::pkg,s->s);
        require(profile.prefix==3);
        require(profile.rows.equals(Arrays.asList("c/Default","b/Recent","a/Other","setting:display")));
        require(normal.equals(Arrays.asList("setting:display","b/Recent","a/Other")));
        require(PanelProfileOrder.apply(normal,catalog,Collections.emptyList(),
                PanelProfileOrderTest::pkg,s->s).rows==normal);
        System.out.println("PASS: profile priority, duplicate filtering, alias reuse and untouched normal order.");
    }
}
