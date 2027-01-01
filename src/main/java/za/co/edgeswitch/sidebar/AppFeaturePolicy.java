package za.co.edgeswitch.sidebar;

final class AppFeaturePolicy {
    static final String PREFERENCES="android.intent.action.APPLICATION_PREFERENCES";
    static final String NETWORK="android.intent.action.MANAGE_NETWORK_USAGE";
    static final String ACCESSIBILITY="za.co.edgeswitch.sidebar.appfeature.ACCESSIBILITY_SETTINGS";
    static final String PREFIX="app-feature:";
    private AppFeaturePolicy(){}

    static String code(String action){
        if(PREFERENCES.equals(action))return "preferences";
        if(NETWORK.equals(action))return "network";
        if(ACCESSIBILITY.equals(action))return "accessibility";
        return null;
    }

    static String title(String action){
        if(PREFERENCES.equals(action)) return "App preferences";
        if(NETWORK.equals(action)) return "Network usage controls";
        if(ACCESSIBILITY.equals(action)) return "Accessibility service settings";
        return "";
    }

    static boolean eligible(String exactPackage,String actualPackage,boolean exported,
                            boolean componentEnabled,boolean permissionGranted){
        return exactPackage!=null&&exactPackage.equals(actualPackage)
                &&exported&&componentEnabled&&permissionGranted;
    }

    static int rank(String query,String feature,String contract,String owner,String pkg){
        return rank(SearchRank.query(query),feature,contract,owner,pkg);
    }

    static int rank(SearchRank.Query query,String feature,String contract,String owner,String pkg){
        if(query.key.isEmpty()||query.key.equals(owner)||query.key.equals(pkg))return SearchRank.NO_MATCH;
        String synonyms=PREFERENCES.equals(contract)?"app settings preferences options configure configuration":
                NETWORK.equals(contract)?"data usage network settings network preferences mobile data bandwidth":
                ACCESSIBILITY.equals(contract)?"accessibility preferences accessibility options support service": "";
        int direct=query.score(feature,"");
        if(direct!=SearchRank.NO_MATCH) return direct;
        if(query.score(owner,"")!=SearchRank.NO_MATCH)return SearchRank.NO_MATCH;
        int scoped=query.score(feature+" "+synonyms+" "+owner+" "+pkg,"");
        return scoped==SearchRank.NO_MATCH?scoped:Math.max(scoped,2);
    }
}
