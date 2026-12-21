package za.co.edgeswitch.sidebar;
import java.util.*;
public final class BatteryOptimizationPolicyTest {
    static final String A="za.co.example.a", B="za.co.example.b", C="za.co.example.c", D="za.co.example.d";
    public static void main(String[] args){
        check(BatteryOptimizationPolicy.target(A,10101,10201,true,false,false),"Include installed user package");
        check(!BatteryOptimizationPolicy.target(A,10101,10201,true,true,false),"Exclude system app");
        check(!BatteryOptimizationPolicy.target(A,10101,10201,true,false,true),"Exclude updated system app");
        check(!BatteryOptimizationPolicy.target(A,10101,10201,false,false,false),"Exclude retained uninstalled data");
        check(!BatteryOptimizationPolicy.target(A,110101,10201,true,false,false),"Exclude different Android user");
        check(!BatteryOptimizationPolicy.target(A,1000,10201,true,false,false),"Exclude core UID");
        Map<String,Boolean> state=new HashMap<>();
        state.put(A,false);state.put(B,false);state.put(C,false);
        int[] call={0};
        BatteryOptimizationPolicy.applyInOrder(Arrays.asList(A,B,C,D),true,state::get,(stage,pending)->{
            int step=call[0]++;
            check(stage.ordinal()==step,"Android → Shizuku → root order");
            check(pending.equals(Arrays.asList(A,B,C).subList(step,3)),"Retry only observed nonmatches, never unknown states");
            state.put(pending.get(0),true);
        });
        check(call[0]==3,"All fallback paths used");
        BatteryOptimizationPolicy.applyInOrder(Arrays.asList(A,B,C),true,state::get,(stage,pending)->{
            throw new AssertionError("Already-correct state required a write");
        });
        check(Arrays.equals(BatteryOptimizationPolicy.command(Arrays.asList(A),true,false),
            new String[]{"/system/bin/cmd","deviceidle","whitelist","+"+A}),"Exempt without freeform shell");
        check(BatteryOptimizationPolicy.command(Arrays.asList(A),false,true)[2].equals(
            "exec /system/bin/cmd deviceidle whitelist -"+A),"Optimize only by removing the user's exemption");
        for(String pkg:Arrays.asList("x;id","x y","-x","x/.activity","x..y","x$y")){
            try{BatteryOptimizationPolicy.command(Arrays.asList(pkg),false,true);
                throw new AssertionError("Accepted malformed package");}
            catch(IllegalArgumentException expected){}
        }
        System.out.println("PASS: user-app scope, exact fallback order, readback, and fixed battery commands.");
    }
    static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
}
