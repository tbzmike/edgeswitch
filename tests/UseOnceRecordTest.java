package za.co.edgeswitch.sidebar;

public final class UseOnceRecordTest {
    public static void main(String[] args) {
        UseOnceRecord record=UseOnceRecord.decode("10052:2:4:1:0");
        check(record!=null && "10052:2:4:1:0".equals(record.encode()));
        check(record.canRestore(10052,2,4,1,false));
        check(!record.canRestore(10052,2,4,0,false)); // Someone reset package state.
        check(!record.canRestore(10052,2,4,1,true)); // Someone refroze it.
        check(!record.canRestore(10052,2,5,1,false)); // Replacement or app update.
        check(!record.canRestore(10052,3,4,1,false)); // New installation.
        check(!record.canRestore(10053,2,4,1,false)); // Changed UID.
        record=UseOnceRecord.decode("10052:2:4:0:1");
        check(record!=null && record.wasHidden && record.canRestore(10052,2,4,0,false));
        check(!record.canRestore(10052,2,4,0,true));
        for(Object invalid:new Object[]{null,1,"","-1:2:4:1:0","10052:0:4:1:0","10052:5:4:1:0",
                "10052:2:4:0:0","10052:2:4:2:0","10052:2:4:1:yes","10052:2:4:1:1:more"})
            check(UseOnceRecord.decode(invalid)==null);
        System.out.println("PASS: Use once exact post-thaw state, changed package, Dhizuku method and malformed ledger checks.");
    }
    private static void check(boolean condition){if(!condition)throw new AssertionError();}
}
