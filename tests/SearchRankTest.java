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
        eq(SearchRank.score(SearchRank.key("CHST"),"chat",""),SearchRank.FUZZY_WHOLE);
        eq(SearchRank.score("caht","chat",""),SearchRank.FUZZY_WHOLE);
        eq(SearchRank.score("chatt","chat",""),SearchRank.FUZZY_WHOLE);
        eq(SearchRank.score("wirless","wireless",""),SearchRank.FUZZY_WHOLE);
        eq(SearchRank.score("chst","start chat",""),SearchRank.FUZZY_WORD);
        eq(SearchRank.score("chst","chatgpt",""),SearchRank.FUZZY_PREFIX);
        eq(SearchRank.score("xhats","whatsapp",""),SearchRank.NO_MATCH);
        eq(SearchRank.score("chsz","chatgpt",""),SearchRank.NO_MATCH);
        eq(SearchRank.score("wirless debuggign","wireless debugging",""),SearchRank.FUZZY_TWO_WORDS);
        eq(SearchRank.score("wi fi","wi fi settings",""),1);
        eq(SearchRank.score("chs","chat",""),SearchRank.NO_MATCH);
        eq(SearchRank.score("chsz","chat",""),SearchRank.NO_MATCH);
        eq(SearchRank.score("chst","other","com chat"),SearchRank.NO_MATCH);
        eq(SearchRank.score("chst","chat","com chst"),6);
        eq(SearchRank.score("chst","chst",""),0);
        eq(SearchRank.score("1235","1234",""),SearchRank.NO_MATCH);
        eq(SearchRank.score("chst missing","chat",""),SearchRank.NO_MATCH);
        eq(SearchRank.demote(SearchRank.FUZZY_WHOLE,2),SearchRank.FUZZY_TWO_WORDS);
        eq(SearchRank.demote(SearchRank.NO_MATCH,2),SearchRank.NO_MATCH);
        System.out.println("Search ranking: "+count+" checks passed");
    }
    static void eq(Object a,Object b) {
        if(!a.equals(b)) throw new AssertionError(a+" != "+b);
        count++;
    }
}
