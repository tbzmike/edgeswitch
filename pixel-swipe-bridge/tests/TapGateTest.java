package za.co.edgeswitch.pixelsearch;

public final class TapGateTest {
    private static final TapGate g = new TapGate();
    private static boolean e(int action,int pointer,float x,float y,long ms) {
        return g.event(action,pointer,x,y,ms,300,56,8,500);
    }
    private static void check(boolean x,String message) { if(!x) throw new AssertionError(message); }
    public static void main(String[] args) {
        check(!e(1,1,100,20,90),"isolated up");
        check(!e(0,1,100,20,0),"down");
        check(e(1,1,103,21,80),"short in-bounds tap");
        check(!e(1,1,103,21,90),"one handoff per tap");
        e(0,1,100,20,0); e(2,1,115,20,50);
        check(!e(1,1,101,20,70),"swipe then return");
        e(0,1,100,20,0); check(!e(1,1,101,20,500),"long press");
        e(0,1,100,20,0); e(5,2,100,20,15); check(!e(1,1,100,20,30),"multitouch");
        e(0,1,100,20,0); e(3,1,100,20,15); check(!e(1,1,100,20,30),"cancel");
        e(0,1,298,20,0); check(!e(1,1,301,20,30),"outside target on up");
        e(0,1,-1,20,0); check(!e(1,1,1,20,30),"outside target on down");
        e(0,1,100,20,0); check(!e(1,1,100,20,-1),"invalid gesture timestamp");
        System.out.println("PASS: tap redirect gate and rejected gestures, 11 assertions");
    }
}
