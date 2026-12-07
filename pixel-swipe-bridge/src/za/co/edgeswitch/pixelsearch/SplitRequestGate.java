package za.co.edgeswitch.pixelsearch;

final class SplitRequestGate {
    private SplitRequestGate(){}
    static boolean accepts(boolean ordered,String sender,long issued,long now) {
        return ordered && "za.co.edgeswitch.sidebar".equals(sender)
                && issued>=0 && now>=issued && now-issued<=2500;
    }
}
