package za.co.edgeswitch.sidebar;
public final class PanelTabSwipePolicyTest {
    private static void eq(int a,int b){if(a!=b)throw new AssertionError(a+" != "+b);}
    public static void main(String[] args){
        int n=PanelTabSwipePolicy.NONE;
        int[] full={0,1,7,2,3,4,5,6};
        boolean[] shown={true,true,true,true,true,true,true,true};
        eq(PanelTabSwipePolicy.adjacent(7,true,full,shown),2);
        eq(PanelTabSwipePolicy.adjacent(7,false,full,shown),1);
        eq(PanelTabSwipePolicy.adjacent(0,false,full,shown),n);
        eq(PanelTabSwipePolicy.adjacent(6,true,full,shown),n);
        shown[2]=false;
        eq(PanelTabSwipePolicy.adjacent(1,true,full,shown),2);
        eq(PanelTabSwipePolicy.adjacent(2,false,full,shown),1);
        eq(PanelTabSwipePolicy.adjacent(7,true,full,shown),n);
        int[] compact={1,7};
        eq(PanelTabSwipePolicy.adjacent(1,true,compact,new boolean[]{true,true}),7);
        eq(PanelTabSwipePolicy.adjacent(7,false,compact,new boolean[]{true,true}),1);
        eq(PanelTabSwipePolicy.adjacent(7,true,compact,new boolean[]{true,true}),n);
        eq(PanelTabSwipePolicy.adjacent(1,true,compact,new boolean[]{true,false}),n);
        System.out.println("PASS visible tab order, hidden Running skipped, Compact pair only and no wrap.");
    }
}
