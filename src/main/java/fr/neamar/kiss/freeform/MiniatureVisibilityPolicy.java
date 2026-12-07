package fr.neamar.kiss.freeform;

/** Live miniatures are hidden only by the user's action on that exact miniature. */
final class MiniatureVisibilityPolicy {
    private MiniatureVisibilityPolicy() {}
    static boolean invisible(boolean live,boolean explicitlyHidden,boolean globalHidden,boolean legacySelectiveHidden) {
        return live ? explicitlyHidden : (globalHidden || legacySelectiveHidden);
    }
}
