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
        check(HandleSwipe.beside(0,40,400,60,4)==44,"left");
        check(HandleSwipe.beside(360,40,400,60,4)==296,"right");
        check(HandleSwipe.beside(160,50,400,60,4)==214,"movable handle");
        check(HandleSwipe.listBackground(RecentTaskState.IN_MEMORY),"green dot for background");
        check(!HandleSwipe.listBackground(RecentTaskState.FOREGROUND),"no foreground app");
        check(!HandleSwipe.listBackground(RecentTaskState.NOT_RUNNING),"no inactive app");
        System.out.println("PASS: handle swipe direction, opt-in, icon strip placement and task states");
    }
    private static void check(boolean pass,String label){if(!pass)throw new AssertionError(label);}
}
