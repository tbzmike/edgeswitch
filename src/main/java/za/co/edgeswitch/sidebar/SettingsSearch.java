package za.co.edgeswitch.sidebar;

final class SettingsSearch {
    private SettingsSearch() {}
    private static final String[] INFO = {"app info","app settings","application info",
            "application settings","app permissions","permissions"};

    enum AppPage {
        INFO("App info", SettingsSearch.INFO),
        NOTIFICATIONS("Notifications", new String[]{"app notifications","notifications for","notification settings for","notifications"}),
        LANGUAGE("App language", new String[]{"app language","language for"}),
        DEFAULTS("Open by default", new String[]{"open by default","app defaults","default links"});
        final String title;
        final String[] triggers;
        AppPage(String title,String[] triggers){this.title=title;this.triggers=triggers;}
    }

    static String appTarget(String normalizedQuery, AppPage page) {
        for (String phrase:page.triggers) if (normalizedQuery.equals(phrase)) return "";
        for (String phrase:page.triggers) {
            if (normalizedQuery.startsWith(phrase+" ")) return normalizedQuery.substring(phrase.length()+1);
            if (normalizedQuery.endsWith(" "+phrase)) return normalizedQuery.substring(0,normalizedQuery.length()-phrase.length()-1);
        }
        return "";
    }

    static String infoTarget(String normalizedQuery) {
        return appTarget(normalizedQuery,AppPage.INFO);
    }

    static int withParent(String query,String label,String[] aliases,String path) {
        int direct=settingsScore(query,label,aliases);
        if(path.isEmpty() || direct == 0) return direct;
        int contextual=SearchRank.score(query,path,"");
        return contextual==SearchRank.NO_MATCH ? direct : Math.min(direct,Math.min(6,contextual+2));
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
