package za.co.edgeswitch.sidebar;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Match only metadata for choices the caller already resolved. */
final class PickerAppFilter {
    private static final Pattern MARKS=Pattern.compile("\\p{M}+");
    private static final Pattern BREAKS=Pattern.compile("[^\\p{L}\\p{N}]+");
    private PickerAppFilter() {}

    static String key(String text) {
        String folded=Normalizer.normalize(text,Normalizer.Form.NFKD).toLowerCase(Locale.ROOT);
        return BREAKS.matcher(MARKS.matcher(folded).replaceAll("")).replaceAll(" ").trim();
    }

    static String[] terms(String raw) {
        String k=key(raw);
        return k.isEmpty()?new String[0]:k.split(" ");
    }

    static boolean matches(String key,String[] terms) {
        for(String term:terms) if(!key.contains(term))return false;
        return true;
    }
}
