package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Compares proposed enable actions with scheduled freeze targets; runs no rules. */
final class RuleConflictPolicy {
    enum Action {
        HELPER("Enable before opening the app"),
        CONNECT("Enable on Bluetooth connection"),
        DISCONNECT("Enable on Bluetooth disconnection");

        final String heading;
        Action(String heading){this.heading=heading;}
    }

    static final class Overlap {
        final Action action;
        final List<String> packages;

        Overlap(Action action,List<String> packages){
            this.action=action;this.packages=packages;
        }
    }

    private RuleConflictPolicy(){}

    static List<Overlap> helper(int delay,Set<String> targets,String owner,
            List<String> helpers,boolean includeGames,Set<String> games) {
        List<Overlap> out=new ArrayList<>();
        if(!AutoFreezePolicy.validDelay(delay))return out;
        LinkedHashSet<String> requested=new LinkedHashSet<>(helpers);
        if(includeGames)requested.addAll(games);
        requested.remove(owner);
        add(out,Action.HELPER,requested,targets);
        return out;
    }

    static List<Overlap> bluetooth(int delay,Set<String> targets,int mode,
            List<String> connect,List<String> disconnect){
        List<Overlap> out=new ArrayList<>();
        if(!AutoFreezePolicy.validDelay(delay)
                ||!BluetoothRulePolicy.hasAction(mode,!connect.isEmpty(),!disconnect.isEmpty()))return out;
        add(out,Action.CONNECT,connect,targets);
        if(mode==BluetoothRulePolicy.ENABLE_OTHER)add(out,Action.DISCONNECT,disconnect,targets);
        return out;
    }

    private static void add(List<Overlap> out,Action action,Iterable<String> requested,Set<String> targets){
        LinkedHashSet<String> disputed=new LinkedHashSet<>();
        for(String pkg:requested)if(targets.contains(pkg))disputed.add(pkg);
        if(!disputed.isEmpty())out.add(new Overlap(action,new ArrayList<>(disputed)));
    }
}
