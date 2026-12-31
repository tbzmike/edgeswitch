package za.co.edgeswitch.sidebar;

import static za.co.edgeswitch.sidebar.PackageChangePolicy.*;

final class PackageChangePolicyTest {
    public static void main(String[] args){
        for(Dispatch ack:Dispatch.values()) {
            eq(Result.CONFIRMED,classify(ack,true,true));
            Result not=classify(ack,false,true);
            if(not.permitsFallback()!=(ack==Dispatch.NOT_DISPATCHED||ack==Dispatch.REJECTED))
                throw new AssertionError("Unsafe fallback "+ack);
            if(classify(ack,false,false).permitsFallback())
                throw new AssertionError("Unreadable package must not fall back "+ack);
        }
        eq(Result.ACCEPTED_PENDING,classify(Dispatch.ACCEPTED,false,true));
        eq(Result.OUTCOME_UNVERIFIED,classify(Dispatch.UNCERTAIN,false,true));
        eq(Result.REJECTED,classify(Dispatch.REJECTED,false,true));
        eq(Result.UNAVAILABLE,classify(Dispatch.NOT_DISPATCHED,false,true));
        eq(Dispatch.UNCERTAIN,Dispatch.fromWire(-1));
        eq(Dispatch.UNCERTAIN,Dispatch.fromWire(100));
        for(Dispatch d:Dispatch.values())eq(d,Dispatch.fromWire(d.ordinal()));
        System.out.println("PASS: accepted/unknown commands are never blindly retried; actual package state is required; only definite rejection/unavailable can fall back.");
    }
    static void eq(Object expected,Object actual){if(!expected.equals(actual))throw new AssertionError(expected+" != "+actual);}
}
