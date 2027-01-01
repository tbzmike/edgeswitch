package za.co.edgeswitch.sidebar;

import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class SemanticRefreshHostTest {
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("ai-refresh-host").toFile();
        try{
            File stage=new File(dir,"stage");stage.mkdir();
            File[] live={new File(dir,"apps"),new File(dir,"features"),new File(dir,"tags")};
            File[] candidates={new File(stage,"apps"),new File(stage,"features"),new File(stage,"tags")};
            for(int i=0;i<live.length;i++)Files.write(live[i].toPath(),new byte[]{(byte)i});
            Files.write(candidates[0].toPath(),new byte[]{11});
            try{SemanticBatchCommit.replace(candidates,live);throw new AssertionError("Incomplete batch accepted");}
            catch(IOException expected){}
            for(int i=0;i<live.length;i++)if(Files.readAllBytes(live[i].toPath())[0]!=(byte)i)
                throw new AssertionError("Incomplete batch changed live file");
            Files.write(candidates[1].toPath(),new byte[]{12});Files.write(candidates[2].toPath(),new byte[]{13});
            File blocked=new File(dir,"blocked");blocked.mkdir();Files.write(new File(blocked,"child").toPath(),new byte[]{9});
            try{SemanticBatchCommit.replace(candidates,new File[]{live[0],blocked,live[2]});throw new AssertionError("Invalid target accepted");}
            catch(IOException expected){}
            if(Files.readAllBytes(live[0].toPath())[0]!=0||Files.readAllBytes(live[2].toPath())[0]!=2)
                throw new AssertionError("Failed multi-index replacement lost previous index");
            Files.write(candidates[0].toPath(),new byte[]{11});
            SemanticBatchCommit.replace(candidates,live);
            for(int i=0;i<live.length;i++)if(Files.readAllBytes(live[i].toPath())[0]!=(byte)(11+i))
                throw new AssertionError("Successful batch missing live file");
            String[] labels=new String[80];float[][] vectors=new float[80][16];Random random=new Random(8);
            for(int i=0;i<80;i++){labels[i]="p"+i;for(int j=0;j<16;j++)vectors[i][j]=random.nextFloat();SemanticVectorIndex.normalize(vectors[i]);}
            SemanticVectorIndex graph=new SemanticVectorIndex(labels,vectors);
            try{
                graph.build((done,total)->{if(done==20)throw new InterruptedException();});
                throw new AssertionError("Graph failed cancellation checkpoint");
            }catch(InterruptedException expected){}
            if(graph.graphLoaded())throw new AssertionError("Cancelled graph retained unfinished structure");
            final int[] last={-1};
            graph.build((done,total)->{if(done<last[0]||total!=80)throw new AssertionError("False graph progress");last[0]=done;});
            if(last[0]!=80||!graph.graphLoaded())throw new AssertionError("Resumed graph not complete");
            System.out.println("PASS: graph node progress/cancellation and all-or-nothing index batch replacement");
        }finally{delete(dir);}
    }
    private static void delete(File file){File[] contents=file.listFiles();if(contents!=null)for(File child:contents)delete(child);file.delete();}
}
