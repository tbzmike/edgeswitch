package za.co.edgeswitch.sidebar;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

final class SearchRank {
    static final int NO_MATCH = Integer.MAX_VALUE;
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern SEPARATORS = Pattern.compile("[^\\p{L}\\p{N}]+");
    private SearchRank() {}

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
        for (String term : terms) if (!packageName.contains(term)) return NO_MATCH;
        return 6;
    }
}
