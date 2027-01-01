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
            String[] keys={"settings:bluetooth","settings:night","settings:storage","settings:hotspot"};
            String[] texts={"Bluetooth. pair headphones. Bluetooth devices. pair Bluetooth",
                    "Night Light. blue light filter. eye comfort",
                    "Storage. internal storage. space. disk",
                    "Hotspot and tethering. Network and internet. mobile hotspot. usb tethering. wifi hotspot"};
            Map<String,SemanticCache.Row> phone=new LinkedHashMap<>();
            for(int i=0;i<keys.length;i++)phone.put(keys[i],new SemanticCache.Row(keys[i],new byte[32],SemanticCache.encodeDescription(encoder,texts[i])));
            File dir=java.nio.file.Files.createTempDirectory("es74-host").toFile();
            try {
                File f=new File(dir,"features.bin");SemanticCache.save(f,phone);
                SemanticVectorIndex features=SemanticCache.load(f).index;
                SemanticVectorIndex exactOnly=SemanticCache.load(f,"Exact").index;
                SemanticVectorIndex smallAuto=SemanticCache.load(f,"Auto").index;
                if(!features.graphLoaded()||exactOnly.graphLoaded()||smallAuto.graphLoaded())throw new AssertionError("Unneeded HNSW graph loaded");
                if(exactOnly.query(encoder.encode("connect wireless earbuds"),1,false).get(0).row!=0||exactOnly.graphLoaded())throw new AssertionError("Exact search unexpectedly builds graph");
                System.out.println("PASS: Exact and small Auto do not allocate HNSW graph");
                String[] phrases={"connect wireless earbuds","reduce glare before bed","free up space on my phone","share my internet connection"};
                for(int i=0;i<keys.length;i++){
                    float[] q=encoder.encode(phrases[i]);
                    for(boolean graph:new boolean[]{false,true}){
                        SemanticVectorIndex.Hit hit=features.query(q,3,graph).get(0);
                        System.out.printf(Locale.ROOT,"Phone %s -> %s %.3f (%s)%n",phrases[i],features.packages[hit.row],hit.score,graph?"HNSW":"Exact");
                        if(!keys[i].equals(features.packages[hit.row])||hit.score<.25f)throw new AssertionError("wrong phone feature meaning");
                    }
                }
                Map<String,SemanticCache.Row> tags=new LinkedHashMap<>();
                for(String tag:new String[]{"automobile repair and maintenance","financial planning","music and entertainment"})
                    tags.put(tag,new SemanticCache.Row(tag,new byte[32],encoder.encode(tag)));
                File tagFile=new File(dir,"tags.bin");SemanticCache.save(tagFile,tags);
                SemanticVectorIndex tagIndex=SemanticCache.load(tagFile).index;
                for(boolean graph:new boolean[]{false,true}){
                    SemanticVectorIndex.Hit hit=tagIndex.query(encoder.encode("fix my car"),3,graph).get(0);
                    System.out.printf(Locale.ROOT,"Tag fix my car -> %s %.3f%n",tagIndex.packages[hit.row],hit.score);
                    if(!"automobile repair and maintenance".equals(tagIndex.packages[hit.row])||hit.score<.25f)throw new AssertionError("wrong tag meaning");
                }
                SemanticCache.save(tagFile,Collections.emptyMap());
                if(SemanticCache.load(tagFile).index.vectors.length!=0)throw new AssertionError("empty tag index");
                if(SemanticCache.load(f).index.vectors.length!=4)throw new AssertionError("independent feature index changed");
            }finally{for(File file:dir.listFiles())file.delete();dir.delete();}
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
