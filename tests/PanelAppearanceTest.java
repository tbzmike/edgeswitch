package za.co.edgeswitch.sidebar;
public final class PanelAppearanceTest {
    public static void main(String[] args) {
        eq(150,PanelEntrance.distance(860,560,160));
        eq(120,PanelEntrance.distance(860,560,120));
        eq(12,PanelEntrance.distance(410,386,144));
        eq(0,PanelEntrance.distance(410,430,144));
        eq(-120,PanelEntrance.offset(true,120,0));
        eq(120,PanelEntrance.offset(false,120,0));
        eq(0,PanelEntrance.offset(true,120,1));
        eq(0,PanelEntrance.offset(false,120,1));
        eq(0,PanelEntrance.offset(false,120,Float.NaN));
        int base=0xff22282e, primary=0xffa9c7e8, text=0xffe0e6ed, secondary=0xffc5ced9;
        int tinted=PanelTones.tint(base,primary,.12,text,secondary);
        check(tinted!=base && PanelTones.contrast(tinted,text)>=4.5
                && PanelTones.contrast(tinted,secondary)>=4.5);
        int light=PanelTones.tint(0xffeaeef3,0xff375f92,.12,0xff18202b,0xff414955);
        check(light!=0xffeaeef3 && PanelTones.contrast(light,0xff18202b)>=4.5
                && PanelTones.contrast(light,0xff414955)>=4.5);
        int stress=PanelTones.tint(0xff232323,0xffffffff,.95,0xffffffff,0xffd5d5d5);
        check(PanelTones.contrast(stress,0xffd5d5d5)>=4.5);
        eq(0xff808080,PanelTones.blend(0xff000000,0xffffffff,.5));
        System.out.println("Centred panel: 13 geometry, entrance direction and light/dark contrast checks passed.");
    }
    private static void eq(int expected,int actual){ if(expected!=actual) throw new AssertionError(expected+" "+actual); }
    private static void check(boolean ok){if(!ok) throw new AssertionError();}
}
