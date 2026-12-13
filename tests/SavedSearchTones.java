package za.co.edgeswitch.sidebar;
public final class SavedSearchTones {
    public static void main(String[] args) {
        int checked=0;
        for(boolean night:new boolean[]{false,true}){
            for(int i=0;i<4096;i++){
                int rgb=(i&15)*17|((i>>4)&15)*17<<8|((i>>8)&15)*17<<16;
                AppearanceSpec.Tones t=new AppearanceSpec.Tones(rgb|0xff000000,night,true);
                int seen=PanelTones.savedSearch(t.bg,t.text,t.sub);
                if(PanelTones.contrast(seen,t.bg)<4.5 || PanelTones.colorDistance(seen,t.text)<900
                        || PanelTones.colorDistance(seen,t.sub)<900)throw new AssertionError(Integer.toHexString(rgb));
                checked++;
            }
        }
        for(int b:new int[]{0xfff4f5fb,0xff2e343f,0xff151922,0xfff8edd9}){
            boolean dark=(b&255)<128;
            int text=dark?0xffeeeeee:0xff161616, sub=dark?0xffcccccc:0xff444444;
            int tone=PanelTones.savedSearch(b,text,sub);
            if(PanelTones.contrast(tone,b)<4.5||tone==text||tone==sub)throw new AssertionError();
        }
        System.out.println("PASS: "+checked+" light/dark custom backgrounds and representative system wallpaper tones.");
    }
}
