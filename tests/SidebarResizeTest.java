package za.co.edgeswitch.sidebar;

import java.util.Random;
import static za.co.edgeswitch.sidebar.SidebarResize.*;

public final class SidebarResizeTest {
    private static void eq(int a,int b) { if(a!=b)throw new AssertionError(a+" != "+b); }
    private static void check(boolean yes) { if(!yes) throw new AssertionError("frame invariant"); }

    public static void main(String[] args) {
        eq(0,hit(100,200,348,610,11,32));
        eq(0,hit(-1,200,348,610,11,32));
        eq(LEFT,hit(6,200,348,610,11,32));
        eq(RIGHT,hit(340,200,348,610,11,32));
        eq(TOP,hit(174,6,348,610,11,32));
        eq(BOTTOM,hit(174,604,348,610,11,32));
        eq(LEFT|TOP,hit(6,29,348,610,11,32));
        eq(RIGHT|TOP,hit(340,29,348,610,11,32));
        eq(LEFT|BOTTOM,hit(6,599,348,610,11,32));
        eq(RIGHT|BOTTOM,hit(340,599,348,610,11,32));
        eq(0,hit(12,12,348,610,11,32)); // do not intercept the inner corner's content
        for(int[] screen : new int[][]{{393,800},{800,393},{250,230},{1200,2000}}) {
            int w=screen[0],h=screen[1];
            Random random=new Random(496);
            for(int mask : new int[]{LEFT,TOP,RIGHT,BOTTOM,LEFT|TOP,LEFT|BOTTOM,RIGHT|TOP,RIGHT|BOTTOM}) {
                for(int i=0;i<500;i++) {
                    int width=1+random.nextInt(w),height=1+random.nextInt(h);
                    Frame start=new Frame(random.nextInt(w-width+1),random.nextInt(h-height+1),width,height);
                    int dx=random.nextInt(w*4)-w*2,dy=random.nextInt(h*4)-h*2;
                    Frame next=drag(start,mask,dx,dy,w,h,296,300);
                    check(next.left>=0&&next.top>=0&&next.left+next.width<=w&&next.top+next.height<=h);
                    check(next.width>=Math.min(start.width,296)&&next.height>=Math.min(start.height,300));
                    if((mask&LEFT)==0) eq(start.left,next.left);
                    if((mask&RIGHT)==0) eq(start.left+start.width,next.left+next.width);
                    if((mask&TOP)==0) eq(start.top,next.top);
                    if((mask&BOTTOM)==0) eq(start.top+start.height,next.top+next.height);
                    eq(next.left,offset(fraction(next.left,w-next.width),w-next.width));
                    eq(next.top,offset(fraction(next.top,h-next.height),h-next.height));
                }
            }
        }
        System.out.println("Sidebar resizing: four edges, four corners, fixed opposite edges, touch isolation, bounds and persistence passed.");
    }
}
