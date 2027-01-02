package za.co.edgeswitch.sidebar;

import java.io.*;
import java.security.MessageDigest;
import java.util.*;

public final class ShellPresetIndexTest {
    public static void main(String[] args)throws Exception{
        File dest=new File(args[2]);
        Map<String,String> corpus=LocalShellPresets.corpus();
        if(corpus.size()!=LocalShellPresets.count()||corpus.size()<203)throw new AssertionError("Preset catalogue size/identity");
        Set<String> commands=new HashSet<>();
        for(LocalShellPresets.Preset p:LocalShellPresets.search(LocalShellPresets.ALL,"")){
            if(!commands.add(p.command)||p.explanation.isEmpty()||!LocalShellOutput.valid(p.fill(p.argument().equals("package")?"za.co.edgeswitch.sidebar":p.argument().equals("path")?"/sdcard/Photo's file.png":null)))
                throw new AssertionError("Invalid preset "+p.title);
        }
        if(LocalShellPresets.search("Battery and power","battery temperature").isEmpty()||!LocalShellPresets.search("Networking","battery temperature").isEmpty())throw new AssertionError("Category filter");
        LocalShellPresets.Preset path=LocalShellPresets.byKey("adb-preset:file-sha-256");
        if(!path.fill("/sdcard/a'; echo injected").equals("sha256sum '/sdcard/a'\\''; echo injected'"))throw new AssertionError("Path quoting: "+path.fill("/sdcard/a'; echo injected"));
        try{LocalShellPresets.byKey("adb-preset:memory-by-application").fill("a; echo injection");throw new AssertionError("Invalid package accepted");}catch(IllegalArgumentException expected){}
        try(SemanticEncoder encoder=new SemanticEncoder(new File(args[0]),new File(args[1]))){
            if(args.length>3&&args[3].equals("generate")){
                Map<String,SemanticCache.Row> vectors=new LinkedHashMap<>();
                for(Map.Entry<String,String> row:corpus.entrySet()){
                    byte[] digest=MessageDigest.getInstance("SHA-256").digest(row.getValue().getBytes("UTF-8"));
                    vectors.put(row.getKey(),new SemanticCache.Row(row.getKey(),digest,SemanticCache.encodeDescription(encoder,row.getValue())));
                }
                SemanticCache.save(dest,vectors);
            }
            SemanticCache.Loaded exact=SemanticCache.load(dest,"Exact"),graph=SemanticCache.load(dest,"HNSW");
            if(!graph.index.graphLoaded()||exact.index.graphLoaded()||!exact.rows.keySet().equals(corpus.keySet()))throw new AssertionError("Bad index");
            for(Map.Entry<String,String> row:corpus.entrySet()){
                if(!Arrays.equals(exact.rows.get(row.getKey()).digest,MessageDigest.getInstance("SHA-256").digest(row.getValue().getBytes("UTF-8"))))throw new AssertionError("Stale preset "+row.getKey());
            }
            String[][] cases={
                {"how much random access memory is available","memory","detailed-ram"},
                {"how hot is my phone battery","battery-temperature","battery-status","thermal-status"},
                {"what is the phone's operating system release","android-version","build-number","android-api-level"},
                {"find applications that came with the phone","system-apps","packages"},
                {"how much room remains on my device's disk","storage-usage","internal-storage-space","storage-statistics","shared-storage-space"},
                {"calculate a cryptographic checksum for a download","file-sha-256","file-md5"},
                {"view recent fatal application failures","crash-buffer","recent-fatal-errors","recent-errors","native-crash-diagnostics","application-exit-history"},
                {"what network address does the handset have","network-status","network-interfaces"},
                {"which software is using processing power","cpu-usage-by-process","cpu-snapshot"},
                {"see the active display pixel dimensions","screen-resolution","display-details","screen-density"}
            };
            for(String[] test:cases){
                float[] query=encoder.encode(test[0]);
                for(SemanticVectorIndex index:new SemanticVectorIndex[]{exact.index,graph.index}){
                    List<SemanticVectorIndex.Hit> hits=index.query(query,12,index.graphLoaded());
                    boolean found=false;
                    for(SemanticVectorIndex.Hit hit:hits){
                        if(hit.score<.25f||hit.score<hits.get(0).score-.14f)continue;
                        for(int i=1;i<test.length;i++)if(index.packages[hit.row].equals(LocalShellPresets.PREFIX+test[i]))found=true;
                    }
                    System.out.println((index.graphLoaded()?"HNSW":"Exact")+" "+test[0]+" → "+index.packages[hits.get(0).row]+" "+hits.get(0).score);
                    if(!found)throw new AssertionError("No expected meaning match "+test[0]);
                }
            }
        }
        System.out.println("PASS "+corpus.size()+" explained unique presets, argument validation, real model Exact/HNSW and persisted index.");
    }
}
