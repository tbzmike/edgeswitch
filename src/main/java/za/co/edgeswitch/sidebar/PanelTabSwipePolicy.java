package za.co.edgeswitch.sidebar;

/** Visible-tab order only. No wrapping or navigation from a hidden tab. */
final class PanelTabSwipePolicy {
    static final int NONE=Integer.MIN_VALUE;
    static final int CARD_UNKNOWN=0,CARD_PLAIN=1,CARD_GREEN=2;
    static final int BLOCKED=0,CLOSE=1,TAB=2;
    /**
     * The rendered badge at DOWN is the routing authority, not whether the
     * package is currently closable. A green card without close permission
     * must never turn into a navigation gesture. Child controls keep taps.
     */
    static int cardRoute(int kind,boolean childControl,boolean closeEligible,int tabOrigin){
        if(childControl)return BLOCKED;
        if(kind==CARD_GREEN)return closeEligible?CLOSE:BLOCKED;
        if(kind==CARD_PLAIN&&tabOrigin!=NONE)return TAB;
        return BLOCKED;
    }
    private PanelTabSwipePolicy(){}
    static int adjacent(int origin,boolean next,int[] ids,boolean[] visible){
        if(ids==null||visible==null||ids.length!=visible.length)return NONE;
        int at=-1;for(int i=0;i<ids.length;i++)if(ids[i]==origin&&visible[i]){at=i;break;}
        if(at<0)return NONE;
        int step=next?1:-1;
        for(int i=at+step;i>=0&&i<ids.length;i+=step)if(visible[i])return ids[i];
        return NONE;
    }
}
