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
    private static double luminance(int v) {
        return .2126f*channel(v>>16&255)+.7152f*channel(v>>8&255)+.0722f*channel(v&255);
    }
    private static double channel(int v) {
        double s=v/255.0;
        return s<=.04045 ? s/12.92 : Math.pow((s+.055)/1.055,2.4);
    }
}
