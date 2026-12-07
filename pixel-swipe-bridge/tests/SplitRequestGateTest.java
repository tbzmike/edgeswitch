package za.co.edgeswitch.pixelsearch;

public final class SplitRequestGateTest {
    public static void main(String[] ignored) {
        String edge="za.co.edgeswitch.sidebar";
        check(true,true,edge,100,100);
        check(true,true,edge,100,2600);
        check(false,true,edge,100,2601);
        check(false,true,edge,101,100);
        check(false,true,edge,-1,100);
        check(false,true,null,100,100);
        check(false,true,"za.co.edgeswitch.pixelpreview",100,100);
        check(false,false,edge,100,100);
        System.out.println("SplitRequestGateTest: 8 checks passed");
    }
    private static void check(boolean expected,boolean ordered,String caller,long when,long now) {
        if(SplitRequestGate.accepts(ordered,caller,when,now)!=expected) throw new AssertionError();
    }
}
