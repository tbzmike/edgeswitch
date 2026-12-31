package za.co.edgeswitch.sidebar;
public final class FreezeObservationGuardTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError("Freeze observation guard");}
    public static void main(String[] args){
        final int[] failure={0},backend={0};
        Object token=FreezeObservationGuard.capture(()->{throw new IllegalStateException("synthetic capture failure");},()->failure[0]++);
        check(token==null&&failure[0]==1);backend[0]++;
        FreezeObservationGuard.complete(()->{throw new IllegalStateException("synthetic completion failure");},()->{failure[0]++;throw new IllegalStateException("synthetic diagnostic failure");});
        check(backend[0]==1&&failure[0]==2);
        check("proof".equals(FreezeObservationGuard.capture(()->"proof",()->failure[0]++)));
        check(FreezeObservationGuard.confirmedDeadline(13000,10000,true)==16000);
        check(FreezeObservationGuard.confirmedDeadline(13000,13001,true)==-1);
        check(FreezeObservationGuard.confirmedDeadline(13000,10000,false)==-1);
        check(FreezeObservationGuard.confirmedDeadline(13000,13000,true)==19000);
        System.out.println("PASS optional observation failures never veto actual freezer; slow bounded backend confirmation gets a separate observation interval; unconfirmed/expired evidence rejected.");
    }
}
