package za.co.edgeswitch.sidebar;

import java.util.*;
import java.util.function.BooleanSupplier;

/** Fixed, per-user cache-only maintenance. No arbitrary packages or data-clear fallback. */
final class GoogleCachePolicy {
    static final String STORE="com.android.vending", SERVICES="com.google.android.gms",
            WALLET="com.google.android.apps.walletnfcrel";
    static final List<String> TARGETS=Collections.unmodifiableList(Arrays.asList(STORE,WALLET,SERVICES));
    static boolean target(String pkg){return TARGETS.contains(pkg);}
    static String blocked(Map<String,Integer> live,Set<String> protectedApps){
        if(live==null||protectedApps==null)return "Skipped: could not verify app activity or exceptions.";
        for(String pkg:TARGETS){
            if(live.getOrDefault(pkg,RecentTaskState.NOT_RUNNING)!=RecentTaskState.NOT_RUNNING)
                return "Deferred: "+label(pkg)+" has a live task.";
            if(protectedApps.contains(pkg))return "Deferred: "+label(pkg)+" is protected by an exception.";
        }
        return null;
    }
    static String label(String pkg){
        return STORE.equals(pkg)?"Play Store":WALLET.equals(pkg)?"Google Wallet":"Google Play Services";
    }
    static boolean cacheSupported(String help){
        return help!=null&&help.contains("clear [--user USER_ID] [--cache-only] PACKAGE");
    }
    static String command(String pkg,int user,boolean cache){
        if(!target(pkg)||user<0)throw new IllegalArgumentException("Invalid maintenance target");
        return (cache?"/system/bin/cmd package clear --user ":"/system/bin/am force-stop --user ")
                +user+(cache?" --cache-only ":" ")+pkg;
    }
    interface Backend { boolean run(String pkg,boolean cache); }
    static String execute(Set<String> installed,BooleanSupplier allowed,Backend backend){
        int completed=0,total=0;
        for(String pkg:TARGETS)if(installed.contains(pkg))total++;
        if(total==0)return "Skipped: no Google maintenance apps installed.";
        for(String pkg:TARGETS){
            if(!installed.contains(pkg))continue;
            if(!allowed.getAsBoolean())return "Interrupted: "+completed+"/"+total+" apps maintained.";
            if(!backend.run(pkg,false))return "Could not force-stop "+label(pkg)+". "+completed+"/"+total+" completed.";
            if(!allowed.getAsBoolean())return "Interrupted after stopping "+label(pkg)+". "+completed+"/"+total+" completed.";
            if(!backend.run(pkg,true))return "Could not confirm cache clearing for "+label(pkg)+". "+completed+"/"+total+" completed.";
            completed++;
        }
        return "Completed: "+completed+" apps force-stopped and caches cleared.";
    }
    private GoogleCachePolicy(){}
}
