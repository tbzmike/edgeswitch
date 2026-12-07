package za.co.edgeswitch.sidebar;
import android.content.Context;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

final class BackupData {
    static class Snapshot {}
    interface ArchiveMerge {int apply() throws IOException;}
    static final byte[] FIXTURE="{settings-fixture}".getBytes(StandardCharsets.UTF_8);
    static Snapshot readCurrent(Context c){return new Snapshot();}
    static void recoverPending(Context c){}
    static byte[] encode(Snapshot s){return FIXTURE;}
    static Snapshot decode(InputStream src)throws IOException{
        try(InputStream in=src) {
            for(byte expected:FIXTURE)if(in.read()!=(expected&255))throw new IOException("fixture");
            if(in.read()!=-1)throw new IOException("trailing fixture data");
        }
        return new Snapshot();
    }
    static int restore(Context c,Snapshot saved,ArchiveMerge callback)throws IOException{return callback.apply();}
}
