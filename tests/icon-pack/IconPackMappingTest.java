package za.co.edgeswitch.sidebar;

public final class IconPackMappingTest {
    public static void main(String[] args) {
        IconPackMapping m = new IconPackMapping();
        assert m.isEmpty();
        m.add("ComponentInfo{com.test/.Main}", "launcher_icon");
        m.add("ComponentInfo{com.test/com.test.Other$Alias}", "@drawable/other_icon");
        m.add("com.alt/com.alt.Start", "@mipmap/start_icon");
        m.add("com.pkg", "package_icon");
        m.add("com.bad", "@another.app:drawable/wrong");
        m.add("com.bad/.Activity", "file:///wrong");
        m.add("ComponentInfo{com.test/.Main}", "different");
        assert "launcher_icon".equals(m.get("com.test","com.test.Main"));
        assert "other_icon".equals(m.get("com.test","com.test.Other$Alias"));
        assert "start_icon".equals(m.get("com.alt","com.alt.Start"));
        assert "launcher_icon".equals(m.get("com.test",null));
        assert "package_icon".equals(m.get("com.pkg",null));
        assert m.get("com.bad",null)==null;
        assert m.get("com.not_mapped",null)==null;
        assert m.get(null,null)==null;
        System.out.println("PASS icon pack mapping and safe resource names");
    }
}
