package za.co.edgeswitch.sidebar;

public final class SearchRankTest {
    static int count;
    public static void main(String[] args) {
        eq(SearchRank.key("  CÁmera—Tools  "),"camera tools");
        eq(SearchRank.key("ＳＥＴＴＩＮＧＳ"),"settings");
        eq(SearchRank.score("settings","settings","x"),0);
        eq(SearchRank.score("settings","settings editor","x"),1);
        eq(SearchRank.score("tool set","settings tools","x"),2);
        eq(SearchRank.score("amera","camera","x"),3);
        eq(SearchRank.score("foo bar","myfoo mybar","x"),4);
        eq(SearchRank.score("com example app","other","com example app"),5);
        eq(SearchRank.score("example app","other","com example app"),6);
        eq(SearchRank.score("settings editor","settings","com example settings"),SearchRank.NO_MATCH);
        eq(SearchRank.score("","settings","com example settings"),SearchRank.NO_MATCH);
        System.out.println("Search ranking: "+count+" checks passed");
    }
    static void eq(Object a,Object b) {
        if(!a.equals(b)) throw new AssertionError(a+" != "+b);
        count++;
    }
}
