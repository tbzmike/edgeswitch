package za.co.edgeswitch.sidebar;

/** Saved text is local history, not a command, tag, or remote autocomplete candidate. */
final class SavedWebMatch {
    private SavedWebMatch(){}
    static int rank(String normalized,String query){
        if(normalized.isEmpty()||normalized.startsWith("tag "))return SearchRank.NO_MATCH;
        int rank=SearchRank.score(normalized,SearchRank.key(query),"");
        return rank<=SearchRank.LAST_LITERAL?rank:SearchRank.NO_MATCH;
    }
}
