package za.co.edgeswitch.sidebar;

public final class GestureTest {
    private static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        int slop=12;
        check(FreezeSelectionGesture.isTap(0,0,slop));
        check(FreezeSelectionGesture.isTap(4,-6,slop));
        check(!FreezeSelectionGesture.isDrag(4,-6,slop));
        check(!FreezeSelectionGesture.isDrag(13,-5,slop));
        check(!FreezeSelectionGesture.isTap(13,-5,slop));
        check(FreezeSelectionGesture.isDrag(3,18,slop));
        check(FreezeSelectionGesture.isDrag(-3,-18,slop));
        check(!FreezeSelectionGesture.isTap(3,18,slop));
        System.out.println("Freezer tap and drag slop tests passed.");
    }
}
