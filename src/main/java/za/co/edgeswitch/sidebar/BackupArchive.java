package za.co.edgeswitch.sidebar;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.regex.Pattern;

/** Bounded, streaming representation of already saved archive rows, never live notifications. */
final class BackupArchive {
    static final long MAX_BYTES=256L*1024*1024;
    private static final int MAGIC=0x45534131; // ESA1
    private static final int MAX_FIELD=1024;
    private static final Pattern ID=Pattern.compile("[a-f0-9]{64}");
    private static final Pattern PACKAGE=Pattern.compile("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)*");

    private BackupArchive(){}

    interface Receiver {void accept(Row row) throws IOException;}
    static final class Row {
        final String id,pkg,title,body;
        final long posted;
        Row(String id,long posted,String pkg,String title,String body){
            this.id=id;this.posted=posted;this.pkg=pkg;this.title=title;this.body=body;
        }
    }

    static final class Writer {
        private final DataOutputStream out;
        Writer(OutputStream target)throws IOException{
            out=new DataOutputStream(target);
            out.writeInt(MAGIC);
        }
        void row(Row r)throws IOException{
            validate(r);
            out.writeByte(1);
            out.writeUTF(r.id);out.writeLong(r.posted);out.writeUTF(r.pkg);
            nullable(out,r.title);nullable(out,r.body);
        }
        void finish()throws IOException{
            out.writeByte(0);
            out.flush();
        }
    }

    static int read(InputStream source,Receiver consume)throws IOException{
        DataInputStream in=new DataInputStream(source);
        if(in.readInt()!=MAGIC)throw invalid();
        int marker,count=0;
        while((marker=in.readUnsignedByte())!=0){
            if(marker!=1)throw invalid();
            Row row=new Row(in.readUTF(),in.readLong(),in.readUTF(),nullable(in),nullable(in));
            validate(row);
            if(consume!=null)consume.accept(row);
            count++;
        }
        if(in.read()!=-1)throw invalid();
        return count;
    }

    private static void validate(Row r)throws IOException{
        if(!ID.matcher(r.id).matches()||r.posted<=0||r.pkg.length()>MAX_FIELD
                ||!PACKAGE.matcher(r.pkg).matches()||(r.title!=null&&r.title.length()>MAX_FIELD)
                ||(r.body!=null&&r.body.length()>MAX_FIELD))throw invalid();
    }
    private static IOException invalid(){return new IOException("Invalid archive inside backup");}
    private static void nullable(DataOutputStream out,String text)throws IOException{
        out.writeBoolean(text!=null);
        if(text!=null)out.writeUTF(text);
    }
    private static String nullable(DataInputStream in)throws IOException{
        int kind=in.readUnsignedByte();
        if(kind==0)return null;
        if(kind!=1)throw invalid();
        return in.readUTF();
    }
}
