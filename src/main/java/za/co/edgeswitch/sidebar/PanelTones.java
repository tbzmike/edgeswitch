package za.co.edgeswitch.sidebar;

/** Optionally harmonize a system neutral toward its system primary without losing text contrast. */
final class PanelTones {
    private PanelTones() {}
    static int tint(int base,int accent,double amount,int onPrimaryText,int onSecondaryText) {
        for (double w=amount;w>0.002;w*=.5) {
            int candidate=blend(base,accent,w);
            if (contrast(candidate,onPrimaryText)>=4.5 && contrast(candidate,onSecondaryText)>=4.5) return candidate;
        }
        return base;
    }
    static int blend(int a,int b,double w) {
        int result=0xff000000;
        for(int shift=0;shift<=16;shift+=8)
            result|=(int)Math.round((a>>shift&255)*(1-w)+(b>>shift&255)*w)<<shift;
        return result;
    }
    static double contrast(int a,int b) {
        double first=luminance(a), second=luminance(b);
        return (Math.max(first,second)+.05)/(Math.min(first,second)+.05);
    }
    // A separate semantic role, not the theme accent, which may be near normal text.
    private static final int[] SAVED_COLORS={
        0xff005278,0xff004d40,0xff613184,0xff922b4a,
        0xff86d7ff,0xff76ebc3,0xffddbcff,0xffffafc5,
        0xff00283c,0xff291538,0xffc7ecff,0xffffd6ea
    };
    static int savedSearch(int background,int text,int secondary) {
        int best=contrast(background,0xff000000)>contrast(background,0xffffffff)?0xff000000:0xffffffff;
        int separation=-1;
        for(int candidate:SAVED_COLORS) {
            if(contrast(background,candidate)<4.5)continue;
            int delta=Math.min(colorDistance(candidate,text),colorDistance(candidate,secondary));
            if(delta>separation){best=candidate;separation=delta;}
        }
        return best;
    }
    static int colorDistance(int a,int b) {
        int r=(a>>16&255)-(b>>16&255),g=(a>>8&255)-(b>>8&255),bl=(a&255)-(b&255);
        return r*r+g*g+bl*bl;
    }
    private static double luminance(int v) {
        return .2126f*channel(v>>16&255)+.7152f*channel(v>>8&255)+.0722f*channel(v&255);
    }
    private static double channel(int v) {
        double s=v/255.0;
        return s<=.04045 ? s/12.92 : Math.pow((s+.055)/1.055,2.4);
    }
}
