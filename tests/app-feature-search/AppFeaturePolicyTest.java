package za.co.edgeswitch.sidebar;

public final class AppFeaturePolicyTest {
    public static void main(String[] args){
        String p=AppFeaturePolicy.PREFERENCES,n=AppFeaturePolicy.NETWORK;
        check(AppFeaturePolicy.code("com.example.HIDDEN")==null);
        check("preferences".equals(AppFeaturePolicy.code(p)));
        check("network".equals(AppFeaturePolicy.code(n)));
        check(!AppFeaturePolicy.eligible("org.app","org.other",true,true,true));
        check(!AppFeaturePolicy.eligible("org.app","org.app",false,true,true));
        check(!AppFeaturePolicy.eligible("org.app","org.app",true,false,true));
        check(!AppFeaturePolicy.eligible("org.app","org.app",true,true,false));
        check(AppFeaturePolicy.eligible("org.app","org.app",true,true,true));
        check(AppFeaturePolicy.rank("office app settings","preferences",p,"office","org example office")!=SearchRank.NO_MATCH);
        check(AppFeaturePolicy.rank("network data usage","connectivity",n,"office","org example office")!=SearchRank.NO_MATCH);
        check(AppFeaturePolicy.rank("example office preferences","preferences",p,"office","org example office")!=SearchRank.NO_MATCH);
        check(AppFeaturePolicy.rank("office","preferences",p,"office","org example office")==SearchRank.NO_MATCH);
        check(AppFeaturePolicy.rank("org example office","preferences",p,"office","org example office")==SearchRank.NO_MATCH);
        check(AppFeaturePolicy.rank("delete network settings","connectivity",n,"office","org example office")==SearchRank.NO_MATCH);
        System.out.println("App features: valid contracts, publication checks, scoped preferences/network ranking passed.");
    }
    private static void check(boolean ok){ if(!ok)throw new AssertionError(); }
}
