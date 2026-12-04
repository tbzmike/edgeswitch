package za.co.edgeswitch.sidebar;

import android.content.ClipData;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.FileOutputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Private provider. Only chooser-granted, unguessable, read-only payloads are served. */
public final class ApkShareProvider extends ContentProvider {
    private static final String APK="application/vnd.android.package-archive";
    private static final String ZIP="application/zip";
    private static final long MAX_AGE=24*60*60*1000L;
    private static final String CACHE="apk-shares";
    private static final Map<String,Share> active=new LinkedHashMap<>();

    private static final class Share {
        final File file;
        final String name,mime;
        final long created=System.currentTimeMillis();
        Share(File file,String name,String mime) { this.file=file; this.name=name; this.mime=mime; }
    }

    static Intent prepare(Context c,String pkg) throws Exception {
        ApplicationInfo app=c.getPackageManager().getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
        File base=new File(app.sourceDir);
        if(!base.isFile()||!base.canRead()) throw new FileNotFoundException();
        String token=UUID.randomUUID().toString(), mime=APK;
        String name=pkg+".apk";
        File payload=base;
        File dir=new File(c.getCacheDir(),CACHE);
        if(dir.isDirectory()) {
            File[] old=dir.listFiles();
            if(old!=null) for(File f:old) if(f.lastModified()+MAX_AGE<System.currentTimeMillis()) f.delete();
        }
        if(app.splitSourceDirs!=null&&app.splitSourceDirs.length>0) {
            if(!dir.isDirectory()&&!dir.mkdirs()) throw new IOException("Could not prepare app archive");
            payload=new File(dir,token+".zip");
            try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(payload))) {
                out.setLevel(0);
                write(out,base,"base.apk");
                for(int i=0;i<app.splitSourceDirs.length;i++) {
                    File part=new File(app.splitSourceDirs[i]);
                    write(out,part,String.format(java.util.Locale.ROOT,"%02d_%s",i,part.getName()));
                }
            }catch(IOException failure) {
                payload.delete();
                throw failure;
            }
            mime=ZIP;
            name=pkg+"-split-apks.zip";
        }
        synchronized(active) {
            long now=System.currentTimeMillis();
            active.values().removeIf(s->s.created+MAX_AGE<now);
            if(active.size()>=16) active.remove(active.keySet().iterator().next());
            active.put(token,new Share(payload,name,mime));
        }
        Uri uri=new Uri.Builder().scheme("content").authority(c.getPackageName()+".apkshare")
                .appendPath(token).appendPath(name).build();
        Intent send=new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(name,uri));
        return Intent.createChooser(send,APK.equals(mime)?"Share APK":"Share split APKs (ZIP)")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    private static void write(ZipOutputStream out,File part,String entry) throws IOException {
        out.putNextEntry(new ZipEntry(entry));
        java.nio.file.Files.copy(part.toPath(),out);
        out.closeEntry();
    }

    private Share find(Uri uri) {
        if(uri.getPathSegments().size()!=2) return null;
        synchronized(active) {
            Share s=active.get(uri.getPathSegments().get(0));
            return s!=null&&s.created+MAX_AGE>=System.currentTimeMillis()
                    &&s.name.equals(uri.getLastPathSegment())?s:null;
        }
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){ Share s=find(uri); return s==null?null:s.mime; }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order) {
        Share s=find(uri);
        String[] columns=projection!=null?projection:new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor result=new MatrixCursor(columns);
        if(s==null) return result;
        Object[] row=new Object[columns.length];
        for(int i=0;i<columns.length;i++) {
            if(OpenableColumns.DISPLAY_NAME.equals(columns[i])) row[i]=s.name;
            if(OpenableColumns.SIZE.equals(columns[i])) row[i]=s.file.length();
        }
        result.addRow(row);
        return result;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        Share s=find(uri);
        if(!"r".equals(mode)||s==null) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(s.file,ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String selection,String[] args){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String selection,String[] args){throw new UnsupportedOperationException();}
}
