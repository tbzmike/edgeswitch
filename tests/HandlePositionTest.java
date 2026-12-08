package za.co.edgeswitch.sidebar;
public final class HandlePositionTest {
    public static void main(String[] args){
        eq(HandlePosition.travel(900,72),414);
        eq(HandlePosition.travel(40,72),0);
        eq(HandlePosition.offset(1001,300),300);
        eq(HandlePosition.offset(-1010,300),-300);
        eq(HandlePosition.offset(500,414),207);
        eq(HandlePosition.offset(HandlePosition.save(-207,414),640),-320);
        eq(HandlePosition.save(90,0),0);
        if(!HandlePosition.docksLeft(140,400,32)||HandlePosition.docksLeft(325,400,32))
            throw new AssertionError("Edge snap");
        if(HandlePosition.top(-1000,1600,120)!=0
                || HandlePosition.top(0,1600,120)!=740
                || HandlePosition.top(1000,1600,120)!=1480
                || HandlePosition.top(1000,80,120)!=0)
            throw new AssertionError("Top-gravity positions must preserve stored handle placement");
        System.out.println("Handle positioning: edge snap, safe bounds and proportional restore passed.");
    }
    private static void eq(int a,int b){if(a!=b)throw new AssertionError(a+" != "+b);}
}
