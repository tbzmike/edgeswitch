package za.co.edgeswitch.sidebar;

import java.util.function.Supplier;

/** An optional accessibility observation cannot veto the independent freezer.
 * Failure discards recovery evidence, not the already-authorized freeze. */
final class FreezeObservationGuard {
    private FreezeObservationGuard(){}
    static final long TRANSACTION_WINDOW=12000, CONFIRMED_WINDOW=6000;
    static long confirmedDeadline(long priorDeadline,long now,boolean confirmed){
        return confirmed&&now>=0&&now<=priorDeadline?now+CONFIRMED_WINDOW:-1L;
    }
    static <T> T capture(Supplier<T> observation,Runnable failClosed){
        try{return observation.get();}
        catch(RuntimeException unavailable){fail(failClosed);return null;}
    }
    static void complete(Runnable observation,Runnable failClosed){
        try{observation.run();}
        catch(RuntimeException unavailable){fail(failClosed);}
    }
    private static void fail(Runnable failClosed){
        try{failClosed.run();}catch(RuntimeException ignored){/* preserve freezer outcome */}
    }
}
