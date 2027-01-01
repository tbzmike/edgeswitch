package za.co.edgeswitch.sidebar;

/** Persist at least 1,000 distinct launches; the selected limit is only for the panel. */
final class RecentLimit {
    static final String PREF="recent_limit";
    static final int DEFAULT=20, MIN=1, MAX=100, HISTORY_CAP=1000;
    private RecentLimit() {}
    static java.util.List<String> remember(java.util.List<String> history,String key){
        return AppOrder.remember(history,key,HISTORY_CAP);
    }
    static boolean valid(int n) { return n>=MIN && n<=MAX; }
    static int normalized(int n) { return valid(n)?n:DEFAULT; }
}
