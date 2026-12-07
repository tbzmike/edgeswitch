package za.co.edgeswitch.sidebar;
public final class SplitPickerPolicyTest {
    public static void main(String[] ignored) {
        eq(0,SplitPickerPolicy.rank("","solid explorer","pl solidexplorer"));
        eq(0,SplitPickerPolicy.rank("calculator","calculator","com android calculator"));
        eq(1,SplitPickerPolicy.rank("calc","calculator","com android calculator"));
        eq(2,SplitPickerPolicy.rank("exp","solid explorer","pl solidexplorer"));
        eq(5,SplitPickerPolicy.rank("org mozilla firefox","firefox","org mozilla firefox"));
        eq(SearchRank.NO_MATCH,SplitPickerPolicy.rank("audible","chrome","com android chrome"));
        if (!SplitPickerPolicy.distinct("app.one","app.two")
                || SplitPickerPolicy.distinct("app.one","app.one")
                || SplitPickerPolicy.distinct(null,"app.one")
                || SplitPickerPolicy.distinct("app.one",null)) throw new AssertionError("package pair");
        System.out.println("SplitPickerPolicyTest: 10 checks passed");
    }
    private static void eq(int expected,int actual) {
        if(expected!=actual) throw new AssertionError(expected+" != "+actual);
    }
}
