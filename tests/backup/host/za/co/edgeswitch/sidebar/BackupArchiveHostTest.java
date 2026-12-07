package za.co.edgeswitch.sidebar;
import android.content.Context;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class BackupArchiveHostTest {
    public static void main(String[] args)throws Exception{
        Path cache=Files.createTempDirectory("es-backup-synthetic");
        Context context=new Context(cache.toFile());
        BackupArchive.Row old=row('a',"Welcome 🌄","\nLine 2"), additional=row('b',null,"Other"), live=row('c',"Latest",null);
        NotificationArchiveStore.rows.put(old.id,old);
        NotificationArchiveStore.rows.put(additional.id,additional);
        ByteArrayOutputStream output=new ByteArrayOutputStream();
        BackupDocument.write(context,output);
        byte[] exported=output.toByteArray();
        NotificationArchiveStore.rows.clear();
        NotificationArchiveStore.rows.put(live.id,live);
        NotificationArchiveStore.rows.put(old.id,row('a',"Local copy",null));
        try(BackupDocument staged=BackupDocument.read(context,new ByteArrayInputStream(exported))){
            check(staged.archivedCount==2);
            check(NotificationArchiveStore.rows.size()==2); // preview is read-only
            check(staged.restore(context)==1);
            check(staged.restore(context)==0);
            check("Local copy".equals(NotificationArchiveStore.rows.get(old.id).title));
            check(NotificationArchiveStore.rows.get(live.id)==live);
            check(NotificationArchiveStore.rows.get(additional.id).title==null);
        }
        check(cache.toFile().list().length==0);
        try(BackupDocument legacy=BackupDocument.read(context,new ByteArrayInputStream(BackupData.FIXTURE))){
            check(legacy.archivedCount==0&&legacy.restore(context)==0&&NotificationArchiveStore.rows.size()==3);
        }
        ByteArrayOutputStream wire=new ByteArrayOutputStream();
        BackupArchive.Writer writer=new BackupArchive.Writer(wire);writer.row(old);writer.finish();
        check(BackupArchive.read(new ByteArrayInputStream(wire.toByteArray()),r->{
            check(r.title.equals(old.title)&&r.body.equals(old.body));
        })==1);
        byte[] truncated=Arrays.copyOf(wire.toByteArray(),wire.size()-1);
        rejects(()->BackupArchive.read(new ByteArrayInputStream(truncated),null));
        rejects(()->BackupDocument.read(context,new ByteArrayInputStream(badZip(truncated,false))));
        rejects(()->BackupDocument.read(context,new ByteArrayInputStream(badZip(wire.toByteArray(),true))));
        check(cache.toFile().list().length==0);
        Files.delete(cache);
        System.out.println("Archive backup/restore: actual ZIP format, two-row round trip, preserved newer data, deduplication, legacy routing, corruption and cleanup passed.");
    }
    private static byte[] badZip(byte[] wire,boolean extra)throws IOException {
        ByteArrayOutputStream target=new ByteArrayOutputStream();
        try(ZipOutputStream zip=new ZipOutputStream(target)){
            zip.putNextEntry(new ZipEntry("settings.json"));zip.write(BackupData.FIXTURE);zip.closeEntry();
            zip.putNextEntry(new ZipEntry("notification-archive.bin"));zip.write(wire);zip.closeEntry();
            if(extra){zip.putNextEntry(new ZipEntry("unexpected"));zip.closeEntry();}
        }
        return target.toByteArray();
    }
    private static BackupArchive.Row row(char id,String title,String body){
        char[] key=new char[64];Arrays.fill(key,id);
        return new BackupArchive.Row(new String(key),System.currentTimeMillis(),"test.fixture",title,body);
    }
    interface IO {void run()throws IOException;}
    private static void rejects(IO run)throws IOException{
        try{run.run();}catch(IOException expected){return;}
        throw new AssertionError("Malformed backup accepted");
    }
    private static void check(boolean yes){if(!yes)throw new AssertionError();}
}
