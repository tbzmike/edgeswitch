package za.co.edgeswitch.sidebar;

import java.io.*;
import java.util.*;

public final class SemanticSearchTest {
    public static void main(String[] args) throws Exception {
        File model=new File(args[0]),vocab=new File(args[1]);
        String[] labels={"CamScanner","VLC","WhatsApp","X-plore","Calculator","Banking"};
        String[] descriptions={
            "Scan paper documents with your phone camera. Convert photos into PDF documents, digitize receipts and extract text from scanned paperwork.",
            "Play local videos and music. Supports movies, media streams, subtitles and a broad range of video formats.",
            "Private messaging, share photos and make voice and video calls to friends and family.",
            "Dual-pane file manager to browse folders, copy files and manage ZIP archives and FTP network storage.",
            "Scientific calculations with fractions, trigonometry, percentages, roots and arithmetic.",
            "Mobile banking to pay bills, transfer funds and make secure payments to other people."
        };
        String[] natural={"turn a picture of paperwork into a digital file","watch films","call my friends","manage compressed folders","work out fractions","send money to somebody"};
        float[][] vectors=new float[labels.length][];
        long open=System.nanoTime();
        try(SemanticEncoder encoder=new SemanticEncoder(model,vocab)){
            System.out.println("Model cold load ms "+(System.nanoTime()-open)/1e6);
            for(int i=0;i<labels.length;i++)vectors[i]=SemanticCache.encodeDescription(encoder,labels[i]+". "+descriptions[i]);
            SemanticVectorIndex index=new SemanticVectorIndex(labels,vectors);
            for(int i=0;i<labels.length;i++){
                long start=System.nanoTime();float[] q=encoder.encode(natural[i]);double embed=(System.nanoTime()-start)/1e6;
                SemanticVectorIndex.Hit best=index.query(q,3,false).get(0);
                System.out.printf(Locale.ROOT,"%s -> %s (%.3f), query embedding %.1f ms%n",natural[i],labels[best.row],best.score,embed);
                if(best.row!=i||best.score<.25f)throw new AssertionError("wrong semantic match: "+natural[i]);
            }
        }
        int n=1500,dim=384;Random rand=new Random(812);String[] names=new String[n];float[][] v=new float[n][dim];
        for(int i=0;i<n;i++){names[i]="p"+i;for(int j=0;j<dim;j++)v[i][j]=(float)rand.nextGaussian();SemanticVectorIndex.normalize(v[i]);}
        SemanticVectorIndex test=new SemanticVectorIndex(names,v);
        long start=System.nanoTime();test.build();double build=(System.nanoTime()-start)/1e6;
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        test.writeGraph(new DataOutputStream(buffer));SemanticVectorIndex copy=new SemanticVectorIndex(names,v);
        copy.readGraph(new DataInputStream(new ByteArrayInputStream(buffer.toByteArray())));
        int hits=0,total=0;long exact=0,graph=0;
        for(int i=0;i<50;i++){float[] q=v[rand.nextInt(n)].clone();for(int j=0;j<dim;j++)q[j]+=0.008f*rand.nextGaussian();SemanticVectorIndex.normalize(q);
            start=System.nanoTime();List<SemanticVectorIndex.Hit> a=test.exact(q,10);exact+=System.nanoTime()-start;
            start=System.nanoTime();List<SemanticVectorIndex.Hit> b=copy.query(q,10,true);graph+=System.nanoTime()-start;
            Set<Integer> ids=new HashSet<>();for(SemanticVectorIndex.Hit hit:a)ids.add(hit.row);
            for(SemanticVectorIndex.Hit hit:b)if(ids.contains(hit.row))hits++;
            total+=10;if(a.get(0).row!=b.get(0).row)throw new AssertionError("wrong top HNSW match");
        }
        double recall=(double)hits/total;
        System.out.printf(Locale.ROOT,"Synthetic 1500 vectors: recall@10 %.3f, exact %.3f ms, HNSW %.3f ms, graph build %.0f ms%n",recall,exact/50e6,graph/50e6,build);
        if(recall<.85)throw new AssertionError("Low HNSW recall");
        System.out.println("PASS: actual model semantic retrieval, exact and HNSW speed/quality and graph persistence");
    }
}
