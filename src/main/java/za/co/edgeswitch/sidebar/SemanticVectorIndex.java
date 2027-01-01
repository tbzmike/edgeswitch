package za.co.edgeswitch.sidebar;

import java.util.*;
import java.io.*;

/** Bounded cosine ANN with deterministic hierarchical graph; exact route for small catalogues. */
final class SemanticVectorIndex {
    static final int AUTO_GRAPH_AT=1024, M=16, EF_BUILD=64, EF_SEARCH=64, MAX_LEVEL=8;
    static final class Hit {
        final int row;final float score;
        Hit(int row,float score){this.row=row;this.score=score;}
    }
    private static final Comparator<Hit> BEST=(a,b)->a.score!=b.score?Float.compare(b.score,a.score):Integer.compare(a.row,b.row);
    final String[] packages; final float[][] vectors;
    private final ArrayList<ArrayList<ArrayList<Integer>>> levels=new ArrayList<>();
    private int entry=-1,top=-1;
    SemanticVectorIndex(String[] packages,float[][] vectors){
        if(packages.length!=vectors.length)throw new IllegalArgumentException();
        this.packages=packages;this.vectors=vectors;
    }
    boolean graphLoaded(){return entry>=0&&!levels.isEmpty();}
    static void normalize(float[] v){
        double s=0;for(float x:v){if(!Float.isFinite(x))throw new IllegalArgumentException("Invalid vector");s+=(double)x*x;}
        if(s<=0)throw new IllegalArgumentException("Empty vector");float inv=(float)(1/Math.sqrt(s));for(int i=0;i<v.length;i++)v[i]*=inv;
    }
    static float dot(float[] a,float[] b){float x=0;for(int i=0;i<a.length;i++)x+=a[i]*b[i];return x;}
    List<Hit> exact(float[] q,int k){return exactAllowed(q,k,null);}
    List<Hit> exactAllowed(float[] q,int k,Set<String> allowed){
        if(k<=0)return Collections.emptyList();
        PriorityQueue<Hit> best=new PriorityQueue<>(BEST.reversed());
        for(int i=0;i<vectors.length;i++){if(allowed!=null&&!allowed.contains(packages[i]))continue;Hit h=new Hit(i,dot(q,vectors[i]));if(best.size()<k)best.add(h);else if(BEST.compare(h,best.peek())<0){best.poll();best.add(h);}}
        ArrayList<Hit> sorted=new ArrayList<>(best);sorted.sort(BEST);return sorted;
    }
    private List<Integer> links(int node,int level){return levels.get(node).get(level);}
    private Hit greedy(float[] q,int start,int level){
        Hit best=new Hit(start,dot(q,vectors[start]));boolean change;
        do{change=false;for(int neighbor:links(best.row,level)){Hit h=new Hit(neighbor,dot(q,vectors[neighbor]));
            if(BEST.compare(h,best)<0){best=h;change=true;}}}while(change);
        return best;
    }
    private List<Hit> layer(float[] q,int start,int level,int ef){
        PriorityQueue<Hit> queue=new PriorityQueue<>(BEST),best=new PriorityQueue<>(BEST.reversed());
        BitSet visited=new BitSet(vectors.length);
        Hit first=new Hit(start,dot(q,vectors[start]));queue.add(first);best.add(first);visited.set(start);
        while(!queue.isEmpty()){
            Hit h=queue.poll();if(best.size()>=ef&&BEST.compare(h,best.peek())>0)break;
            for(int n:links(h.row,level))if(!visited.get(n)){
                visited.set(n);Hit item=new Hit(n,dot(q,vectors[n]));
                if(best.size()<ef||BEST.compare(item,best.peek())<0){queue.add(item);best.add(item);if(best.size()>ef)best.poll();}
            }
        }
        ArrayList<Hit> sorted=new ArrayList<>(best);sorted.sort(BEST);return sorted;
    }
    private void connect(int a,int b,int level){
        List<Integer> list=links(a,level);
        if(!list.contains(b))list.add(b);
        int cap=level==0?M*2:M;
        if(list.size()>cap){
            list.sort((x,y)->Float.compare(dot(vectors[a],vectors[y]),dot(vectors[a],vectors[x])));
            list.subList(cap,list.size()).clear();
        }
    }
    void build() throws InterruptedException{build(SemanticWork.NONE);}
    void build(SemanticWork work) throws InterruptedException{
        if(levels.size()==vectors.length){work.step(vectors.length,vectors.length);return;}
        levels.clear();entry=-1;top=-1;Random random=new Random(73);
        for(int n=0;n<vectors.length;n++){
            try{work.step(n,vectors.length);}catch(InterruptedException cancelled){levels.clear();entry=-1;top=-1;throw cancelled;}
            int highest=0;while(highest<MAX_LEVEL&&random.nextDouble()<1.0/M)highest++;
            ArrayList<ArrayList<Integer>> node=new ArrayList<>();for(int l=0;l<=highest;l++)node.add(new ArrayList<>());
            levels.add(node);
            if(entry<0){entry=n;top=highest;continue;}
            int start=entry;
            for(int l=top;l>highest;l--)start=greedy(vectors[n],start,l).row;
            for(int l=Math.min(highest,top);l>=0;l--){
                List<Hit> near=layer(vectors[n],start,l,EF_BUILD);
                if(!near.isEmpty())start=near.get(0).row;
                // Diverse neighbours where possible, with nearest fallback to fill the degree bound.
                ArrayList<Hit> selected=new ArrayList<>();
                for(Hit candidate:near){boolean diverse=true;for(Hit s:selected)
                    if(dot(vectors[candidate.row],vectors[s.row])>candidate.score){diverse=false;break;}
                    if(diverse){selected.add(candidate);if(selected.size()==M)break;}}
                for(Hit candidate:near){if(selected.size()==M)break;if(!selected.contains(candidate))selected.add(candidate);}
                for(Hit h:selected){connect(n,h.row,l);connect(h.row,n,l);}
            }
            if(highest>top){top=highest;entry=n;}
        }
        work.step(vectors.length,vectors.length);
    }
    void writeGraph(DataOutputStream out) throws IOException{
        out.writeInt(entry);out.writeInt(top);out.writeInt(levels.size());
        for(ArrayList<ArrayList<Integer>> node:levels){
            out.writeInt(node.size());
            for(List<Integer> neighbors:node){out.writeInt(neighbors.size());for(int n:neighbors)out.writeInt(n);}
        }
    }
    void readGraph(DataInputStream in) throws IOException{
        int root=in.readInt(),height=in.readInt(),count=in.readInt();
        if(count==0&&root==-1&&height==-1){levels.clear();entry=-1;top=-1;return;}
        if(count!=vectors.length||root<0||root>=count||height<0||height>MAX_LEVEL)throw new IOException("Invalid graph");
        levels.clear();
        for(int i=0;i<count;i++){
            int n=in.readInt();if(n<=0||n>height+1)throw new IOException("Invalid level");
            ArrayList<ArrayList<Integer>> node=new ArrayList<>();
            for(int l=0;l<n;l++){
                int degree=in.readInt();if(degree<0||degree>(l==0?M*2:M))throw new IOException("Invalid degree");
                ArrayList<Integer> links=new ArrayList<>();
                for(int j=0;j<degree;j++){
                    int target=in.readInt();if(target<0||target>=count||target==i||links.contains(target))throw new IOException("Invalid edge");
                    links.add(target);
                }
                node.add(links);
            }
            levels.add(node);
        }
        if(levels.get(root).size()!=height+1)throw new IOException("Invalid root");
        for(ArrayList<ArrayList<Integer>> node:levels)for(int l=0;l<node.size();l++)
            for(int target:node.get(l))if(levels.get(target).size()<=l)throw new IOException("Invalid target level");
        entry=root;top=height;
    }
    List<Hit> query(float[] q,int k,boolean graph) throws InterruptedException{
        if(!graph||vectors.length==0||k<=0)return exact(q,k);
        build();int start=entry;
        for(int l=top;l>0;l--)start=greedy(q,start,l).row;
        List<Hit> result=layer(q,start,0,Math.max(k,EF_SEARCH));
        return result.subList(0,Math.min(k,result.size()));
    }
}
