package za.co.edgeswitch.sidebar;

import java.util.List;
import java.util.function.BiPredicate;

/** One removed item with its nearest original neighbors. Restores into the current list. */
final class RemovalUndo<T> {
    private final T item, before, after;
    private final int originalIndex;

    private RemovalUndo(T item,T before,T after,int originalIndex) {
        this.item=item;this.before=before;this.after=after;this.originalIndex=originalIndex;
    }

    static <T> RemovalUndo<T> remove(List<T> values,T target,BiPredicate<T,T> same) {
        int i=index(values,target,same);
        if(i<0)return null;
        T before=i==0?null:values.get(i-1);
        T after=i+1==values.size()?null:values.get(i+1);
        return new RemovalUndo<>(values.remove(i),before,after,i);
    }

    boolean restore(List<T> current,int limit,BiPredicate<T,T> same) {
        if(index(current,item,same)>=0)return true;
        if(current.size()>=limit)return false;
        int next=index(current,after,same), previous=index(current,before,same);
        int position=next>=0?next:previous>=0?previous+1:Math.min(originalIndex,current.size());
        current.add(position,item);
        return true;
    }

    private static <T> int index(List<T> values,T target,BiPredicate<T,T> same) {
        if(target!=null)for(int i=0;i<values.size();i++)if(same.test(values.get(i),target))return i;
        return -1;
    }
}
