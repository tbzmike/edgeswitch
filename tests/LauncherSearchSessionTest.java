package za.co.edgeswitch.sidebar;

public final class LauncherSearchSessionTest {
    private static int finished, dismissed;
    private static void check(boolean pass, String name) {
        if (!pass) throw new AssertionError(name);
    }

    public static void main(String[] args) {
        LauncherSearchSession s = new LauncherSearchSession();
        long first = s.begin(() -> finished++);
        check(first > 0, "session opened");
        check(s.begin(() -> finished += 100) == 0, "ignore duplicate opens");
        check(s.attachPanel(first, () -> dismissed++), "panel linked");
        check(!s.attachPanel(first, () -> dismissed += 100), "no duplicate bind");
        s.activityLeft(first);
        s.activityLeft(first);
        s.panelClosed(first);
        check(dismissed == 1 && finished == 0, "Home dismisses exactly once");

        long second = s.begin(() -> { finished++; s.activityLeft(first); });
        check(second != first, "new generation");
        check(!s.attachPanel(first, () -> dismissed += 100), "reject stale starts");
        check(s.attachPanel(second, () -> dismissed++), "accept current panel");
        s.panelClosed(second);
        s.activityLeft(second);
        check(dismissed == 1 && finished == 1, "closing the panel finishes only its activity");

        long third = s.begin(() -> finished++);
        s.activityLeft(third);
        check(!s.attachPanel(third, () -> dismissed += 100), "quick Home before service starts cannot open a panel");
        long fourth = s.begin(() -> finished++);
        check(s.attachPanel(fourth, () -> dismissed++), "fresh swipe after quick Home");
        s.panelClosed(third);
        check(finished == 1, "stale close does not finish new activity");
        s.panelClosed(fourth);
        check(finished == 2, "new panel closes normally");
        System.out.println("PASS: 13 launcher search lifetime cases");
    }
}
