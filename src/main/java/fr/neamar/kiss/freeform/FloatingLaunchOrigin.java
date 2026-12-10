package fr.neamar.kiss.freeform;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads Android's recorded caller for an exact, recently launched activity. */
final class FloatingLaunchOrigin {
    private static final Pattern HISTORY = Pattern.compile(
            "\\*?\\s*Hist\\s+#\\d+: ActivityRecord\\{\\S+ u(\\d+) (\\S+) t(\\d+)(?:[ }].*)?");
    private static final Pattern CALLER = Pattern.compile(
            "launchedFromUid=(\\d+) launchedFromPackage=([\\w.]+).*");
    private static final Pattern RESULT = Pattern.compile(
            "resultTo=ActivityRecord\\{\\S+ u(\\d+) \\S+ t(\\d+)[ }].*");
    private static final Pattern AGE = Pattern.compile(
            ".* lastLaunchTime=-(?:(\\d+)s)?(?:(\\d+)ms)?");

    final int uid, sourceTask;
    final String packageName;

    FloatingLaunchOrigin(int uid, String packageName, int sourceTask) {
        this.uid = uid;
        this.packageName = packageName;
        this.sourceTask = sourceTask;
    }

    boolean matches(int task, int topUid, String topPackage) {
        return uid == topUid && packageName.equals(topPackage) && (sourceTask < 0 || sourceTask == task);
    }

    static FloatingLaunchOrigin read(BufferedReader dump, int task, int user, String component, long maxAge)
            throws IOException {
        String line;
        int uid = -1, source = -1;
        String pkg = null;
        boolean matching = false;
        while ((line = dump.readLine()) != null) {
            line = line.trim();
            Matcher header = HISTORY.matcher(line);
            if (header.matches()) {
                if (matching) return null;
                matching = Integer.parseInt(header.group(1)) == user
                        && component.equals(header.group(2)) && Integer.parseInt(header.group(3)) == task;
                continue;
            }
            if (!matching) continue;
            Matcher caller = CALLER.matcher(line);
            if (caller.matches()) {
                uid = Integer.parseInt(caller.group(1));
                pkg = caller.group(2);
            }
            Matcher result = RESULT.matcher(line);
            if (result.matches()) {
                if (Integer.parseInt(result.group(1)) != user) return null;
                source = Integer.parseInt(result.group(2));
            }
            Matcher age = AGE.matcher(line);
            if (age.matches()) {
                if (age.group(1) == null && age.group(2) == null) return null;
                long seconds = age.group(1) == null ? 0 : Integer.parseInt(age.group(1));
                long millis = age.group(2) == null ? 0 : Integer.parseInt(age.group(2));
                return uid >= 0 && seconds * 1000 + millis <= maxAge
                        ? new FloatingLaunchOrigin(uid, pkg, source) : null;
            }
        }
        return null;
    }
}
