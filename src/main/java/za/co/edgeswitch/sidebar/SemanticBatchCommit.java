package za.co.edgeswitch.sidebar;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** All stage files must exist before the old searchable indexes are replaced.
 * A cooperative Stop never enters this final, short commit section. */
final class SemanticBatchCommit {
    static void replace(File[] candidates,File[] live) throws IOException{
        if(candidates.length!=live.length)throw new IOException("Mismatched index batch");
        File[] backups=new File[live.length];
        int changed=0;
        for(File candidate:candidates)if(!candidate.isFile())throw new IOException("Incomplete index batch");
        try{
            for(int i=0;i<live.length;i++)if(live[i].isFile()){
                backups[i]=new File(candidates[i].getParentFile(),"old-"+i+".bin");
                Files.copy(live[i].toPath(),backups[i].toPath(),StandardCopyOption.REPLACE_EXISTING);
            }
            for(int i=0;i<live.length;i++){
                Files.move(candidates[i].toPath(),live[i].toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
                changed++;
            }
        }catch(IOException failure){
            for(int i=changed-1;i>=0;i--)try{
                if(backups[i]!=null)Files.move(backups[i].toPath(),live[i].toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
                else Files.deleteIfExists(live[i].toPath());
            }catch(IOException rollback){failure.addSuppressed(rollback);}
            throw failure;
        }
    }
    private SemanticBatchCommit(){}
}
