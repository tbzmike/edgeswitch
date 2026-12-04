package fr.neamar.kiss.freeform;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

final class ActionTaskPolicyTest {
    private static final String APP="org.example.chat";
    private static ActionTaskPolicy.Row row(int id,boolean focus,int display,int user,String base,String top,long stamp) {
        return new ActionTaskPolicy.Row(id,user,display,1,1,true,focus,base,top,stamp);
    }
    private static void expect(int id,List<ActionTaskPolicy.Row> old,ActionTaskPolicy.Row... now) {
        int found=ActionTaskPolicy.select(old,Arrays.asList(now),APP,0);
        if(found!=id)throw new AssertionError("wanted "+id+", got "+found);
    }
    public static void main(String[] args) {
        String a=APP+"/Main",t=APP+"/Chat";
        List<ActionTaskPolicy.Row> empty=Collections.emptyList();
        ActionTaskPolicy.Row selected=row(9,true,0,0,a,t,120);
        expect(9,empty,selected);
        expect(9,Collections.singletonList(row(9,false,0,0,a,t,120)),selected);
        expect(9,Collections.singletonList(row(9,true,0,0,a,a,120)),selected);
        expect(9,Collections.singletonList(row(9,true,0,0,a,t,100)),selected);
        expect(-1,Collections.singletonList(selected),selected);
        expect(-1,empty,row(9,false,0,0,a,t,120));
        expect(-1,empty,row(9,true,3,0,a,t,120));
        expect(-1,empty,row(9,true,0,10,a,t,120));
        expect(-1,empty,row(9,true,0,0,a,"org.other/Activity",120));
        expect(-1,empty,row(9,true,0,0,"org.other/Activity",t,120));
        expect(-1,Collections.singletonList(row(9,false,0,0,"org.other/Activity",t,100)),selected);
        expect(-2,empty,selected,row(10,true,0,0,a,t,120));
        expect(-1,null,selected);
        System.out.println("Action task selection: 13 checks passed.");
    }
}
