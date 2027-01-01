package fr.neamar.kiss.freeform;

import java.io.BufferedReader;
import java.io.StringReader;

public final class FloatingLaunchOriginTest {
    private static final String SETTINGS =
            "    * Hist #0: ActivityRecord{a7b1 u0 com.android.chrome/.Settings t43}\n"
            + "      launchedFromUid=10132 launchedFromPackage=com.android.chrome launchedFromFeature=null userId=0\n";
    private static final String RECENT = "      launchFailed=false launchCount=1 lastLaunchTime=-1s27ms\n";

    public static void main(String[] args) throws Exception {
        FloatingLaunchOrigin origin = read(SETTINGS + RECENT);
        check(origin != null && origin.matches(42, 10132, "com.android.chrome"), "recent in-app launch");
        // Android 15/16 dumpsys aligns history numbers with multiple spaces.
        FloatingLaunchOrigin aligned = read(SETTINGS.replace("Hist #0", "Hist  #0") + RECENT);
        check(aligned != null && aligned.matches(42, 10132, "com.android.chrome"),
                "real aligned history header");
        check(read(SETTINGS.replace("Hist #0", "Hist  #0") + 
                "    * Hist  #1: ActivityRecord{dead u0 com.android.chrome/.Main t44}\n" + RECENT) == null,
                "aligned adjacent record must not donate its launch age");
        check(!origin.matches(42, 10132, "za.co.edgeswitch.sidebar"), "different package");
        check(!origin.matches(42, 10142, "com.android.chrome"), "different UID");
        check(read(SETTINGS.replace("t43}", "t44}") + RECENT) == null, "different task");
        check(read(SETTINGS.replace("u0 ", "u10 ") + RECENT) == null, "different profile");
        check(read(SETTINGS.replace(".Settings", ".Bookmarks") + RECENT) == null, "different activity");
        check(read(SETTINGS + RECENT.replace("-1s27ms", "-2s1ms")) == null, "stale launch");
        check(read(SETTINGS + RECENT.replace("-1s27ms", "0")) == null, "missing launch time");
        check(read(SETTINGS + "    * Hist #0: ActivityRecord{dead u0 com.android.chrome/.Main t44}\n"
                + RECENT) == null, "ignore the next activity record");
        String result = "      resultTo=ActivityRecord{111 u0 com.android.chrome/.Main t42} resultWho=null resultCode=1\n";
        origin = read(SETTINGS + result + RECENT);
        check(origin != null && origin.matches(42, 10132, "com.android.chrome")
                && !origin.matches(45, 10132, "com.android.chrome"), "explicit source task wins");
        check(read(SETTINGS + result.replace("u0 ", "u10 ") + RECENT) == null, "cross-profile result");
        System.out.println("Floating launches: activity, caller, task, profile and launch age checks passed.");
    }

    private static FloatingLaunchOrigin read(String dump) throws Exception {
        return FloatingLaunchOrigin.read(new BufferedReader(new StringReader(dump)),
                43, 0, "com.android.chrome/.Settings", 2000);
    }

    private static void check(boolean value, String name) {
        if (!value) throw new AssertionError(name);
    }
}
