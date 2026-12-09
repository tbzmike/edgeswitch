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
        eq(HandlePosition.legacyY(-1000),0);
        eq(HandlePosition.legacyY(0),500);
        eq(HandlePosition.legacyY(1000),1000);
        eq(HandlePosition.coordinate(0,900,72),0);
        eq(HandlePosition.coordinate(1000,901,72),829);
        eq(HandlePosition.coordinate(500,400,72),164);
        eq(HandlePosition.fraction(164,400,72),500);
        eq(HandlePosition.coordinate(700,20,72),0);
        eq(HandlePosition.fit(829,570,72),498);
        eq(HandlePosition.dockX(false,400,32,9),359);
        eq(HandlePosition.dockX(true,40,44,9),0);
        System.out.println("Handle positioning: free drag fractions, legacy migration, edge snap, bottom and IME bounds passed.");
    }
    private static void eq(int a,int b){if(a!=b)throw new AssertionError(a+" != "+b);}
}
