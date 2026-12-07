package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.DirectoryStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** On-demand, bounded, read-only access to Android shared storage volumes. */
final class SharedFiles {
    static final String AUTHORITY="za.co.edgeswitch.sidebar.sharedfiles";
    static final String DIRECTORY=DocumentsContract.Document.MIME_TYPE_DIR;
    static final class Volume {
        final String id,title;
        final File root;
        Volume(String id,String title,File root){this.id=id;this.title=title;this.root=root;}
        Uri tree(){return DocumentsContract.buildTreeDocumentUri(AUTHORITY,id);}
    }
    static boolean permitted(){return Build.VERSION.SDK_INT>=30&&Environment.isExternalStorageManager();}
    static boolean own(Uri uri){return uri!=null&&"content".equals(uri.getScheme())&&AUTHORITY.equals(uri.getAuthority());}
    static Map<String,Volume> volumes(Context context) {
        Map<String,Volume> roots=new LinkedHashMap<>();
        if(!permitted())return roots;
        StorageManager manager=context.getSystemService(StorageManager.class);
        if(manager!=null)for(StorageVolume volume:manager.getStorageVolumes()) {
            String state=volume.getState();
            if(!Environment.MEDIA_MOUNTED.equals(state)&&!Environment.MEDIA_MOUNTED_READ_ONLY.equals(state))continue;
            String id=volume.isPrimary()?"primary":volume.getUuid();
            File root=volume.getDirectory();
            if(id==null||root==null)continue;
            try {
                Volume value=new Volume(id,volume.isPrimary()?"Internal storage":volume.getDescription(context),root.getCanonicalFile());
                if(volume.isPrimary()) {
                    Map<String,Volume> ordered=new LinkedHashMap<>();
                    ordered.put(id,value);ordered.putAll(roots);roots=ordered;
                } else roots.put(id,value);
            } catch(IOException ignored) { }
        }
        return roots;
    }
    static Uri main(Context context){
        for(Volume volume:volumes(context).values())return volume.tree();
        return null;
    }
    static Volume volume(Context context,Uri tree){
        try {
            if(!own(tree)||!DocumentsContract.isTreeUri(tree))return null;
            return volumes(context).get(DocumentsContract.getTreeDocumentId(tree));
        } catch(RuntimeException invalid){return null;}
    }
    static String title(Uri tree) {
        String id=DocumentsContract.getTreeDocumentId(tree);
        return "primary".equals(id)?"Internal storage":"Storage "+id;
    }
    static File document(Context c,Uri uri) {
        try {
            Volume volume=volume(c,uri);
            if(volume==null)return null;
            String id=DocumentsContract.getDocumentId(uri);
            if(!DocumentsContract.buildDocumentUriUsingTree(volume.tree(),id).equals(uri))return null;
            return resolve(volume,id);
        } catch(RuntimeException ignored){return null;}
    }
    private static File resolve(Volume volume,String relative) {
        if(relative.equals("/"))return volume.root;
        if(!SharedPath.visible(relative))return null;
        try {
            File f=new File(volume.root,relative);
            // Refuse symlinks (including links into private folders) and path aliases.
            return f.getCanonicalFile().equals(f)?f:null;
        } catch(IOException|SecurityException gone){return null;}
    }
    static FilesCatalog.Result query(Context c,Uri tree,Uri dir,String search,CancellationSignal signal) {
        Volume volume=volume(c,tree);
        File start=document(c,dir);
        if(volume==null||start==null||!start.isDirectory())throw new IllegalArgumentException("Storage unavailable");
        if(!volume.id.equals(DocumentsContract.getTreeDocumentId(dir)))throw new IllegalArgumentException("Wrong volume");
        String startId=DocumentsContract.getDocumentId(dir);
        String needle=search.toLowerCase(java.util.Locale.ROOT);
        List<FilesCatalog.Entry> result=new ArrayList<>();
        File[] current={null};
        boolean[] partial={false};
        boolean limited=FileWalk.walk(startId,!needle.isEmpty(),5000,500,signal::throwIfCanceled,(id,visit)->{
            File parent=resolve(volume,id);
            if(parent==null)return;
            try(DirectoryStream<Path> children=Files.newDirectoryStream(parent.toPath())){
                for(Path path:children) {
                    signal.throwIfCanceled();
                    File file=path.toFile();
                    String key=id.equals("/")?file.getName():id+"/"+file.getName();
                    if(resolve(volume,key)==null)continue;
                    boolean directory=file.isDirectory();
                    if(!directory&&!file.isFile())continue;
                    current[0]=file;
                    if(!visit.visit(key,file.getName(),directory))break;
                }
            } catch(IOException|java.nio.file.DirectoryIteratorException|SecurityException error) {
                if(id.equals(startId))throw new IllegalStateException("Folder unavailable",error);
                partial[0]=true;
            }
        },(key,name,directory,path)->{
            if(!name.toLowerCase(java.util.Locale.ROOT).contains(needle))return;
            Uri uri=DocumentsContract.buildDocumentUriUsingTree(volume.tree(),key);
            File file=current[0];
            long time=file.lastModified();
            result.add(new FilesCatalog.Entry(uri,name,mime(file),path,directory?-1:file.length(),
                    time>0?time:-1,directory));
        });
        return new FilesCatalog.Result(result,limited||partial[0]);
    }
    static String mime(File file){
        return file.isDirectory()?DIRECTORY:FilesCatalog.concreteMime(file.getName(),null);
    }
    private SharedFiles(){}
}
