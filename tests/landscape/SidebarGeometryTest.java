package za.co.edgeswitch.sidebar;

public final class SidebarGeometryTest {
    private static void check(boolean yes,String reason) {
        if(!yes) throw new AssertionError(reason);
    }
    public static void main(String[] args) {
        check(!SidebarGeometry.widePanel(360,700,510),"normal portrait");
        check(SidebarGeometry.widePanel(750,340,510),"phone landscape");
        check(!SidebarGeometry.widePanel(499,320,510),"narrow split window");
        check(SidebarGeometry.width(750,20,348,570,true)==540,"use additional landscape width");
        check(SidebarGeometry.width(240,25,348,570,false)==215,"small portrait remains on screen");
        check(SidebarGeometry.height(350,16,610)==334,"fits saved landscape bounds");
        check(SidebarGeometry.menuLimit(180,130)==77,"bound menu so results and controls fit");
        check(SidebarGeometry.height(0,16,610)==1,"temporary zero bounds are safe");
        check(SidebarGeometry.settingsColumns(710,340),"two-column settings");
        check(!SidebarGeometry.settingsColumns(440,350),"settings stack in a narrow window");
        System.out.println("PASS: 10 EdgeSwitch landscape geometry checks");
    }
}
