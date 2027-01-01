package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.List;

final class TagRules {
    private TagRules() {}
    static List<String> merge(List<String> old,List<String> add) {
        List<String> out=new ArrayList<>(old);
        for(String tag:add) {
            if(tag==null) continue;
            String text=tag.trim().replaceAll("[\\p{Cntrl}\\s]+"," ");
            if(text.length()>48) {
                int end=48;
                if(Character.isHighSurrogate(text.charAt(end-1))) end--;
                text=text.substring(0,end).trim();
            }
            String key=SearchRank.key(text);
            if(key.isEmpty()) continue;
            boolean exists=false;
            for(String prev:out) if(key.equals(SearchRank.key(prev))) { exists=true; break; }
            if(!exists && out.size()<16) out.add(text);
        }
        return out;
    }
    static int rank(String query,List<String> tags) {
        boolean only=query.startsWith("tag ") && query.length()>4;
        return rank(SearchRank.query(only?query.substring(4):query),only,tags);
    }
    static int rank(SearchRank.Query query,boolean only,List<String> tags) {
        int best=SearchRank.NO_MATCH;
        for(String tag:tags) best=Math.min(best,query.score(SearchRank.key(tag),""));
        if(best==SearchRank.NO_MATCH||only) return best;
        // Normal searches still prioritize exact item names; “tag ...” explicitly searches tags.
        return SearchRank.demote(best,1);
    }
}
