package za.co.edgeswitch.sidebar;

import java.io.*;
import java.util.*;

/** Per-package app vectors persist; only changed descriptions are embedded again. */
final class SemanticCache {
    private static final int MAGIC=0x45534d32, MAX=5000;
    static final class Row{
        final String pkg;final byte[] digest;final float[] vector;
        Row(String pkg,byte[] digest,float[] vector){this.pkg=pkg;this.digest=digest;this.vector=vector;}
    }
    static final class Loaded{
        final Map<String,Row> rows;final SemanticVectorIndex index;
        Loaded(Map<String,Row> rows,SemanticVectorIndex index){this.rows=rows;this.index=index;}
    }
    static Map<String,Row> read(File file) throws IOException{return load(file,"Exact").rows;}
    static Loaded load(File file) throws IOException{return load(file,"HNSW");}
    static Loaded load(File file,String mode) throws IOException{
        Map<String,Row> rows=new LinkedHashMap<>();
        if(!file.exists())return new Loaded(rows,index(rows));
        if(file.length()>16L*1024*1024)throw new IOException("Index too large");
        return load(new FileInputStream(file),mode);
    }
    static Loaded load(InputStream source,String mode)throws IOException{
        Map<String,Row> rows=new LinkedHashMap<>();
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(source))){
            if(in.readInt()!=MAGIC)throw new IOException("Invalid semantic index");
            int count=in.readInt();if(count<0||count>MAX)throw new IOException("Invalid row count");
            for(int i=0;i<count;i++){
                String pkg=in.readUTF();byte[] digest=new byte[32];in.readFully(digest);
                float[] vector=new float[SemanticEncoder.DIM];for(int j=0;j<vector.length;j++)vector[j]=in.readFloat();
                SemanticVectorIndex.normalize(vector);rows.put(pkg,new Row(pkg,digest,vector));
            }
            SemanticVectorIndex index=index(rows);
            // Exact search (and Auto for small indexes) does not allocate or traverse the graph.
            // The optional graph remains on disk for a future explicit HNSW selection.
            boolean useGraph="HNSW".equals(mode)||("Auto".equals(mode)&&count>=SemanticVectorIndex.AUTO_GRAPH_AT);
            if(useGraph){index.readGraph(in);if(in.read()!=-1)throw new IOException("Unexpected index data");}
            return new Loaded(rows,index);
        }
    }
    static void save(File file,Map<String,Row> rows) throws IOException,InterruptedException{
        save(file,rows,SemanticWork.NONE,SemanticWork.NONE);
    }
    static void save(File file,Map<String,Row> rows,SemanticWork graphProgress,SemanticWork writeProgress) throws IOException,InterruptedException{
        if(rows.size()>MAX)throw new IOException("Index limit");
        SemanticVectorIndex graph=index(rows);graph.build(graphProgress);
        File tmp=new File(file.getParentFile(),file.getName()+".new");
        try{
            try(FileOutputStream stream=new FileOutputStream(tmp);
                DataOutputStream out=new DataOutputStream(new BufferedOutputStream(stream))){
                out.writeInt(MAGIC);out.writeInt(rows.size());
                int written=0;
                for(Row r:rows.values()){
                    writeProgress.step(written++,rows.size());
                    out.writeUTF(r.pkg);out.write(r.digest);for(float x:r.vector)out.writeFloat(x);
                }
                writeProgress.step(written,rows.size());
                graph.writeGraph(out);
                out.flush();stream.getFD().sync();
            }
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            if(!tmp.renameTo(file))throw new IOException("Index not saved");
        }finally{tmp.delete();}
    }
    static SemanticVectorIndex index(Map<String,Row> rec){
        String[] pkgs=new String[rec.size()];float[][] vectors=new float[rec.size()][];int n=0;
        for(Row row:rec.values()){pkgs[n]=row.pkg;vectors[n++]=row.vector;}
        return new SemanticVectorIndex(pkgs,vectors);
    }
    static float[] encodeDescription(SemanticEncoder encoder,String text) throws Exception{
        // Approximate word budgeting so useful later sections can contribute. Maximum four
        // 80-word chunks; each is bounded by the model's own WordPiece token limit.
        return encodeDescription(encoder,text,SemanticWork.NONE);
    }
    static float[] encodeDescription(SemanticEncoder encoder,String text,SemanticWork progress) throws Exception{
        String[] words=text.split("\\s+");float[] result=new float[SemanticEncoder.DIM];
        for(int start=0;start<Math.min(words.length,320);start+=80){
            progress.step(start,Math.min(words.length,320));
            StringBuilder chunk=new StringBuilder();
            for(int i=start;i<Math.min(start+80,words.length);i++)chunk.append(words[i]).append(' ');
            float[] vector=encoder.encode(chunk.toString());
            for(int i=0;i<result.length;i++)result[i]+=vector[i];
        }
        SemanticVectorIndex.normalize(result);return result;
    }
}
