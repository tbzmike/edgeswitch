package za.co.edgeswitch.sidebar;

/** A command's dispatch/return code and actual PackageManager publication are
 * independent facts. Only a definite pre-dispatch failure or explicit
 * rejection permits trying a separately authorized fallback. */
final class PackageChangePolicy {
    enum Dispatch {
        NOT_DISPATCHED, REJECTED, ACCEPTED, UNCERTAIN;
        static Dispatch fromWire(int value){
            return value>=0&&value<values().length?values()[value]:UNCERTAIN;
        }
    }
    enum Result {
        CONFIRMED, UNAVAILABLE, REJECTED, ACCEPTED_PENDING, OUTCOME_UNVERIFIED, STATE_UNKNOWN, CANCELLED;
        boolean confirmed(){return this==CONFIRMED;}
        boolean permitsFallback(){return this==UNAVAILABLE||this==REJECTED;}
        boolean dispatchedUnverified(){return this==ACCEPTED_PENDING||this==OUTCOME_UNVERIFIED;}
    }
    static Result classify(Dispatch ack,boolean verified,boolean readable){
        if(verified)return Result.CONFIRMED;
        if(ack==Dispatch.ACCEPTED)return Result.ACCEPTED_PENDING;
        if(ack==Dispatch.UNCERTAIN)return Result.OUTCOME_UNVERIFIED;
        if(!readable)return Result.STATE_UNKNOWN;
        return ack==Dispatch.REJECTED?Result.REJECTED:Result.UNAVAILABLE;
    }
    private PackageChangePolicy(){}
}
