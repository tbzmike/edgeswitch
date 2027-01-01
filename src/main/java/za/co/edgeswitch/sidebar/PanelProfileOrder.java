package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/** A transient prefix only: neither recents nor user pins are rewritten. */
final class PanelProfileOrder {
    private PanelProfileOrder(){}

    static final class Layout<T> {
        final List<T> rows;
        final int prefix;
        Layout(List<T> rows,int prefix){this.rows=rows;this.prefix=prefix;}
    }

    static <T> Layout<T> apply(List<T> normal,List<T> catalog,List<String> orderedPackages,
                               Function<T,String> packageOf,Function<T,String> keyOf){
        if(orderedPackages.isEmpty())return new Layout<>(normal,0);
        Set<String> missing=new HashSet<>(orderedPackages);
        missing.remove(null);
        Map<String,T> byPackage=new HashMap<>();
        collect(normal,missing,byPackage,packageOf);
        collect(catalog,missing,byPackage,packageOf);
        List<T> pinned=new ArrayList<>();
        Set<String> chosenKeys=new HashSet<>();
        for(String pkg:orderedPackages){
            T row=byPackage.remove(pkg);
            if(row!=null&&chosenKeys.add(keyOf.apply(row)))pinned.add(row);
        }
        if(pinned.isEmpty())return new Layout<>(normal,0);
        int prefix=pinned.size();
        for(T row:normal)if(!chosenKeys.contains(keyOf.apply(row)))pinned.add(row);
        return new Layout<>(pinned,prefix);
    }

    private static <T> void collect(List<T> rows,Set<String> missing,Map<String,T> found,
                                    Function<T,String> packageOf){
        if(missing.isEmpty())return;
        for(T row:rows){
            String pkg=packageOf.apply(row);
            if(missing.remove(pkg)){found.put(pkg,row);if(missing.isEmpty())break;}
        }
    }
}
