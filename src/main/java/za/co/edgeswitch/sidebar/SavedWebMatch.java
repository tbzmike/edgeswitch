package za.co.edgeswitch.sidebar;

/** Saved text is local history, not a command, tag, or remote autocomplete candidate. */
final class SavedWebMatch {
    private SavedWebMatch(){}
    static boolean firstLetter(String normalized){
        return !normalized.isEmpty()&&normalized.codePointCount(0,normalized.length())==1
                &&Character.isLetter(normalized.codePointAt(0));
    }
    static int rank(String normalized,String query){
        if(normalized.isEmpty()||normalized.startsWith("tag "))return SearchRank.NO_MATCH;
        int rank=SearchRank.score(normalized,SearchRank.key(query),"");
        int limit=firstLetter(normalized)?1:SearchRank.LAST_LITERAL;
        return rank<=limit?rank:SearchRank.NO_MATCH;
    }
}
