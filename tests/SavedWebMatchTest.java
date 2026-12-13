package za.co.edgeswitch.sidebar;
final class SavedWebMatchTest{
    private static void check(boolean x){if(!x)throw new AssertionError();}
    public static void main(String[] args){
        check(SavedWebMatch.rank("honor x6d geekbench","HONOR X6d Geekbench")==0);
        check(SavedWebMatch.rank("honor x6","Honor X6d Geekbench")==1);
        check(SavedWebMatch.rank("geek","Honor X6d Geekbench")!=SearchRank.NO_MATCH);
        check(SavedWebMatch.rank("cafe","Café Near Me")==1);
        check(SavedWebMatch.rank("tag honor","tag honor")==SearchRank.NO_MATCH);
        check(SavedWebMatch.rank("","Honor specs")==SearchRank.NO_MATCH);
        check(SavedWebMatch.rank("geck","Geek")==SearchRank.NO_MATCH);
        System.out.println("PASS: saved web search literal ranking and isolation");
    }
}
