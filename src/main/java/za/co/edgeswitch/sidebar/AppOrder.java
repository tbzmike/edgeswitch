package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

final class AppOrder {
    private AppOrder() {}
    static List<String> decode(String data) {
        LinkedHashSet<String> keys = new LinkedHashSet<>();
        for (String item : data.split("\n")) if (!item.isEmpty()) keys.add(item);
        return new ArrayList<>(keys);
    }
    static String encode(List<String> list) { return String.join("\n",list); }
    static List<String> remember(List<String> list, String key, int max) {
        List<String> result = new ArrayList<>();
        if (max <= 0 || key.isEmpty()) return result;
        result.add(key);
        for (String old : list) if (!result.contains(old) && result.size() < max) result.add(old);
        return result;
    }
    static List<String> toggle(List<String> list, String key) {
        List<String> result = new ArrayList<>(list);
        if (!result.remove(key) && !key.isEmpty()) result.add(key);
        return result;
    }
    static int safeTab(int tab) { return tab >= 0 && tab <= 4 ? tab : 0; }
}
