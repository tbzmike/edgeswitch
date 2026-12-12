package za.co.edgeswitch.pixelsearch;

public final class HandoffWaitTest {
    private static void expect(long ms, boolean eligible, boolean ready, HandoffWait.Policy policy,
                               HandoffWait.Decision decision) {
        if (HandoffWait.next(ms, eligible, ready, policy) != decision)
            throw new AssertionError(ms + " " + eligible + " " + ready + " " + policy);
    }

    public static void main(String[] args) {
        HandoffWait.Policy pending = HandoffWait.Policy.PENDING;
        HandoffWait.Policy allow = HandoffWait.Policy.ALLOW;
        HandoffWait.Policy deny = HandoffWait.Policy.DENY;
        HandoffWait.Decision wait = HandoffWait.Decision.WAIT;
        HandoffWait.Decision start = HandoffWait.Decision.START;
        HandoffWait.Decision abandon = HandoffWait.Decision.ABANDON;
        expect(0,true,false,pending,wait);
        expect(0,true,true,pending,wait);
        expect(0,true,true,allow,start);
        expect(500,true,false,allow,wait);
        expect(650,true,true,allow,start);
        expect(900,true,true,pending,wait);
        expect(1320,true,true,allow,start);
        expect(1480,true,false,allow,wait);
        expect(1499,true,true,allow,start);
        expect(1500,true,true,allow,abandon);
        expect(1600,true,true,pending,abandon);
        expect(250,true,true,deny,abandon);
        expect(250,true,false,deny,abandon);
        expect(150,false,true,allow,abandon);
        expect(150,false,false,pending,abandon);
        if (HandoffWait.delay(1480,false) != 20 || HandoffWait.delay(500,true) != 1000
                || HandoffWait.delay(500,false) != 55) throw new AssertionError("bounded scheduling");
        System.out.println("PASS: 18 handoff timing/gating checks");
    }
}
