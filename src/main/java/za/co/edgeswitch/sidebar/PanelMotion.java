package za.co.edgeswitch.sidebar;

/** A single entrance timeline owned by EdgeSwitch. The host supplies uptime and a UI queue. */
final class PanelMotion {
    interface Clock {
        long now();
        void postAt(Runnable task,long uptimeMs);
        void remove(Runnable task);
    }

    interface Frame {
        void draw(float progress);
    }

    private static final long FRAME_INTERVAL_MS=16;
    private final Clock clock;
    private final long durationMs;
    private final Frame frame;
    private final Runnable tick=this::advance;
    private long startMs=-1;
    private boolean cancelled;

    PanelMotion(Clock clock,long durationMs,Frame frame) {
        this.clock=clock;
        this.durationMs=durationMs;
        this.frame=frame;
    }

    void start() {
        if(startMs>=0||cancelled)return;
        startMs=clock.now();
        schedule(0);
    }

    void cancel() {
        cancelled=true;
        clock.remove(tick);
    }

    private void advance() {
        if(cancelled)return;
        long elapsed=clock.now()-startMs;
        if(elapsed>=durationMs) {
            frame.draw(1f);
            return;
        }
        frame.draw((float)elapsed/durationMs);
        if(!cancelled)schedule(elapsed);
    }

    private void schedule(long elapsed) {
        // Missed frames are skipped rather than replayed in a burst.
        long next=(elapsed/FRAME_INTERVAL_MS+1)*FRAME_INTERVAL_MS;
        clock.postAt(tick,startMs+Math.min(next,durationMs));
    }
}
