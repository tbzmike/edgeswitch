package za.co.edgeswitch.sidebar;

final class SplitPickerPolicy {
    private SplitPickerPolicy() {}
    static int rank(String query, String label, String pkg) {
        return query.isEmpty() ? 0 : SearchRank.score(query,label,pkg);
    }
    static boolean distinct(String firstPackage,String secondPackage) {
        return firstPackage!=null && secondPackage!=null && !firstPackage.equals(secondPackage);
    }
}
