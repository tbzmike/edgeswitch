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
        eq(HandlePosition.dockX(false,400,32,0),368);
        feq(HandlePosition.markCenter(0,400,32,8),4);
        feq(HandlePosition.markCenter(368,400,32,8),28);
        feq(HandlePosition.markCenter(184,400,32,8),16);
        feq(HandlePosition.markCenter(18,400,32,8),10);
        feq(HandlePosition.markCenter(350,400,32,8),22);
        feq(HandlePosition.markCenter(0,28,32,8),16);
        feq(HandlePosition.markCenter(0,48,32,8),4);
        feq(HandlePosition.markCenter(16,48,32,8),28);
        eq(HandlePosition.markAlpha(255,0),0);
        eq(HandlePosition.markAlpha(255,50),128);
        eq(HandlePosition.markAlpha(204,50),102);
        eq(HandlePosition.markAlpha(255,100),255);
        eq(HandlePosition.markAlpha(255,101),255);
        System.out.println("Handle positioning: free drag fractions, legacy migration, edge snap, bottom and IME bounds passed.");
    }
    private static void feq(float a,float b){if(Math.abs(a-b)>.01f)throw new AssertionError(a+" != "+b);}
    private static void eq(int a,int b){if(a!=b)throw new AssertionError(a+" != "+b);}
}
