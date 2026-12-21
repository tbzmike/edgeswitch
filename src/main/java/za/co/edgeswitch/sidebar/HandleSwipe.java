package za.co.edgeswitch.sidebar;

/** Dedicated vertical swipes have a narrow direction and is decided only on release. */
final class HandleSwipe {
    private HandleSwipe() {}
    static boolean running(boolean enabled,boolean moved,float dx,float dy,int minimum) {
        return enabled&&moved&&dy>=minimum&&Math.abs(dx)<=dy*.55f;
    }
    static boolean actions(boolean enabled,boolean moved,float dx,float dy,int minimum){
        return enabled&&moved&&dy<=-minimum&&Math.abs(dx)<=-dy*.55f;
    }
    static boolean beyondHold(float dx,float dy,int touchSlop,int minimum){
        return Math.max(Math.abs(dx),Math.abs(dy))>Math.max(touchSlop,minimum);
    }
    static boolean acceptHeldRelease(boolean armed,boolean swiped,boolean dragged,
            boolean movedWhileLocked,long elapsed,int holdTimeout,boolean beyondHold){
        return !swiped&&!dragged&&!movedWhileLocked&&!beyondHold&&(armed||elapsed>=holdTimeout);
    }
    static boolean listBackground(int state) {
        return state==RecentTaskState.IN_MEMORY;
    }
    static int beside(int handleLeft,int handleWidth,int available,int listWidth,int gap) {
        int before=handleLeft-gap-listWidth,after=handleLeft+handleWidth+gap;
        boolean toRight=HandlePosition.docksLeft(handleLeft,available,handleWidth);
        if(toRight&&after+listWidth<=available)return after;
        if(before>=0)return before;
        return HandlePosition.fit(after,available,listWidth);
    }
}
