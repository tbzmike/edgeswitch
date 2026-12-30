package za.co.edgeswitch.sidebar;

import java.util.Random;
import java.util.Arrays;

public final class PreparedSearchRankTest {
    static volatile long sink;
    private static final String[] WORDS={"chat","chatgpt","whatsapp","wireless","debugging","settings","camera","data","private","remote","screen","network","application","usage","toolbox","media","control","route","document","notification","history","123","wi","fi","éclair","東京","exposé"};
    private static String item(Random r,int max){
        StringBuilder b=new StringBuilder();
        for(int n=1+r.nextInt(max);n>0;n--){
            if(b.length()>0)b.append(' ');
            b.append(WORDS[r.nextInt(WORDS.length)]);
        }
        return SearchRank.key(b.toString());
    }
    private static String typo(Random r,String value){
        if(value.length()<4)return value;
        int at=r.nextInt(value.length());
        switch(r.nextInt(4)){
            case 0:return value.substring(0,at)+"x"+value.substring(at+1);
            case 1:return value.substring(0,at)+value.substring(at+1);
            case 2:return value.substring(0,at)+"x"+value.substring(at);
            default:return value.substring(0,Math.min(at+1,value.length()));
        }
    }
    public static void main(String[] args){
        Random random=new Random(981212L);
        for(int i=0;i<100000;i++){
            String label=item(random,4),pkg=item(random,4);
            String query=SearchRank.key(typo(random,i%3==0?label:item(random,3)));
            int before=PreviousSearchRank.score(query,label,pkg);
            int after=SearchRank.query(query).score(label,pkg);
            if(before!=after)throw new AssertionError(query+" | "+label+" | "+pkg+" "+before+" != "+after);
        }
        System.out.println("PASS: 100,000 exact before/after rank comparisons (literal, typo, Unicode and reordered words).");
        String[] labels=new String[6000],pkgs=new String[6000];
        for(int i=0;i<labels.length;i++){labels[i]=item(random,4);pkgs[i]=item(random,4);}
        String[] queries={"ca","cam","camer","camera","ch","chst","wireless debug","wirless debuggign","wifi","wi fi","notification history","data usage","123","remote control","nothing"};
        for(int i=0;i<4;i++){run(false,labels,pkgs,queries);run(true,labels,pkgs,queries);}
        long[] baseline=new long[7],current=new long[7];
        for(int i=0;i<7;i++){
            if(i%2==0){baseline[i]=run(false,labels,pkgs,queries);current[i]=run(true,labels,pkgs,queries);}
            else{current[i]=run(true,labels,pkgs,queries);baseline[i]=run(false,labels,pkgs,queries);}
        }
        Arrays.sort(baseline);Arrays.sort(current);
        System.out.printf("Prepared rank 90,000 rows/queries: previous %.2f ms; candidate %.2f ms (medians; not Android end-to-end).%n",baseline[3]/1e6,current[3]/1e6);
        if(current[3]>baseline[3]*1.4+5_000_000L)throw new AssertionError("Ranking performance materially regressed");
    }
    private static long run(boolean prepared,String[] labels,String[] pkgs,String[] queries){
        long start=System.nanoTime(),sum=0;
        for(String q:queries){
            SearchRank.Query ready=SearchRank.query(q);
            for(int i=0;i<labels.length;i++)
                sum+=prepared?ready.score(labels[i],pkgs[i]):PreviousSearchRank.score(q,labels[i],pkgs[i]);
        }
        long elapsed=System.nanoTime()-start;
        sink=sum;
        return elapsed;
    }
}
