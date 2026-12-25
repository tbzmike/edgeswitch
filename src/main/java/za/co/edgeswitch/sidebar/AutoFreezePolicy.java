package za.co.edgeswitch.sidebar;

import java.util.Set;
import java.util.TreeSet;

/** Pure scheduling policy, shared by the picker and alarm callback. */
final class AutoFreezePolicy {
    static final int[] MINUTES = {1, 5, 10, 15, 30, 45, 60};
    static final String[] LABELS = {"1 minute","5 minutes","10 minutes","15 minutes","30 minutes","45 minutes","60 minutes"};
    private AutoFreezePolicy() {}
    static boolean manualTarget(String id,String self,boolean installed) {
        return installed && id!=null && !id.equals(self);
    }
    static Set<String> scheduled(Set<String> user,Set<String> system) {
        Set<String> result=new TreeSet<>(user);
        result.addAll(system);
        return result;
    }
    static boolean selectedForType(String pkg,boolean system,Set<String> user,Set<String> preinstalled) {
        return (system?preinstalled:user).contains(pkg);
    }
    /** A finite operation budget per app, rather than a small constant for an entire batch. */
    static long manualBudgetMs(int count){return 45_000L+5_000L*Math.max(0,count);}
    static final class PassProgress {
        private final Set<String> completed=new java.util.HashSet<>();
        Set<String> remaining(Set<String> selected){
            Set<String> pending=new TreeSet<>(selected);pending.removeAll(completed);return pending;
        }
        void complete(String pkg){completed.add(pkg);}
        int size(){return completed.size();}
    }
    enum ExceptionRule { NONE, FOREGROUND, NOTIFICATIONS }
    static ExceptionRule exceptionFor(String pkg, Set<String> foreground, Set<String> notifications) {
        if(foreground.contains(pkg))return ExceptionRule.FOREGROUND;
        if(notifications.contains(pkg))return ExceptionRule.NOTIFICATIONS;
        return ExceptionRule.NONE;
    }
    static boolean blocksIdle(boolean unknown, Set<String> candidates, Set<String> foreground,
            Set<String> notifications) {
        if(unknown)return true;
        for(String pkg:candidates)if(exceptionFor(pkg,foreground,notifications)!=ExceptionRule.NONE)return true;
        return false;
    }
    static boolean validDelay(int delay) {
        for(int value:MINUTES) if(delay==value)return true;
        return false;
    }
    static boolean due(int delay,long start,long now,boolean interactive) {
        return !interactive && validDelay(delay) && start>=0 && now>=start
                && now-start>=delay*60_000L;
    }
    static boolean safe(boolean charging, boolean skipCharging, boolean media, boolean windows) {
        return !(charging && skipCharging) && !media && !windows;
    }
}
