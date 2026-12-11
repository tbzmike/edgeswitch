package za.co.edgeswitch.sidebar;

/** One limit for the local history and its presentation. */
final class RecentLimit {
    static final String PREF="recent_limit";
    static final int DEFAULT=20, MIN=1, MAX=100;
    private RecentLimit() {}
    static boolean valid(int n) { return n>=MIN && n<=MAX; }
    static int normalized(int n) { return valid(n)?n:DEFAULT; }
}
