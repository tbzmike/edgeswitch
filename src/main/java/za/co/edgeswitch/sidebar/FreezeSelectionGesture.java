package za.co.edgeswitch.sidebar;

/** A stationary checkbox tap and a vertical sweep have separate routes. */
final class FreezeSelectionGesture {
    private FreezeSelectionGesture(){}
    static boolean isDrag(float dx,float dy,int slop){
        return Math.abs(dy)>slop && Math.abs(dy)>Math.abs(dx);
    }
    static boolean isTap(float dx,float dy,int slop){
        return Math.abs(dx)<=slop && Math.abs(dy)<=slop;
    }
}
