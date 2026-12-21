package za.co.edgeswitch.sidebar;

import java.util.List;
import java.util.Set;

final class RuleConflictPolicyTest {
    private static final Set<String> targets=Set.of("camera","music","game","owner");
    private static void check(boolean v,String message){
        if(!v)throw new AssertionError(message);
    }
    private static void expect(RuleConflictPolicy.Overlap result,RuleConflictPolicy.Action action,String... packages){
        check(result.action==action,"wrong action");
        check(result.packages.equals(List.of(packages)),result.packages.toString());
    }
    public static void main(String[] args){
        check(RuleConflictPolicy.helper(0,targets,"owner",List.of("camera"),false,Set.of()).isEmpty(),
                "Auto Freeze off must not raise conflict");
        check(RuleConflictPolicy.bluetooth(19,targets,BluetoothRulePolicy.NONE,List.of("music"),List.of()).isEmpty(),
                "unsupported delay can't schedule Auto Freeze");
        check(RuleConflictPolicy.helper(5,targets,"owner",List.of("missing"),false,Set.of("game")).isEmpty(),
                "non-target helper and disabled games switch must not warn");
        var helpers=RuleConflictPolicy.helper(5,targets,"owner",List.of("owner","camera","camera"),true,
                Set.of("owner","game"));
        check(helpers.size()==1,"guide groups helper targets");
        expect(helpers.get(0),RuleConflictPolicy.Action.HELPER,"camera","game");
        check(RuleConflictPolicy.bluetooth(15,targets,BluetoothRulePolicy.ENABLE_OTHER,List.of("music"),List.of()).isEmpty(),
                "invalid unsavable action must not warn");
        var restore=RuleConflictPolicy.bluetooth(1,targets,BluetoothRulePolicy.RESTORE,List.of("music"),List.of("camera"));
        check(restore.size()==1,"ignore inactive disconnect list, don't warn about intentional restore");
        expect(restore.get(0),RuleConflictPolicy.Action.CONNECT,"music");
        var disconnectOnly=RuleConflictPolicy.bluetooth(1,targets,BluetoothRulePolicy.ENABLE_OTHER,List.of(),List.of("camera"));
        check(disconnectOnly.size()==1,"disconnect-only must work");
        expect(disconnectOnly.get(0),RuleConflictPolicy.Action.DISCONNECT,"camera");
        var both=RuleConflictPolicy.bluetooth(1,targets,BluetoothRulePolicy.ENABLE_OTHER,
                List.of("camera","missing","music","camera"),List.of("music","game"));
        check(both.size()==2,"both enabled actions need warnings");
        expect(both.get(0),RuleConflictPolicy.Action.CONNECT,"camera","music");
        expect(both.get(1),RuleConflictPolicy.Action.DISCONNECT,"music","game");
        System.out.println("PASS: disabled Auto Freeze never warns; helper, games, Bluetooth connect/disconnect only report configured action overlaps.");
    }
}
