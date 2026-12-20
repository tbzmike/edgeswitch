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
        java.util.Map<String,Object> eligible=new java.util.HashMap<>();
        java.util.Map<String,Object> stale=new java.util.HashMap<>();
        String owned="10052:2:4:1:0", replaced="10052:2:5:1:0";
        eligible.put("com.example.allowed",owned);
        stale.put("com.example.stale",replaced);
        UseOnceReviewGate review=new UseOnceReviewGate(7,eligible,stale);
        // A UI-supplied map is copied, and protected/unshown apps are absent by design.
        eligible.put("com.example.protected",owned);
        stale.clear();
        check(review.isCurrent(7)&&!review.isCurrent(8));
        check(review.mayFreeze("com.example.allowed",owned));
        check(!review.mayFreeze("com.example.allowed",replaced));
        check(!review.mayFreeze("com.example.protected",owned));
        check(!review.mayFreeze("com.example.stale",replaced));
        check(review.mayDiscard("com.example.stale",replaced));
        check(!review.mayDiscard("com.example.stale",owned));
        check(!review.mayDiscard("com.example.allowed",owned));
        check(!review.mayFreeze("com.example.allowed",null));
        UseOnceReviewGate empty=new UseOnceReviewGate(7,java.util.Collections.emptyMap(),stale);
        check(empty.isCurrent(7)&&!empty.mayFreeze("com.example.allowed",owned));
        check(!new UseOnceReviewGate(-1,eligible,stale).isCurrent(-1));
        System.out.println("PASS: Use once review gates exact approved records only, protects stale rows from refreeze, and rejects outdated reviews.");
    }
    private static void check(boolean condition){if(!condition)throw new AssertionError();}
}
