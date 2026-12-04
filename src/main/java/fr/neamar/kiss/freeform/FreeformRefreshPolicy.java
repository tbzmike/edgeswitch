package fr.neamar.kiss.freeform;

/** Reconciliation is driven by visible controls or a bounded transition, never journal age. */
final class FreeformRefreshPolicy {
    private FreeformRefreshPolicy() {}

    static long next(boolean interactive,boolean nativeWindow,boolean livePreview,
                     boolean confirmMissing,boolean keyboard,boolean overlap) {
        if (!interactive) return 0;
        if (nativeWindow) return keyboard ? 750 : overlap ? 1200 : 1800;
        if (confirmMissing) return 650;
        return livePreview ? 4000 : 0;
    }
}
