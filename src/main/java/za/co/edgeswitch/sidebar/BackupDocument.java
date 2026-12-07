package za.co.edgeswitch.sidebar;

import android.content.Context;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Explicit document export and staged import. ZIP names are never used as local paths. */
final class BackupDocument implements AutoCloseable {
    private static final String SETTINGS="settings.json", ARCHIVE="notification-archive.bin";
    private static final long MAX_DOCUMENT_BYTES=BackupArchive.MAX_BYTES+8L*1024*1024;
    private final BackupData.Snapshot settings;
    private final File staged;
    final int archivedCount;

    private BackupDocument(BackupData.Snapshot settings, File staged,int count){
        this.settings=settings;this.staged=staged;this.archivedCount=count;
    }

    static void write(Context context,OutputStream target)throws IOException{
        BackupData.recoverPending(context);
        byte[] settings=BackupData.encode(BackupData.readCurrent(context));
        try(ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(target))){
            out.putNextEntry(new ZipEntry(SETTINGS));
            out.write(settings);
            out.closeEntry();
            out.putNextEntry(new ZipEntry(ARCHIVE));
            NotificationArchiveStore.writeBackup(context,new LimitedOutput(out,BackupArchive.MAX_BYTES));
            out.closeEntry();
            out.finish();
        }
    }

    static BackupDocument read(Context context,InputStream source)throws IOException{
        if(source==null)throw new IOException("No backup file");
        try(BufferedInputStream input=new BufferedInputStream(new LimitedInput(source,MAX_DOCUMENT_BYTES))){
            input.mark(4);
            int p=input.read(),k=input.read(),a=input.read(),b=input.read();
            input.reset();
            if(p!=0x50||k!=0x4b||a!=0x03||b!=0x04)
                return new BackupDocument(BackupData.decode(input),null,0);
            try(ZipInputStream zip=new ZipInputStream(input)){
                require(zip.getNextEntry(),SETTINGS);
                BackupData.Snapshot settings=BackupData.decode(new FilterInputStream(zip){
                    @Override public void close(){}
                });
                zip.closeEntry();
                require(zip.getNextEntry(),ARCHIVE);
                // The selected file may belong to a remote provider; stage and validate it
                // once in private cache so it cannot be replaced between preview and apply.
                File cache=context.getCacheDir();
                clearStale(cache);
                File temp=File.createTempFile("archive-restore-",".private",cache);
                boolean keep=false;
                try {
                    try(OutputStream out=new BufferedOutputStream(new FileOutputStream(temp))){
                        transfer(new LimitedInput(zip,BackupArchive.MAX_BYTES),out);
                    }
                    zip.closeEntry();
                    if(zip.getNextEntry()!=null)throw new IOException("Unexpected backup entry");
                    int count;
                    try(InputStream archived=new BufferedInputStream(new FileInputStream(temp))){
                        count=BackupArchive.read(archived,null);
                    }
                    BackupDocument backup=new BackupDocument(settings,temp,count);
                    keep=true;
                    return backup;
                } finally {if(!keep)temp.delete();}
            }
        }
    }

    int restore(Context context)throws IOException{
        return BackupData.restore(context,settings,()->{
            if(staged==null)return 0;
            try(InputStream data=new BufferedInputStream(new FileInputStream(staged))){
                return NotificationArchiveStore.mergeBackup(context,data);
            }
        });
    }

    @Override public void close(){if(staged!=null)staged.delete();}

    private static void clearStale(File cache){
        File[] files=cache.listFiles((dir,name)->name.startsWith("archive-restore-")&&name.endsWith(".private"));
        if(files==null)return;
        long before=System.currentTimeMillis()-24*60*60*1000L;
        for(File file:files)if(file.lastModified()<before)file.delete();
    }

    private static void require(ZipEntry entry,String expected)throws IOException{
        if(entry==null||entry.isDirectory()||!expected.equals(entry.getName()))
            throw new IOException("Not a supported EdgeSwitch backup");
    }

    private static void transfer(InputStream in,OutputStream out)throws IOException{
        byte[] buffer=new byte[16384];
        for(int n;(n=in.read(buffer))>=0;)if(n>0)out.write(buffer,0,n);
    }

    private static final class LimitedInput extends FilterInputStream {
        private long remaining;
        LimitedInput(InputStream source,long count){super(source);remaining=count;}
        @Override public int read()throws IOException{
            int result=in.read();
            if(result!=-1&&remaining--<=0)throw new IOException("Backup is too large");
            return result;
        }
        @Override public int read(byte[] b,int off,int len)throws IOException{
            int count=in.read(b,off,(int)Math.min((long)len,remaining+1));
            if(count>0){remaining-=count;if(remaining<0)throw new IOException("Backup is too large");}
            return count;
        }
    }

    private static final class LimitedOutput extends FilterOutputStream {
        private long remaining;
        LimitedOutput(OutputStream out,long count){super(out);remaining=count;}
        private void use(int length)throws IOException{
            if((remaining-=length)<0)throw new IOException("Notification archive is too large to back up");
        }
        @Override public void write(int value)throws IOException{use(1);out.write(value);}
        @Override public void write(byte[] b,int off,int len)throws IOException{use(len);out.write(b,off,len);}
    }
}
