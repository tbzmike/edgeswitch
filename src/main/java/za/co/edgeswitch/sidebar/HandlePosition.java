package za.co.edgeswitch.sidebar;

/** The stored location is proportional to available travel, not to raw screen pixels. */
final class HandlePosition {
    private HandlePosition() {}
    static int bound(int v,int min,int max) {return Math.max(min,Math.min(max,v));}
    static int travel(int safeHeight,int handleHeight) {return Math.max(0,(safeHeight-handleHeight)/2);}
    static int offset(int perMille,int travel) {return Math.round(bound(perMille,-1000,1000)*travel/1000f);}
    // TOP gravity keeps a handle that is already above the keyboard in the same place.
    static int top(int perMille,int safeHeight,int handleHeight) {
        int travel=travel(safeHeight,handleHeight);
        return travel+offset(perMille,travel);
    }
    static int save(int offset,int travel){return travel<=0?0:Math.round(bound(offset,-travel,travel)*1000f/travel);}
    static boolean docksLeft(int x,int width,int handleWidth){return x+handleWidth/2 < width/2;}
    static int range(int available,int size) {return Math.max(0,available-size);}
    static int coordinate(int fraction,int available,int size) {
        return Math.round(bound(fraction,0,1000)*range(available,size)/1000f);
    }
    static int fraction(int top,int available,int size) {
        int range=range(available,size);
        return range==0?0:Math.round(bound(top,0,range)*1000f/range);
    }
    static int fit(int saved,int available,int size) {return bound(saved,0,range(available,size));}
    static int dockX(boolean left,int available,int size,int inset) {
        int space=range(available,size), edge=bound(inset,0,space/2);
        return left?edge:space-edge;
    }
    static int legacyY(int perMille) {return (bound(perMille,-1000,1000)+1000)/2;}
}
