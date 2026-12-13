package za.co.edgeswitch.sidebar;

/** The display limit does not shrink rolling launch history. */
final class RecentLimit {
    static final String PREF="recent_limit";
    static final int DEFAULT=20, MIN=1, MAX=100;
    private RecentLimit() {}
    static java.util.List<String> remember(java.util.List<String> history,String key){
        return AppOrder.remember(history,key,MAX);
    }
    static boolean valid(int n) { return n>=MIN && n<=MAX; }
    static int normalized(int n) { return valid(n)?n:DEFAULT; }
}
