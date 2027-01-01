package za.co.edgeswitch.sidebar;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Policy shared by the HTTPS release checker and its host checks. */
final class ReleasePolicy {
    static final String API = "https://api.github.com/repos/tbzmike/edgeswitch/releases/latest";
    private static final String PAGE = "https://github.com/tbzmike/edgeswitch/releases/tag/";
    private static final String NUMBER = "(0|[1-9][0-9]{0,8})";
    private static final Pattern VERSION = Pattern.compile("v?" + NUMBER + "[.]" + NUMBER + "(?:[.]" + NUMBER + ")?");

    private ReleasePolicy() {}

    static int compare(String first, String second) {
        Matcher left = parsed(first);
        Matcher right = parsed(second);
        for (int i = 1; i <= 3; i++) {
            int diff = Integer.compare(part(left, i), part(right, i));
            if (diff != 0) return diff;
        }
        return 0;
    }

    private static int part(Matcher version, int index) {
        String part = version.group(index);
        return part == null ? 0 : Integer.parseInt(part);
    }

    static String displayVersion(String tag) {
        Matcher match = parsed(tag);
        return match.group(1) + "." + match.group(2) + (match.group(3) == null ? "" : "." + match.group(3));
    }

    static String releasePage(String tag) {
        parsed(tag);
        // Never dispatch an arbitrary URL from release metadata.
        return PAGE + tag;
    }

    static String downloadPage(String tag,String asset) {
        parsed(tag);
        if(!apkName(asset)) throw new IllegalArgumentException("Not an EdgeSwitch release APK");
        return "https://github.com/tbzmike/edgeswitch/releases/download/"+tag+"/"+asset;
    }

    static boolean apkName(String name) {
        if (name == null || !name.matches("[A-Za-z0-9._-]{1,180}")) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return (lower.equals("edgeswitch.apk") || lower.startsWith("edgeswitch-")) && lower.endsWith(".apk")
                && !lower.contains("unsigned") && !lower.contains("preview") && !lower.contains("debug");
    }

    private static Matcher parsed(String version) {
        Matcher matcher = VERSION.matcher(version == null ? "" : version);
        if (!matcher.matches()) throw new IllegalArgumentException("Unrecognized EdgeSwitch version");
        return matcher;
    }
}
