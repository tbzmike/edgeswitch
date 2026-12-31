package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;
import android.provider.MediaStore;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.DirectoryStream;
import java.nio.file.Path;
import java.nio.file.LinkOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;

/** On-demand, bounded, read-only access to Android shared storage volumes. */
final class SharedFiles {
    static final String AUTHORITY="za.co.edgeswitch.sidebar.sharedfiles";
    static final String DIRECTORY=DocumentsContract.Document.MIME_TYPE_DIR;
    static final class Volume {
        final String id,title;
        final File root;
        final boolean readOnly;
        Volume(String id,String title,File root,boolean readOnly){this.id=id;this.title=title;this.root=root;this.readOnly=readOnly;}
        Uri tree(){return DocumentsContract.buildTreeDocumentUri(AUTHORITY,id);}
    }
    static boolean permitted(){return Build.VERSION.SDK_INT>=30&&Environment.isExternalStorageManager();}
    static boolean own(Uri uri){return uri!=null&&"content".equals(uri.getScheme())&&AUTHORITY.equals(uri.getAuthority());}
    /** Describes Android-reported storage independently of file permission. Only
     * mounted, readable, platform-provided canonical paths become direct roots. */
    static final class Location {
        final String id,title,state;
        final boolean removable;
        final Volume direct;
        final StorageVolume platform;
        Location(String id,String title,String state,boolean removable,Volume direct,StorageVolume platform){
            this.id=id;this.title=title;this.state=state;this.removable=removable;this.direct=direct;this.platform=platform;
        }
        boolean mounted(){return Environment.MEDIA_MOUNTED.equals(state)||Environment.MEDIA_MOUNTED_READ_ONLY.equals(state);}
        boolean readOnly(){return Environment.MEDIA_MOUNTED_READ_ONLY.equals(state);}
    }
    static List<Location> locations(Context context) {return locations(context,null);}
    private static List<Location> locations(Context context,String only) {
        List<Location> result=new ArrayList<>();
        StorageManager manager=context.getSystemService(StorageManager.class);
        if(manager==null)return result;
        try {
            for(StorageVolume volume:manager.getStorageVolumes()) {
                String state=volume.getState();
                String id=volume.isPrimary()?"primary":volume.getUuid();
                if(only!=null&&!only.equals(id))continue;
                String description=volume.getDescription(context);
                String title=volume.isPrimary()?"Internal storage":(description==null||description.trim().isEmpty()?"Removable storage":description);
                if(volume.isRemovable()&&!title.toLowerCase(Locale.ROOT).contains("sd")&&!title.toLowerCase(Locale.ROOT).contains("usb"))
                    title+=" · Removable storage";
                Volume direct=null;
                if(permitted()&&(Environment.MEDIA_MOUNTED.equals(state)||Environment.MEDIA_MOUNTED_READ_ONLY.equals(state))) {
                    File path=volume.getDirectory();
                    if(id!=null&&path!=null)try {
                        File root=path.getCanonicalFile();
                        if(root.isDirectory()&&root.canRead())direct=new Volume(id,title,root,Environment.MEDIA_MOUNTED_READ_ONLY.equals(state));
                    }catch(IOException|SecurityException unavailable){}
                }
                Location item=new Location(id,title,state,volume.isRemovable(),direct,volume);
                if(volume.isPrimary())result.add(0,item);else result.add(item);
            }
        }catch(RuntimeException unavailable){/* Storage service temporarily unavailable. */}
        return result;
    }
    static Map<String,Volume> volumes(Context context) {
        Map<String,Volume> roots=new LinkedHashMap<>();
        if(!permitted())return roots;
        for(Location location:locations(context))if(location.direct!=null)roots.put(location.id,location.direct);
        return roots;
    }
    static String title(Context context,Uri tree){
        try {
            String id=DocumentsContract.getTreeDocumentId(tree);
            for(Location loc:locations(context,id))if(id.equals(loc.id))return loc.title;
        }catch(RuntimeException unavailable){}
        return title(tree);
    }
    static Uri main(Context context){
        Volume primary=volumes(context).get("primary");
        if(primary!=null)return primary.tree();
        return null;
    }
    static Volume volume(Context context,Uri tree){
        try {
            if(!own(tree)||!DocumentsContract.isTreeUri(tree))return null;
            if(!permitted())return null;
            for(Location location:locations(context,DocumentsContract.getTreeDocumentId(tree)))if(location.direct!=null)return location.direct;
            return null;
        } catch(RuntimeException invalid){return null;}
    }
    static String title(Uri tree) {
        String id=DocumentsContract.getTreeDocumentId(tree);
        return "primary".equals(id)?"Internal storage":"Storage "+id;
    }
    static File document(Context c,Uri uri) {return document(volume(c,uri),uri);}
    /** Reuse a mounted volume only within an explicitly scoped worker operation. The URI and
     * canonical path checks are exactly the same as the context entry point. */
    static File document(Volume volume,Uri uri) {
        try {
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
        return query(c,tree,dir,search,signal,null);
    }
    static FilesCatalog.Result query(Context c,Uri tree,Uri dir,String search,CancellationSignal signal,FilesCatalog.Progress progress){
        return scan(c,tree,dir,search,signal,false,progress);
    }
    /** Latest accessible entries: bounded filesystem walk plus MediaStore's indexed file candidates. */
    static FilesCatalog.Result recent(Context c,Uri tree,CancellationSignal signal){
        Volume volume=volume(c,tree);
        if(volume==null)throw new IllegalStateException("Storage unavailable");
        FilesCatalog.Result walked=scan(c,tree,DocumentsContract.buildDocumentUriUsingTree(tree,"/"),"",signal,true,null);
        Map<Uri,FilesCatalog.Entry> entries=new LinkedHashMap<>();
        for(FilesCatalog.Entry entry:walked.entries)entries.put(entry.uri,entry);
        addIndexed(c,volume,entries,signal);
        return new FilesCatalog.Result(new ArrayList<>(entries.values()),walked.limited);
    }
    private static FilesCatalog.Result scan(Context c,Uri tree,Uri dir,String search,CancellationSignal signal,boolean recent,FilesCatalog.Progress progress){
        Volume volume=volume(c,tree);
        File start=document(c,dir);
        if(volume==null||start==null||!start.isDirectory())throw new IllegalArgumentException("Storage unavailable");
        if(!volume.id.equals(DocumentsContract.getTreeDocumentId(dir)))throw new IllegalArgumentException("Wrong volume");
        String startId=DocumentsContract.getDocumentId(dir);
        String needle=search.toLowerCase(java.util.Locale.ROOT);
        List<FilesCatalog.Entry> result=new ArrayList<>();
        BasicFileAttributes[] current={null};
        FilesCatalog.Pages pages=new FilesCatalog.Pages(progress);
        boolean[] partial={false};
        boolean limited=FileWalk.walk(startId,recent||!needle.isEmpty(),recent?5000:needle.isEmpty()?200000:100000,500,signal::throwIfCanceled,(id,visit)->{
            File parent=resolve(volume,id);
            if(parent==null)return;
            try(DirectoryStream<Path> children=Files.newDirectoryStream(parent.toPath())){
                // For a latest-items walk, queue common public locations first.
                // The existing shared-path boundary and overall traversal caps still apply.
                if(recent&&id.equals("/"))for(String key:new String[]{"Download","Downloads","Documents","DCIM","Pictures","Movies","Music","Recordings"}){
                    File candidate=resolve(volume,key);
                    if(candidate==null)continue;
                    signal.throwIfCanceled();
                    BasicFileAttributes attrs=attributes(candidate.toPath());
                    if(attrs==null||!attrs.isDirectory())continue;
                    current[0]=attrs;if(!visit.visit(key,candidate.getName(),true))return;
                }
                for(Path path:children) {
                    signal.throwIfCanceled();
                    File file=path.toFile();
                    String key=id.equals("/")?file.getName():id+"/"+file.getName();
                    // Retain the existing canonical-path boundary for every
                    // entry. A single no-follow metadata read then replaces
                    // repeated directory/file/size/timestamp stat calls.
                    File canonical=resolve(volume,key);if(canonical==null)continue;
                    BasicFileAttributes attrs=attributes(canonical.toPath());
                    if(attrs==null||attrs.isSymbolicLink())continue;
                    boolean directory=attrs.isDirectory();
                    if(!directory&&!attrs.isRegularFile())continue;
                    current[0]=attrs;
                    if(!visit.visit(key,file.getName(),directory))break;
                }
            } catch(IOException|java.nio.file.DirectoryIteratorException|SecurityException error) {
                if(id.equals(startId))throw new IllegalStateException("Folder unavailable",error);
                partial[0]=true;
            }
        },(key,name,directory,path)->{
            if(!name.toLowerCase(java.util.Locale.ROOT).contains(needle))return;
            Uri uri=DocumentsContract.buildDocumentUriUsingTree(volume.tree(),key);
            BasicFileAttributes attrs=current[0];
            long time=attrs.lastModifiedTime().toMillis();
            if(recent)time=Math.max(time,attrs.creationTime().toMillis());
            result.add(new FilesCatalog.Entry(uri,name,directory?DIRECTORY:FilesCatalog.concreteMime(name,null),path,directory?-1:attrs.size(),
                    time>0?time:-1,directory));
            pages.found(result);
        });
        return new FilesCatalog.Result(result,limited||partial[0]);
    }
    private static BasicFileAttributes attributes(Path path){
        try{return Files.readAttributes(path,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);}
        catch(IOException|RuntimeException unavailable){return null;}
    }
    private static long freshness(File file){
        long timestamp=file.lastModified();
        try {
            BasicFileAttributes attrs=Files.readAttributes(file.toPath(),BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
            timestamp=Math.max(timestamp,attrs.creationTime().toMillis());
        }catch(IOException|RuntimeException unavailable){/* Filesystem may not expose creation time. */}
        return timestamp>0?timestamp:-1;
    }

    /** MediaStore improves discovery when the bounded walk has not reached a new media/download file.
     *  Its index never grants file access: only exact canonical, readable shared-volume paths survive. */
    private static void addIndexed(Context c,Volume volume,Map<Uri,FilesCatalog.Entry> entries,CancellationSignal signal){
        if(!permitted())return;
        String name="primary".equals(volume.id)?MediaStore.VOLUME_EXTERNAL_PRIMARY:volume.id.toLowerCase(Locale.ROOT);
        String[] columns={MediaStore.MediaColumns.RELATIVE_PATH,MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DATE_MODIFIED,MediaStore.MediaColumns.DATE_ADDED};
        for(String order:new String[]{MediaStore.MediaColumns.DATE_MODIFIED,MediaStore.MediaColumns.DATE_ADDED})
        try(Cursor cursor=c.getContentResolver().query(MediaStore.Files.getContentUri(name),columns,null,null,
                order+" DESC",signal)){
            if(cursor==null)return;
            int count=0;
            while(count++<500&&cursor.moveToNext()){
                signal.throwIfCanceled();
                String relative=cursor.getString(0),label=cursor.getString(1);
                if(label==null||label.isEmpty()||label.contains("/")||label.indexOf(0)>=0)continue;
                String path=relative==null?"":relative;
                if(!path.isEmpty()&&!path.endsWith("/"))path+="/";
                String key=path+label;
                File file=resolve(volume,key);
                if(file==null||!file.isFile()||!file.canRead())continue;
                Uri uri=DocumentsContract.buildDocumentUriUsingTree(volume.tree(),key);
                long time=freshness(file);
                long modified=cursor.getLong(2),added=cursor.getLong(3);
                if(modified>0&&modified<Long.MAX_VALUE/1000)time=Math.max(time,modified*1000);
                if(added>0&&added<Long.MAX_VALUE/1000)time=Math.max(time,added*1000);
                FilesCatalog.Entry before=entries.get(uri);
                if(before==null||time>before.modified)entries.put(uri,new FilesCatalog.Entry(uri,file.getName(),mime(file),
                        path.endsWith("/")?path.substring(0,path.length()-1):path,file.length(),time,false));
            }
        }catch(android.os.OperationCanceledException canceled){throw canceled;}
        catch(RuntimeException unavailable){/* Index unavailable: direct metadata walk remains. */}
    }
    static String mime(File file){
        return file.isDirectory()?DIRECTORY:FilesCatalog.concreteMime(file.getName(),null);
    }
    private SharedFiles(){}
}
