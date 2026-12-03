package za.co.edgeswitch.sidebar;

final class SettingsSearch {
    private SettingsSearch() {}
    private static final String[] INFO = {"app info","app settings","application info",
            "application settings","app permissions","permissions"};

    static String infoTarget(String normalizedQuery) {
        for (String phrase:INFO) {
            if (normalizedQuery.startsWith(phrase+" ")) return normalizedQuery.substring(phrase.length()+1);
            if (normalizedQuery.endsWith(" "+phrase)) return normalizedQuery.substring(0,normalizedQuery.length()-phrase.length()-1);
        }
        return "";
    }

    static int settingsScore(String query,String label,String[] aliases) {
        int best=SearchRank.score(query,label,"");
        for(String alias:aliases) {
            int rank=SearchRank.score(query,alias,"");
            if(rank==0) return 0;
            if(rank!=SearchRank.NO_MATCH) best=Math.min(best,rank+1);
        }
        return best;
    }
}
