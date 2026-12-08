package za.co.edgeswitch.sidebar;

/** Pure scheduling policy, shared by the picker and alarm callback. */
final class AutoFreezePolicy {
    static final int[] MINUTES = {1, 5, 10, 15, 30, 45, 60};
    static final String[] LABELS = {"1 minute","5 minutes","10 minutes","15 minutes","30 minutes","45 minutes","60 minutes"};
    private AutoFreezePolicy() {}
    static boolean manualTarget(String id,String self,boolean installed) {
        return installed && id!=null && !id.equals(self);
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
