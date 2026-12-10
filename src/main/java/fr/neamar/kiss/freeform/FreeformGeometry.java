package fr.neamar.kiss.freeform;

import android.graphics.Rect;
import java.util.LinkedHashSet;
import java.util.List;

/** A single display-space geometry contract for app content and its decoration. */
final class FreeformGeometry {
    private FreeformGeometry() {}
    static Rect contentArea(Rect screen, int captionHeight) {
        Rect result = new Rect(screen);
        result.top = Math.min(result.bottom - 1, result.top + captionHeight);
        return result;
    }
    static Rect fit(Rect source, Rect area, int minimum) {
        int width = Math.max(1, Math.min(area.width(), Math.max(minimum, source.width())));
        int height = Math.max(1, Math.min(area.height(), Math.max(minimum, source.height())));
        int x = FreeformTaskPolicy.clamp(source.left, area.left, area.right - width);
        int y = FreeformTaskPolicy.clamp(source.top, area.top, area.bottom - height);
        return new Rect(x, y, x + width, y + height);
    }
    static Rect miniaturePosition(Rect saved, Rect area, List<Rect> occupied, int compactSize) {
        Rect preferred = fit(saved, area, 1);
        if (clear(preferred, occupied)) return preferred;
        Rect fullSize = nearestClearPosition(preferred, area, occupied);
        if (fullSize != null) return fullSize;

        // A large popup can leave only a narrow strip. Keep a tappable preview there.
        int side = Math.max(1, Math.min(compactSize, Math.min(area.width(), area.height())));
        int left = preferred.centerX() - side / 2;
        int top = preferred.centerY() - side / 2;
        Rect compact = fit(new Rect(left, top, left + side, top + side), area, 1);
        if (clear(compact, occupied)) return compact;
        Rect clear = nearestClearPosition(compact, area, occupied);
        return clear != null ? clear : compact;
    }

    private static Rect nearestClearPosition(Rect preferred, Rect area, List<Rect> occupied) {
        int width = preferred.width();
        int height = preferred.height();
        LinkedHashSet<Integer> xs = new LinkedHashSet<>();
        LinkedHashSet<Integer> ys = new LinkedHashSet<>();
        xs.add(preferred.left);
        ys.add(preferred.top);
        xs.add(area.left);
        xs.add(area.right - width);
        ys.add(area.top);
        ys.add(area.bottom - height);
        for (Rect obstacle : occupied) {
            xs.add(FreeformTaskPolicy.clamp(obstacle.left - width, area.left, area.right - width));
            xs.add(FreeformTaskPolicy.clamp(obstacle.right, area.left, area.right - width));
            ys.add(FreeformTaskPolicy.clamp(obstacle.top - height, area.top, area.bottom - height));
            ys.add(FreeformTaskPolicy.clamp(obstacle.bottom, area.top, area.bottom - height));
        }
        Rect candidate = new Rect();
        Rect closest = null;
        long bestDistance = Long.MAX_VALUE;
        for (int x : xs) {
            for (int y : ys) {
                long dx = (long) x - preferred.left;
                long dy = (long) y - preferred.top;
                long distance = dx * dx + dy * dy;
                if (distance >= bestDistance) continue;
                candidate.set(x, y, x + width, y + height);
                if (!clear(candidate, occupied)) continue;
                closest = new Rect(candidate);
                bestDistance = distance;
            }
        }
        return closest;
    }

    private static boolean clear(Rect bounds, List<Rect> occupied) {
        for (Rect obstacle : occupied) {
            if (Rect.intersects(bounds, obstacle)) return false;
        }
        return true;
    }

    static Rect center(Rect area) {
        int w = Math.max(1, area.width() * 3 / 4), h = Math.max(1, area.height() * 3 / 4);
        int x = area.left + (area.width() - w) / 2, y = area.top + (area.height() - h) / 2;
        return new Rect(x, y, x + w, y + h);
    }
    static Rect caption(Rect frame, Rect usable, int height) {
        // Prefer immediately above the app. If the ROM places an app against the top edge,
        // attach inside its top edge instead of independently shifting the bar away.
        int y = frame.top - height >= usable.top ? frame.top - height : frame.top;
        return new Rect(frame.left, y, frame.right, y + Math.min(height, frame.height()));
    }
    static Rect corner(Rect frame, int size) {
        int w = Math.min(size, frame.width()), h = Math.min(size, frame.height());
        return new Rect(frame.right - w, frame.bottom - h, frame.right, frame.bottom);
    }
    static boolean near(Rect a, Rect b, int tolerance) {
        return !a.isEmpty() && !b.isEmpty() && Math.abs(a.left-b.left) <= tolerance
                && Math.abs(a.top-b.top) <= tolerance && Math.abs(a.right-b.right) <= tolerance
                && Math.abs(a.bottom-b.bottom) <= tolerance;
    }
    static boolean fullscreen(Rect frame, Rect usable, int tolerance) {
        return !frame.isEmpty() && frame.left <= usable.left + tolerance
                && frame.top <= usable.top + tolerance && frame.right >= usable.right - tolerance
                && frame.bottom >= usable.bottom - tolerance;
    }
}
