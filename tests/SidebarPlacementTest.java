package za.co.edgeswitch.sidebar;

public final class SidebarPlacementTest {
    public static void main(String[] args) {
        eq(SidebarPlacement.CENTER,SidebarPlacement.DEFAULT);
        for(int i=0;i<=2;i++) eq(i,SidebarPlacement.normalize(i));
        eq(SidebarPlacement.CENTER,SidebarPlacement.normalize(-1));
        eq(SidebarPlacement.CENTER,SidebarPlacement.normalize(3));
        eq(SidebarPlacement.LEFT,SidebarPlacement.choose(-1,300));
        eq(SidebarPlacement.LEFT,SidebarPlacement.choose(99.5f,300));
        eq(SidebarPlacement.CENTER,SidebarPlacement.choose(100,300));
        eq(SidebarPlacement.CENTER,SidebarPlacement.choose(150,300));
        eq(SidebarPlacement.CENTER,SidebarPlacement.choose(199.5f,300));
        eq(SidebarPlacement.RIGHT,SidebarPlacement.choose(200,300));
        eq(SidebarPlacement.RIGHT,SidebarPlacement.choose(999,300));
        eq(SidebarPlacement.CENTER,SidebarPlacement.choose(Float.NaN,300));
        eq(SidebarPlacement.CENTER,SidebarPlacement.choose(0,0));
        eq(SidebarPlacement.LEFT,SidebarPlacement.next(SidebarPlacement.RIGHT));
        eq(SidebarPlacement.CENTER,SidebarPlacement.next(SidebarPlacement.LEFT));
        eq(SidebarPlacement.RIGHT,SidebarPlacement.next(SidebarPlacement.CENTER));
        System.out.println("Sidebar placement: 18 checks passed");
    }
    private static void eq(int expected,int actual) {
        if(expected!=actual) throw new AssertionError(expected+" != "+actual);
    }
}
