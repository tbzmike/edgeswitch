package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/** Small ordered, deduplicated list of exact launcher component pairs. */
final class AppPairLedger {
    static final int LIMIT=32;
    private static final int MAX_PAYLOAD=33024, MAX_COMPONENT=256;
    private static final Pattern PACKAGE=Pattern.compile("[a-zA-Z_]\\w*(?:\\.[a-zA-Z_]\\w*)*");
    private static final Pattern CLASS=Pattern.compile("\\.?[a-zA-Z_$]\\w*(?:[.$][a-zA-Z0-9_$]+)*");

    private AppPairLedger() {}

    static Pair create(String first,String second) {
        if(!valid(first)||!valid(second)||pkg(first).equals(pkg(second))) return null;
        return new Pair(first,second);
    }

    static String pkg(String component) { return component.substring(0,component.indexOf('/')); }

    private static boolean valid(String component) {
        if(component==null||component.length()>MAX_COMPONENT) return false;
        int sep=component.indexOf('/');
        return sep>0 && PACKAGE.matcher(component.substring(0,sep)).matches()
                && CLASS.matcher(component.substring(sep+1)).matches();
    }

    static List<Pair> decode(String value) {
        List<Pair> result=new ArrayList<>();
        if(value==null || value.length()>MAX_PAYLOAD) return result;
        for(String row:value.split("\n",-1)) {
            int sep=row.indexOf('\t');
            if(sep<0) continue;
            Pair pair=create(row.substring(0,sep),row.substring(sep+1));
            if(pair==null || result.contains(pair)) continue;
            result.add(pair);
            if(result.size()>=LIMIT) break;
        }
        return result;
    }

    static String save(String value,Pair pair) {
        List<Pair> list=decode(value);
        if(pair==null) return encode(list);
        list.remove(pair);
        list.add(0,pair);
        if(list.size()>LIMIT) list.remove(list.size()-1);
        return encode(list);
    }

    static String remove(String value,Pair pair) {
        List<Pair> list=decode(value);
        list.remove(pair);
        return encode(list);
    }

    private static String encode(List<Pair> pairs) {
        StringBuilder result=new StringBuilder();
        for(Pair pair:pairs) result.append(pair.first).append('\t').append(pair.second).append('\n');
        return result.toString();
    }

    static final class Pair {
        final String first,second;
        private Pair(String first,String second) { this.first=first;this.second=second; }
        @Override public boolean equals(Object other) {
            if(!(other instanceof Pair)) return false;
            Pair pair=(Pair)other;
            return first.equals(pair.first)&&second.equals(pair.second);
        }
        @Override public int hashCode() { return Objects.hash(first,second); }
    }
}
