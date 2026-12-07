package za.co.edgeswitch.sidebar;

/** Main-thread lifetime of the one launcher search activity and its matching panel. */
final class LauncherSearchSession {
    private long next, current;
    private Runnable finishActivity, closePanel;

    long begin(Runnable finishActivity) {
        if (current != 0) return 0;
        this.finishActivity = finishActivity;
        current = ++next;
        return current;
    }

    boolean attachPanel(long id, Runnable closePanel) {
        if (id == 0 || id != current || this.closePanel != null) return false;
        this.closePanel = closePanel;
        return true;
    }

    void activityLeft(long id) {
        if (id == 0 || id != current) return;
        Runnable dismiss = closePanel;
        clear();
        if (dismiss != null) dismiss.run();
    }

    void panelClosed(long id) {
        if (id == 0 || id != current) return;
        Runnable finish = finishActivity;
        clear();
        if (finish != null) finish.run();
    }

    private void clear() {
        current = 0;
        finishActivity = null;
        closePanel = null;
    }
}
