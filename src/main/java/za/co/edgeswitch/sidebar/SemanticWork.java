package za.co.edgeswitch.sidebar;

/** Cooperative cancellation/pause and counted progress through the embedding and graph loops. */
interface SemanticWork {
    void step(int completed,int total) throws InterruptedException;
    SemanticWork NONE=(completed,total)->{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
    };
}
