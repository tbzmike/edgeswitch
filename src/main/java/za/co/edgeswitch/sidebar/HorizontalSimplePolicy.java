package za.co.edgeswitch.sidebar;

/** Pure viewport sizing for the horizontally virtualized Simple cards. */
final class HorizontalSimplePolicy {
    private HorizontalSimplePolicy(){}
    static int cardWidth(int viewport,int minimum,int maximum){
        if(viewport<=0)return minimum;
        return Math.min(viewport,Math.max(minimum,Math.min(maximum,Math.round(viewport*.36f))));
    }
    static int trackWidth(int size,int stride,int gap,int viewport){
        return (int)Math.max(viewport,Math.min(Integer.MAX_VALUE-4096L,Math.max(0L,(long)Math.max(0,size)*stride-gap)));
    }
    static int first(int size,int x,int stride){
        return Math.max(0,Math.min(size,Math.max(0,x)/Math.max(1,stride)-2));
    }
    static int end(int size,int x,int viewport,int stride){
        long edge=(long)Math.max(0,x)+Math.max(0,viewport);
        return (int)Math.max(0,Math.min(size,edge/Math.max(1,stride)+3));
    }
}
