package za.co.edgeswitch.sidebar;

/** Stable bit identities keep existing swipe-up choices and backups intact. */
final class HandleActionsPolicy {
    static final String PREF="sidebar_handle_swipe_up_actions";
    static final int CALCULATOR=1, SCANNER=2, SEARCH=4, WIFI=8, BLUETOOTH=16, SETTINGS=32;
    static final int MEDIA_PLAY_PAUSE=1<<6, MEDIA_NEXT=1<<7, MEDIA_PREVIOUS=1<<8,
            VOLUME_UP=1<<9, VOLUME_DOWN=1<<10, VOLUME_MUTE=1<<11, VOLUME_PANEL=1<<12,
            DIALER=1<<13, ALARMS=1<<14, HOME=1<<15,
            RECENTS=1<<16, NOTIFICATIONS=1<<17, QUICK_SETTINGS=1<<18,
            LOCK_SCREEN=1<<19, SCREENSHOT=1<<20, TORCH=1<<21,
            INTERNET=1<<22, DISPLAY=1<<23, BATTERY=1<<24, NFC=1<<25,
            LOCATION=1<<26, AIRPLANE=1<<27, VPN=1<<28, MOBILE_NETWORK=1<<29;
    static final int ALL=(1<<30)-1;
    static final int ACCESSIBILITY=RECENTS|NOTIFICATIONS|QUICK_SETTINGS|LOCK_SCREEN|SCREENSHOT;
    private HandleActionsPolicy() {}
    static boolean valid(int mask){return mask>=0&&(mask&~ALL)==0;}
    static int safe(int mask){return valid(mask)?mask:0;}
    static boolean single(int action){return action!=0&&valid(action)&&Integer.bitCount(action)==1;}
    static boolean needsAccessibility(int action){return single(action)&&(action&ACCESSIBILITY)!=0;}
    static int[] selected(int mask){
        int valid=safe(mask);
        int[] result=new int[Integer.bitCount(valid)];
        int i=0;
        for(int action=CALCULATOR;action<=MOBILE_NETWORK;action<<=1)
            if((valid&action)!=0)result[i++]=action;
        return result;
    }
}
