/* SPDX-License-Identifier: GPL-3.0-only. Adapted from Smart S Launcher, commit 29cb8ca. */
package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Converts Android's activity-level foreground records into app-level usage sessions.
 *
 * Android emits a pause/resume pair while one app moves between its own activities. Displaying
 * every pair creates several rows for what the user experienced as one continuous app session.
 * Adjacent records from the same package are therefore joined only when their transition gap is
 * short and no other visible event occurs between them.
 */
public final class AppUsageTimelineCompactor {
    static final long MAX_ACTIVITY_TRANSITION_GAP_MS = 5_000L;

    private AppUsageTimelineCompactor() {
    }

    public static List<AndroidUsageSnapshot.TimelineEntry> compact(
            List<AndroidUsageSnapshot.TimelineEntry> source) {
        List<AndroidUsageSnapshot.TimelineEntry> ordered = new ArrayList<>(source);
        ordered.sort(Comparator.comparingLong(
                (AndroidUsageSnapshot.TimelineEntry entry) -> entry.startMs).reversed());

        List<AndroidUsageSnapshot.TimelineEntry> compacted = new ArrayList<>(ordered.size());
        AndroidUsageSnapshot.TimelineEntry pendingUsage = null;
        for (AndroidUsageSnapshot.TimelineEntry entry : ordered) {
            if (pendingUsage != null && canMerge(pendingUsage, entry)) {
                pendingUsage = merge(pendingUsage, entry);
                continue;
            }

            if (pendingUsage != null) {
                compacted.add(pendingUsage);
                pendingUsage = null;
            }

            if (isAppUsage(entry)) pendingUsage = entry;
            else compacted.add(entry);
        }
        if (pendingUsage != null) compacted.add(pendingUsage);
        return compacted;
    }

    private static boolean canMerge(AndroidUsageSnapshot.TimelineEntry newer,
                                    AndroidUsageSnapshot.TimelineEntry older) {
        if (!isAppUsage(newer) || !isAppUsage(older)) return false;
        if (newer.packageName == null || newer.packageName.isEmpty()
                || !newer.packageName.equals(older.packageName)) {
            return false;
        }

        long gapMs = newer.startMs - effectiveEnd(older);
        return gapMs <= MAX_ACTIVITY_TRANSITION_GAP_MS;
    }

    private static AndroidUsageSnapshot.TimelineEntry merge(AndroidUsageSnapshot.TimelineEntry newer,
                                                      AndroidUsageSnapshot.TimelineEntry older) {
        long startMs = Math.min(newer.startMs, older.startMs);
        long endMs = Math.max(effectiveEnd(newer), effectiveEnd(older));
        String label = isEmpty(newer.appLabel) ? older.appLabel : newer.appLabel;
        return new AndroidUsageSnapshot.TimelineEntry(
                "compact-use:" + newer.packageName + ":" + startMs + ":" + endMs,
                startMs,
                endMs,
                AndroidUsageSnapshot.KIND_APP_USAGE,
                newer.packageName,
                label,
                Math.max(0L, endMs - startMs),
                newer.systemApp || older.systemApp,
                null,
                null,
                null);
    }

    private static boolean isAppUsage(AndroidUsageSnapshot.TimelineEntry entry) {
        return AndroidUsageSnapshot.KIND_APP_USAGE.equals(entry.kind);
    }

    private static long effectiveEnd(AndroidUsageSnapshot.TimelineEntry entry) {
        return Math.max(entry.endMs, entry.startMs + Math.max(0L, entry.durationMs));
    }

    private static boolean isEmpty(String value) {
        return value == null || value.isEmpty();
    }
}
