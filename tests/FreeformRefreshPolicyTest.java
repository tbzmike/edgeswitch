package fr.neamar.kiss.freeform;

/** Covers quiet-mode scheduling without an emulator or Android framework stubs. */
public final class FreeformRefreshPolicyTest {
    private static void expect(long wanted,boolean interactive,boolean nativeWindow,
                               boolean live,boolean missing,boolean keyboard,boolean overlap) {
        long actual=FreeformRefreshPolicy.next(interactive,nativeWindow,live,missing,keyboard,overlap);
        if (actual!=wanted) throw new AssertionError(wanted+" != "+actual);
    }

    public static void main(String[] args) {
        expect(0,false,true,true,true,true,true);       // Screen off, all other signals ignored.
        expect(0,false,false,true,false,false,false);  // Screen off, visible live preview before lock.
        expect(0,true,false,false,false,false,false);  // Dormant journal/icon bubbles only.
        expect(0,true,false,false,false,true,true);    // Stale IME/overlap hints cannot keep it alive.
        expect(1800,true,true,false,false,false,false);
        expect(750,true,true,true,false,true,false);
        expect(1200,true,true,false,false,false,true);
        expect(4000,true,false,true,false,false,false);
        expect(650,true,false,false,true,false,false);
        expect(650,true,false,true,true,false,false);
        System.out.println("Idle floating cadence: all 10 checks passed.");
    }
}
