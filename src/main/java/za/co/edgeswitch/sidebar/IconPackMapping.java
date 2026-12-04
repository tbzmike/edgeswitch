package za.co.edgeswitch.sidebar;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Resource names only: never a pack-provided URI, class to load, or Intent. */
final class IconPackMapping {
    private static final Pattern DRAWABLE = Pattern.compile("[a-z0-9_]+");
    private static final Pattern PACKAGE = Pattern.compile("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)*");
    private static final Pattern CLASS = Pattern.compile("[A-Za-z0-9_$]+(\\.[A-Za-z0-9_$]+)*");
    private final Map<String,String> components = new LinkedHashMap<>();
    private final Map<String,String> packages = new LinkedHashMap<>();

    void add(String key, String drawable) {
        if (key == null || key.length() > 512 || drawable == null || drawable.length() > 128) return;
        key = key.trim();
        if (key.startsWith("ComponentInfo{") && key.endsWith("}"))
            key = key.substring(14,key.length()-1);
        if (drawable.startsWith("@drawable/")) drawable = drawable.substring(10);
        else if (drawable.startsWith("@mipmap/")) drawable = drawable.substring(8);
        if (!DRAWABLE.matcher(drawable).matches()) return;
        int slash = key.indexOf('/');
        if (slash <= 0) {
            if (PACKAGE.matcher(key).matches())
                packages.putIfAbsent(key, drawable);
            return;
        }
        if (slash == key.length()-1) return;
        String pkg = key.substring(0,slash), cls = key.substring(slash+1);
        if (cls.startsWith(".")) cls = pkg + cls;
        if (!PACKAGE.matcher(pkg).matches()
                || !CLASS.matcher(cls).matches()) return;
        components.putIfAbsent(pkg+"/"+cls,drawable);
        packages.putIfAbsent(pkg,drawable);
    }

    String get(String pkg, String cls) {
        if (pkg == null) return null;
        if (cls != null) {
            String item = components.get(pkg+"/"+cls);
            if (item != null) return item;
        }
        return packages.get(pkg);
    }

    boolean isEmpty() { return packages.isEmpty(); }
}
