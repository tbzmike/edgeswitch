package za.co.edgeswitch.sidebar;

/** Visible-tab order only. No wrapping or navigation from a hidden tab. */
final class PanelTabSwipePolicy {
    static final int NONE=Integer.MIN_VALUE;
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
