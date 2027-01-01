package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Reads only on save. No access requests, device probes, rule execution or settings changes. */
final class RuleConflicts {
    private final int delay;
    private final boolean keepBluetooth;
    private final Set<String> eligible=new LinkedHashSet<>();
    private final Set<String> games=new LinkedHashSet<>();

    private RuleConflicts(Context c,Set<String> requested,boolean includeGames){
        delay=AutoFreeze.prefs(c).getInt(AutoFreeze.DELAY,0);
        keepBluetooth=AutoFreeze.prefs(c).getBoolean(AutoFreeze.KEEP_BLUETOOTH,true);
        if(!AutoFreezePolicy.validDelay(delay))return;
        PackageManager pm=c.getPackageManager();
        Set<String> users=AutoFreeze.selected(c,false), systems=AutoFreeze.selected(c,true);
        AutoFreeze.Provider provider=AutoFreeze.provider(c);
        for(String pkg:AutoFreezePolicy.scheduled(users,systems)){
            if(!EnableRules.valid(c,pkg)||(!includeGames&&!requested.contains(pkg)))continue;
            try{
                ApplicationInfo info=pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
                boolean system=AutoFreeze.system(info);
                if(!AutoFreeze.manageable(c,info)
                        ||!AutoFreezePolicy.selectedForType(pkg,system,users,systems))continue;
                boolean game=includeGames&&EnableRules.isGame(info.category,info.flags);
                if(!requested.contains(pkg)&&!game)continue;
                if(system&&(provider==AutoFreeze.Provider.DHIZUKU
                        ||!FreezerSystemTargets.canAutoFreeze(c,pkg)))continue;
                // Disabled apps are intentionally included: the proposed rule may enable them.
                eligible.add(pkg);
                if(game)games.add(pkg);
            }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){
                // No confirmed target to report for this package.
            }
        }
    }

    static String helpers(Context c,String owner,List<String> helpers,boolean includeGames,
            java.util.function.Function<String,String> label){
        RuleConflicts state=new RuleConflicts(c,new LinkedHashSet<>(helpers),includeGames);
        return state.message(RuleConflictPolicy.helper(state.delay,state.eligible,
                owner,helpers,includeGames,state.games),label);
    }

    static String bluetooth(Context c,int mode,List<String> connect,List<String> disconnect,
            java.util.function.Function<String,String> label){
        Set<String> requested=new LinkedHashSet<>(connect);
        List<String> activeDisconnect=mode==BluetoothRulePolicy.ENABLE_OTHER?disconnect:Collections.emptyList();
        requested.addAll(activeDisconnect);
        RuleConflicts state=new RuleConflicts(c,requested,false);
        return state.message(RuleConflictPolicy.bluetooth(state.delay,state.eligible,
                mode,connect,activeDisconnect),label);
    }

    private String message(List<RuleConflictPolicy.Overlap> overlaps,java.util.function.Function<String,String> label){
        if(overlaps.isEmpty())return null;
        StringBuilder out=new StringBuilder("This rule enables apps that are also selected in Auto Freeze. "
                +"After "+delay+(delay==1?" minute":" minutes")+" with the screen off, "
                +"Auto Freeze may freeze them again unless a protection applies. "
                +"A per-app pause protects an app only while the pause is active.");
        for(RuleConflictPolicy.Overlap overlap:overlaps){
            out.append("\n\n").append(overlap.action.heading).append(':');
            for(String pkg:overlap.packages)
                out.append("\n• ").append(label.apply(pkg)).append(" (").append(pkg).append(")");
        }
        if(overlaps.stream().anyMatch(o->o.action==RuleConflictPolicy.Action.CONNECT))
            out.append(keepBluetooth?"\n\nAn active Bluetooth rule keeps the EdgeSwitch panel awake and protects its connection apps from Auto Freeze until the last disconnect. Other selected apps keep their usual schedule.":"\n\nAn active Bluetooth rule keeps the EdgeSwitch panel awake. The Bluetooth exception is off, so connection apps can still be auto-frozen.");
        return out.toString();
    }
}
