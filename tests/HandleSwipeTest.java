package za.co.edgeswitch.sidebar;

public final class HandleSwipeTest {
    public static void main(String[] args) {
        check(!HandleSwipe.running(false,true,0,100,24),"off");
        check(!HandleSwipe.running(true,false,0,100,24),"hold/drag is not a swipe");
        check(!HandleSwipe.running(true,true,0,23,24),"short down");
        check(!HandleSwipe.running(true,true,0,-100,24),"up");
        check(!HandleSwipe.running(true,true,-100,20,24),"inward from right");
        check(!HandleSwipe.running(true,true,100,20,24),"inward from left");
        check(!HandleSwipe.running(true,true,80,80,24),"diagonal remains normal");
        check(HandleSwipe.running(true,true,-15,70,24),"natural downward swipe");
        check(HandleSwipe.running(true,true,15,70,24),"natural downward swipe mirrored");
        check(HandleSwipe.releasedSwipe(false,false,160,500,-100,5,24),"coalesced inward swipe");
        check(HandleSwipe.releasedSwipe(false,false,160,500,0,100,24),"coalesced down swipe");
        check(!HandleSwipe.releasedSwipe(false,true,600,500,-100,5,24),"held drag stays held");
        check(!HandleSwipe.releasedSwipe(false,false,160,500,8,5,24),"short tap stays tap");
        check(!HandleSwipe.actions(false,true,0,-100,24),"up disabled");
        check(!HandleSwipe.actions(true,true,0,100,24),"down remains separate");
        check(!HandleSwipe.actions(true,false,0,-100,24),"drag not up");
        check(!HandleSwipe.actions(true,true,0,-23,24),"short up");
        check(!HandleSwipe.actions(true,true,-100,-20,24),"right inward remains a panel swipe");
        check(!HandleSwipe.actions(true,true,100,-20,24),"left inward remains a panel swipe");
        check(HandleSwipe.actions(true,true,-15,-70,24),"natural upward swipe");
        check(HandleActionsPolicy.selected(0).length==0,"no actions");
        check(HandleActionsPolicy.selected(1).length==1,"one direct action");
        check(java.util.Arrays.equals(HandleActionsPolicy.selected(19),new int[]{1,2,16}),"menu order");
        check(HandleActionsPolicy.selected(1<<30).length==0,"unknown config disabled");
        check(HandleActionsPolicy.selected(-1).length==0,"negative config disabled");
        check(HandleActionsPolicy.selected(HandleActionsPolicy.ALL).length==30,"complete catalog");
        check(java.util.Arrays.equals(HandleActionsPolicy.selected(1|HandleActionsPolicy.MEDIA_NEXT|HandleActionsPolicy.TORCH),
                new int[]{1,HandleActionsPolicy.MEDIA_NEXT,HandleActionsPolicy.TORCH}),"legacy and new mixed selection");
        check(HandleActionsPolicy.needsAccessibility(HandleActionsPolicy.NOTIFICATIONS)
                &&!HandleActionsPolicy.needsAccessibility(HandleActionsPolicy.VOLUME_UP)
                &&!HandleActionsPolicy.single(HandleActionsPolicy.CALCULATOR|HandleActionsPolicy.SEARCH),"permission and single-action gates");
        check(HandleSwipe.beside(0,40,400,60,4)==44,"left");
        check(HandleSwipe.beside(360,40,400,60,4)==296,"right");
        check(HandleSwipe.beside(160,50,400,60,4)==214,"movable handle");
        check(HandleSwipe.listBackground(RecentTaskState.IN_MEMORY),"green dot for background");
        check(!HandleSwipe.listBackground(RecentTaskState.FOREGROUND),"no foreground app");
        check(!HandleSwipe.listBackground(RecentTaskState.NOT_RUNNING),"no inactive app");
        check(!HandleSwipe.beyondHold(12,-9,8,16),"small release movement isn't a drag");
        check(HandleSwipe.beyondHold(-17,0,8,16),"intentional drag");
        check(HandleSwipe.acceptHeldRelease(true,false,false,false,600,500,false),"vibrated hold launches scanner");
        check(HandleSwipe.acceptHeldRelease(false,false,false,false,600,500,false),"delayed timer still recognizes long hold");
        check(!HandleSwipe.acceptHeldRelease(false,false,false,false,490,500,false),"short tap stays a tap");
        check(!HandleSwipe.acceptHeldRelease(false,true,false,false,900,500,false),"slow swipe stays a swipe");
        check(!HandleSwipe.acceptHeldRelease(true,false,true,false,900,500,false),"drag must not open scanner");
        check(!HandleSwipe.acceptHeldRelease(true,false,false,true,900,500,false),"intentional motion with locked handle is consumed");
        check(!HandleSwipe.acceptHeldRelease(true,false,false,false,900,500,true),"large release movement cannot open scanner");
        System.out.println("PASS: handle swipe direction, opt-in, icon strip placement and task states");
    }
    private static void check(boolean pass,String label){if(!pass)throw new AssertionError(label);}
}
