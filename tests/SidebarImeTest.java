package za.co.edgeswitch.sidebar;

final class SidebarImeTest {
    private static void expect(boolean expected,int display,int visible,int nav,int min) {
        if(expected!=SidebarImePolicy.legacyVisible(display,visible,nav,min)) throw new AssertionError(visible);
    }
    public static void main(String[] args) {
        expect(false,1600,1600,0,160);
        expect(false,1600,1504,96,160);
        expect(false,1600,1504,0,160);
        expect(true,1600,1024,96,160);
        expect(true,1600,1344,96,160);
        expect(false,1600,1345,96,160);
        expect(false,1600,0,0,160);
        expect(false,1600,1700,0,160);
        System.out.println("Sidebar IME: 8 geometry cases passed (legacy apps and system bars).");
    }
}
