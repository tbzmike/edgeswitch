package za.co.edgeswitch.sidebar;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class AppOrderTest {
    private static void expect(Object actual,Object expected) {
        if (!expected.equals(actual)) throw new AssertionError(actual + " != " + expected);
    }
    public static void main(String[] unused) {
        List<String> pins = AppOrder.decode("one\ntwo\none\n");
        expect(pins,Arrays.asList("one","two"));
        expect(AppOrder.decode(AppOrder.encode(pins)),pins);
        expect(AppOrder.toggle(pins,"three"),Arrays.asList("one","two","three"));
        expect(AppOrder.toggle(pins,"one"),Collections.singletonList("two"));
        expect(AppOrder.remember(pins,"two",2),Arrays.asList("two","one"));
        expect(AppOrder.remember(pins,"three",2),Arrays.asList("three","one"));
        expect(AppOrder.remember(pins,"three",0),Collections.emptyList());
        expect(AppOrder.safeTab(-1),0);
        expect(AppOrder.safeTab(5),0);
        expect(AppOrder.safeTab(4),4);
        expect(AppOrder.safeTab(3),3);
        expect(AppOrder.safeTab(2),2);
        expect(pins,Arrays.asList("one","two"));
        List<String> mixed=Arrays.asList("shortcut:chat:new","ct:chat:chat:opaque","settings:wifi","ct:dial:opaque");
        expect(AppOrder.contactActions(mixed).keySet().toString(),"[ct:chat:chat:opaque, ct:dial:opaque]");
        expect(AppOrder.withoutContactActions(mixed),Arrays.asList("shortcut:chat:new","settings:wifi"));
        expect(AppOrder.remember(mixed,"ct:dial:opaque",16),Arrays.asList("ct:dial:opaque",
                "shortcut:chat:new","ct:chat:chat:opaque","settings:wifi"));
        System.out.println("AppOrder: 16 checks passed");
    }
}
