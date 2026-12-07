package za.co.edgeswitch.pixelsearch;

public final class HandoffWaitTest {
    private static void check(boolean v) { if (!v) throw new AssertionError(); }
    public static void main(String[] args) {
        HandoffWait wait = new HandoffWait();
        check(wait.next(true,true) == HandoffWait.Decision.START);
        wait = new HandoffWait();
        check(wait.next(true,false) == HandoffWait.Decision.WAIT);
        check(wait.next(true,false) == HandoffWait.Decision.WAIT);
        check(wait.next(true,true) == HandoffWait.Decision.START);
        wait = new HandoffWait();
        for (int i=0; i<HandoffWait.RETRIES; i++)
            check(wait.next(true,false) == HandoffWait.Decision.WAIT);
        check(wait.next(true,false) == HandoffWait.Decision.ABANDON);
        check(new HandoffWait().next(false,false) == HandoffWait.Decision.ABANDON);
        System.out.println("PASS: 14 bounded readiness checks");
    }
}
