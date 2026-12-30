package za.co.edgeswitch.sidebar;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

final class PreviousSearchRank {
    static final int NO_MATCH = Integer.MAX_VALUE;
    static final int LAST_LITERAL = 6;
    static final int FUZZY_WHOLE = 7;
    static final int FUZZY_WORD = 8;
    static final int FUZZY_TWO_WORDS = 9;
    static final int FUZZY_PREFIX = 10;
    static final int RANK_COUNT = FUZZY_PREFIX+1;
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern SEPARATORS = Pattern.compile("[^\\p{L}\\p{N}]+");
    private PreviousSearchRank() {}

    static String key(String raw) {
        String plain = MARKS.matcher(Normalizer.normalize(raw,Normalizer.Form.NFKD)).replaceAll("");
        return SEPARATORS.matcher(plain.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }

    static int score(String query,String label,String packageName) {
        if (query.isEmpty()) return NO_MATCH;
        if (label.equals(query)) return 0;
        if (label.startsWith(query)) return 1;
        String[] terms = query.split(" ");
        String[] words = label.split(" ");
        boolean allWordPrefixes = true, allSubstrings = true;
        for (String term : terms) {
            boolean begins = false;
            for (String word : words) if (word.startsWith(term)) { begins = true; break; }
            allWordPrefixes &= begins;
            allSubstrings &= label.contains(term);
        }
        if (allWordPrefixes) return 2;
        if (label.contains(query)) return 3;
        if (allSubstrings) return 4;
        if (packageName.equals(query)) return 5;
        boolean packageMatch = !packageName.isEmpty();
        for (String term : terms) packageMatch &= packageName.contains(term);
        if (packageMatch) return LAST_LITERAL;
        return fuzzy(terms,label,words);
    }

    static int demote(int rank,int amount) {
        if(rank==NO_MATCH) return rank;
        return Math.min(rank<=LAST_LITERAL?LAST_LITERAL:FUZZY_PREFIX,rank+amount);
    }

    // Called only after literal matching. Tolerate one insertion, deletion,
    // substitution, or adjacent swap per word; do not guess at numbers,
    // short abbreviations. Longer words also accept a guarded typo-prefix.
    static int fuzzy(String[] terms,String label,String[] words) {
        int edits=0;
        boolean prefix=false;
        for(String term:terms) {
            if(label.contains(term)) continue;
            if(term.length()<4 || term.length()>40) return NO_MATCH;
            boolean letters=true;
            for(int i=0;i<term.length();i++) letters &= Character.isLetter(term.charAt(i));
            if(!letters) return NO_MATCH;
            boolean close=false, prefixMatch=false;
            for(String word:words) {
                if(oneEdit(term,word,word.length())) { close=true; break; }
                if(!prefixMatch && word.length()>term.length()
                        && word.regionMatches(0,term,0,2)
                        && oneEdit(term,word,term.length())) prefixMatch=true;
            }
            if(!close && (!prefixMatch || prefix)) return NO_MATCH;
            prefix |= !close;
            if(++edits>2) return NO_MATCH;
        }
        if(edits==0) return NO_MATCH;
        if(prefix) return FUZZY_PREFIX;
        if(edits==2) return FUZZY_TWO_WORDS;
        return terms.length==1 && words.length==1 ? FUZZY_WHOLE : FUZZY_WORD;
    }

    private static boolean oneEdit(String left,String right,int b) {
        int a=left.length();
        if(b<4 || Math.abs(a-b)>1) return false;
        int i=0;
        while(i<a && i<b && left.charAt(i)==right.charAt(i)) i++;
        if(a==b) {
            if(i==a) return false;
            return left.regionMatches(i+1,right,i+1,a-i-1)
                    || (i+1<a && left.charAt(i)==right.charAt(i+1)
                    && left.charAt(i+1)==right.charAt(i)
                    && left.regionMatches(i+2,right,i+2,a-i-2));
        }
        return a>b ? left.regionMatches(i+1,right,i,b-i)
                : left.regionMatches(i,right,i+1,a-i);
    }
}
