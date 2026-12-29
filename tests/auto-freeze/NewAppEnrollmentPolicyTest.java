package za.co.edgeswitch.sidebar;
import java.util.HashSet;
import java.util.Set;
public final class NewAppEnrollmentPolicyTest {
    private static void check(boolean value) { if(!value)throw new AssertionError(); }
    public static void main(String[] args) {
        Set<String> seen=new HashSet<>();
        long since=1000;
        check(!NewAppEnrollmentPolicy.newlyInstalled("preexisting",999,since,seen,false));
        seen.add(NewAppEnrollmentPolicy.identity("old",999));
        check(!NewAppEnrollmentPolicy.newlyInstalled("old",999,since,seen,true));
        check(NewAppEnrollmentPolicy.newlyInstalled("live",1001,since,seen,true));
        check(NewAppEnrollmentPolicy.newlyInstalled("offline",1001,since,seen,false));
        seen.add(NewAppEnrollmentPolicy.identity("live",1001));
        check(!NewAppEnrollmentPolicy.newlyInstalled("live",1001,since,seen,false));
        check(!NewAppEnrollmentPolicy.newlyInstalled("live",1001,since,seen,true));
        check(NewAppEnrollmentPolicy.newlyInstalled("live",2000,since,seen,true));
        check(!NewAppEnrollmentPolicy.newlyInstalled("off",2000,0,seen,true));
        check(NewAppEnrollmentPolicy.newlyInstalled("clock_changed",900,since,seen,true));
        check(!NewAppEnrollmentPolicy.newlyInstalled("clock_changed",900,since,seen,false));
        System.out.println("PASS: installation identity, no old apps, upgrade/deselection deduplication and offline catch-up.");
    }
}
