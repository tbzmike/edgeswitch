package za.co.edgeswitch.sidebar;

import java.util.Locale;

/** Small, validated, backup-safe appearance preference. No I/O in the color engine. */
final class AppearanceSpec {
    static final String KEY="appearance_v1";
    static final String[] MODES={"Follow system","Light","Dark"};
    static final String[] PALETTES={"Wallpaper","Lagoon","Jade","Ember","Orchid","Graphite","Custom"};
    static final String[] STYLES={"Soft","Arc","Outline","Glass cards","Separate cards"};
    private static final int[] SEEDS={0,0xff168db6,0xff128165,0xffd96a32,0xffa55acc,0xff647183};
    static final int CUSTOM=6, DEFAULT_SEED=0xff2787b5;
    static final AppearanceSpec DEFAULT=new AppearanceSpec(0,0,0,DEFAULT_SEED);
    final int mode,palette,style,custom;
    AppearanceSpec(int mode,int palette,int style,int custom) {
        this.mode=mode;this.palette=palette;this.style=style;this.custom=custom|0xff000000;
    }
    boolean dark(boolean system){return mode==2 || (mode==0 && system);}
    int seed(){return palette==CUSTOM?custom:SEEDS[palette];}
    String hex(){return String.format(Locale.ROOT,"#%06X",custom&0xffffff);}
    String encode(){return mode+":"+palette+":"+style+":"+hex();}
    static AppearanceSpec decode(String s){
        if(s==null||s.length()!=13||s.charAt(1)!=':'||s.charAt(3)!=':'||s.charAt(5)!=':'||s.charAt(6)!='#')
            return null;
        int mode=s.charAt(0)-'0',palette=s.charAt(2)-'0',style=s.charAt(4)-'0',hex=0;
        if(mode<0||mode>=MODES.length||palette<0||palette>=PALETTES.length||style<0||style>=STYLES.length)
            return null;
        for(int i=7;i<13;i++){
            char c=s.charAt(i);
            int d=c>='0'&&c<='9'?c-'0':c>='a'&&c<='f'?c-'a'+10:c>='A'&&c<='F'?c-'A'+10:-1;
            if(d<0)return null;
            hex=(hex<<4)|d;
        }
        return new AppearanceSpec(mode,palette,style,hex);
    }
    boolean separateCards(){return style==3||style==4;}
    boolean glassCards(){return style==3;}
    boolean floatingCards(){return style==4;}
    int radius(int normal) {
        if(separateCards())return normal>=28?32:Math.max(18,normal);
        if(style==1)return normal>=28?normal+8:normal+Math.min(normal,12);
        if(style==2)return normal>=28?14:Math.min(normal,8);
        return normal;
    }
    static int toward(int seed,int end,int text,double desired){
        // Find the nearest tone on the ramp, including extreme custom colors.
        for(int i=0;i<100;i++){
            int tone=PanelTones.blend(seed,end,i*.01);
            if(PanelTones.contrast(tone,text)>=desired)return tone;
        }
        return end;
    }
    static final class Tones {
        final int bg,panel,surface,text,sub,accent,onAccent,container,onContainer,outline;
        Tones(int seed,boolean dark,boolean sidebar){
            int neutral=dark?0xff131419:0xfffaf9fc;
            int mid=dark?0xff212229:0xffeeeff4;
            int high=dark?0xff2b2d35:0xffe3e6ee;
            int top=dark?0xff373a44:0xffdbe0ea;
            text=dark?0xfff4f4f7:0xff161820;
            sub=dark?0xffccd0d9:0xff404550;
            bg=PanelTones.tint(neutral,seed,.035,text,sub);
            panel=PanelTones.tint(sidebar?high:mid,seed,sidebar?.095:.065,text,sub);
            surface=PanelTones.tint(top,seed,.085,text,sub);
            onAccent=dark?0xff121419:0xffffffff;
            accent=toward(PanelTones.blend(seed,dark?0xffffffff:0xff000000,dark?.28:.10),
                    dark?0xffffffff:0xff000000,onAccent,5.15);
            container=PanelTones.blend(seed,dark?0xff171821:0xffffffff,dark?.72:.78);
            onContainer=dark?text:0xff161820;
            outline=toward(PanelTones.blend(seed,dark?0xffd6d6df:0xff424852,.64),
                    dark?0xffffffff:0xff000000,panel,3.1);
        }
    }
}
