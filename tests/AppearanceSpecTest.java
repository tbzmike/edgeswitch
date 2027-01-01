package za.co.edgeswitch.sidebar;

public final class AppearanceSpecTest {
    public static void main(String[] args){
        check(AppearanceSpec.decode(AppearanceSpec.DEFAULT.encode())!=null);
        check(AppearanceSpec.decode("2:6:2:#aabbcc").encode().equals("2:6:2:#AABBCC"));
        for(String value:new String[]{"","3:0:0:#112233","0:7:0:#112233","0:0:5:#112233",
                "0:0:0:#FF123456","0:0:0:#ABCDEF\n","0:0:0:#XX2233"})
            check(AppearanceSpec.decode(value)==null);
        int count=0;
        for(int seed=0;seed<=0xffffff;seed+=0x1023)
            for(boolean dark:new boolean[]{false,true}) for(boolean panel:new boolean[]{false,true})
                contrast(seed|0xff000000,dark,panel,count++);
        for(int mode=0;mode<3;mode++) for(int style=0;style<AppearanceSpec.STYLES.length;style++)
            for(int palette=0;palette<AppearanceSpec.PALETTES.length;palette++){
                AppearanceSpec s=new AppearanceSpec(mode,palette,style,0x004219cc);
                check(AppearanceSpec.decode(s.encode()).encode().equals(s.encode()));
                check(s.dark(false)==(mode==2));
                check(s.dark(true)==(mode!=1));
                check(style==1?s.radius(32)>32:style==2?s.radius(32)<32:s.radius(32)==32);
                if(palette!=0)for(boolean dark:new boolean[]{true,false})contrast(s.seed(),dark,true,count++);
            }
        contrast(0xffffffff,true,true,count++);
        contrast(0xffffffff,false,true,count++);
        System.out.println("Appearance: "+count+" contrast scenarios passed; defaults, mode, style and backup encoding verified.");
    }
    private static void contrast(int seed,boolean dark,boolean panel,int i){
        AppearanceSpec.Tones p=new AppearanceSpec.Tones(seed,dark,panel);
        for(int background:new int[]{p.bg,p.panel,p.surface}){
            pair(p.text,background,4.5,seed,i);
            pair(p.sub,background,4.5,seed,i);
        }
        pair(p.onAccent,p.accent,4.5,seed,i);
        pair(p.onContainer,p.container,4.5,seed,i);
        pair(p.outline,p.panel,3,seed,i);
        pair(p.accent,p.bg,4.5,seed,i);
    }
    private static void pair(int a,int b,double min,int seed,int i){
        if(PanelTones.contrast(a,b)<min)
            throw new AssertionError("Contrast "+PanelTones.contrast(a,b)+" < "+min+" seed "+Integer.toHexString(seed)+" case "+i);
    }
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
}
