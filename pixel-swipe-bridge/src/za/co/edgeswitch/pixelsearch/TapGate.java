package za.co.edgeswitch.pixelsearch;

/** The gesture gate only sees pointer coordinates on the app-drawer search editor. */
final class TapGate {
    // MotionEvent action values, separated here to permit host testing.
    static final int DOWN=0, UP=1, MOVE=2;
    private boolean tracking;
    private float startX, startY;

    boolean event(int action,int pointers,float x,float y,long elapsed,
                  int width,int height,int slop,int longPress) {
        float dx=x-startX,dy=y-startY;
        boolean moved=dx*dx+dy*dy>slop*slop || pointers!=1;
        switch(action) {
            case DOWN:
                startX=x;
                startY=y;
                tracking=pointers==1 && inside(x,y,width,height);
                return false;
            case MOVE:
                if (moved || !inside(x,y,width,height)) tracking=false;
                return false;
            case UP:
                boolean accept=tracking && !moved && inside(x,y,width,height)
                        && elapsed>=0 && elapsed<longPress;
                tracking=false;
                return accept;
            default:
                tracking=false;
                return false;
        }
    }

    private static boolean inside(float x,float y,int width,int height) {
        return x>=0 && x<width && y>=0 && y<height;
    }
}
