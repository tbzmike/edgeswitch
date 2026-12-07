package za.co.edgeswitch.sidebar;

/** Side/corner hit zones and anchor-preserving resize math in the usable display frame. */
final class SidebarResize {
    static final int LEFT=1, TOP=2, RIGHT=4, BOTTOM=8;
    private static final int SCALE=10000;
    private SidebarResize() {}

    static int hit(float x,float y,int width,int height,int rim,int corner) {
        if (x<0||x>=width||y<0||y>=height||rim<1) return 0;
        int edges=0;
        if(x<rim) edges|=LEFT;
        else if(x>=width-rim) edges|=RIGHT;
        if(y<rim) edges|=TOP;
        else if(y>=height-rim) edges|=BOTTOM;
        int cornerX=Math.min(corner,width/2), cornerY=Math.min(corner,height/2);
        if ((edges&(TOP|BOTTOM))!=0) {
            if(x<cornerX) edges|=LEFT;
            else if(x>=width-cornerX) edges|=RIGHT;
        }
        if ((edges&(LEFT|RIGHT))!=0) {
            if(y<cornerY) edges|=TOP;
            else if(y>=height-cornerY) edges|=BOTTOM;
        }
        return edges;
    }

    static Frame drag(Frame start,int edges,int dx,int dy,int maxW,int maxH,int minW,int minH) {
        int l=start.left,t=start.top,r=l+start.width,b=t+start.height;
        if((edges&LEFT)!=0) l=bound(l+(long)dx,0,r-Math.min(start.width,minW));
        else if((edges&RIGHT)!=0) r=bound(r+(long)dx,l+Math.min(start.width,minW),maxW);
        if((edges&TOP)!=0) t=bound(t+(long)dy,0,b-Math.min(start.height,minH));
        else if((edges&BOTTOM)!=0) b=bound(b+(long)dy,t+Math.min(start.height,minH),maxH);
        return new Frame(l,t,r-l,b-t);
    }

    static int fraction(int offset,int travel) {
        return travel<=0 ? SCALE/2 : bound(Math.round(SCALE*offset/(double)travel),0,SCALE);
    }

    static int offset(int fraction,int travel) {
        return (int)Math.round(bound(fraction,0,SCALE)*Math.max(0,travel)/(double)SCALE);
    }

    static int bound(long value,int min,int max) { return (int)Math.max(min,Math.min(max,value)); }

    static final class Frame {
        final int left,top,width,height;
        Frame(int left,int top,int width,int height) {
            this.left=left; this.top=top; this.width=width; this.height=height;
        }
    }
}
