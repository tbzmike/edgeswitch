package za.co.edgeswitch.sidebar;

import java.util.LinkedHashMap;
import java.util.Map;

public final class BatteryUndoJournalTest {
    private static final String A="za.co.test.alpha",B="za.co.test.beta",C="za.co.test.newapp";
    public static void main(String[] args){
        BatteryUndoJournal.Install first=new BatteryUndoJournal.Install(10100,120,140,7);
        BatteryUndoJournal.Install second=new BatteryUndoJournal.Install(10101,120,140,7);
        Map<String,BatteryUndoJournal.Install> changes=new LinkedHashMap<>();
        changes.put(A,first);
        changes.put(B,second);
        BatteryUndoJournal j=BatteryUndoJournal.decode(new BatteryUndoJournal(true,changes).encode());
        check(j!=null&&j.applied&&j.packages.equals(changes),"Exact verified package journal round trip");
        check(j.restore(A,new BatteryUndoJournal.Install(10100,120,140,7),true),"Restore same install and applied state");
        check(j.restore(B,second,true),"Allow another known app");
        check(!j.restore(A,first,false),"Never overwrite a changed battery state");
        check(!j.restore(A,first,null),"Never overwrite state that Android did not provide");
        check(!j.restore(A,null,true),"Never change an app no longer eligible or installed");
        check(!j.restore(A,new BatteryUndoJournal.Install(10100,125,140,7),true),"Never change a reinstalled app with reused UID");
        check(!j.restore(A,new BatteryUndoJournal.Install(10100,120,150,8),true),"Never change an updated app");
        check(!j.restore(A,second,true),"Never change a different UID");
        check(!j.restore(C,first,true),"Never change an app not in the journal");
        BatteryUndoJournal reverse=BatteryUndoJournal.decode(new BatteryUndoJournal(false,changes).encode());
        check(reverse.restore(A,first,false)&&!reverse.restore(A,first,true),"Optimized changes must undo in the other direction");
        for(String data:new String[]{"","0","2\n"+A+",10100,120,140,7","1\nx;id,10100,120,140,7",
                "1\n"+A+",10100,120,140,7\n"+A+",10100,120,140,7","0\n"+A+",10100,0,140,7"})
            check(BatteryUndoJournal.decode(data)==null,"Corrupt journal must fail closed");
        System.out.println("PASS: battery undo journal and fail-closed install/current state checks.");
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
