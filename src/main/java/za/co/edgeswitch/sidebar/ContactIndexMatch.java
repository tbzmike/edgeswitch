package za.co.edgeswitch.sidebar;

import java.util.List;

/** Memory-only matching policy for a contact snapshot. */
final class ContactIndexMatch {
    private ContactIndexMatch() {}

    static String digits(String input) {
        StringBuilder normalized=new StringBuilder();
        for(int i=0;i<input.length();i++) {
            int digit=Character.digit(input.charAt(i),10);
            if(digit>=0) normalized.append((char)('0'+digit));
        }
        return normalized.toString();
    }

    static final class Query {
        final String key;
        final String[] tokens;
        final boolean phone;
        Query(String normalized) {
            phone=ContactSearchPolicy.phoneQuery(normalized);
            key=phone?digits(normalized):normalized;
            tokens=phone?new String[0]:normalized.split(" ");
        }

        int rank(String name,String[] words,List<String> numbers) {
            if(key.isEmpty()) return SearchRank.NO_MATCH;
            if(phone) {
                for(String number:numbers) if(number.contains(key)) return 2;
                return SearchRank.NO_MATCH;
            }
            if(name.equals(key)) return 0;
            if(name.startsWith(key)) return 1;
            boolean prefixes=true, substrings=true;
            for(String token:tokens) {
                boolean prefix=false;
                for(String word:words) if(word.startsWith(token)) {prefix=true;break;}
                prefixes&=prefix;
                substrings&=name.contains(token);
            }
            if(prefixes) return 2;
            if(name.contains(key)) return 3;
            return substrings?4:SearchRank.fuzzy(tokens,name,words);
        }
    }

    static int scoped(int ordinary,String scope,String routeScope,int tagRank) {
        return Math.min(scope.isEmpty()||scope.equals(routeScope)?ordinary:SearchRank.NO_MATCH,tagRank);
    }
}
