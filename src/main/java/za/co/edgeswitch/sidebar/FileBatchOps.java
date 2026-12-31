package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.OperationCanceledException;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Explicit user-initiated file operations. All disk/provider work runs on a panel worker.
 * The public content provider remains read-only, and never accepts mutation requests. */
final class FileBatchOps {
    static final int MAX_SHARE=32, MAX_WORK=10000, MAX_DEPTH=64;
    private static final String[] META={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_SIZE,Document.COLUMN_LAST_MODIFIED,Document.COLUMN_FLAGS};
    private FileBatchOps(){}
    static final class Item {
        final FileFavorites.Favorite document;
        final FilesCatalog.Entry entry;
        final int flags;
        Item(FileFavorites.Favorite document,FilesCatalog.Entry entry,int flags){this.document=document;this.entry=entry;this.flags=flags;}
    }
    static Item live(Context c,FileFavorites.Favorite selected,CancellationSignal signal)throws IOException {
        signal.throwIfCanceled();
        FilesCatalog.Entry entry=FileFavorites.resolve(c,selected.tree,selected,signal);
        if(entry==null)throw new IOException("Unavailable: "+selected.name);
        int flags=0;
        if(!SharedFiles.own(selected.tree))try(Cursor r=c.getContentResolver().query(selected.uri,new String[]{Document.COLUMN_FLAGS},null,signal)){
            if(r!=null&&r.moveToFirst()&&!r.isNull(0))flags=r.getInt(0);
        }
        if(!entry.name.equals(selected.name))throw new IOException("Name changed; refresh and select again: "+selected.name);
        return new Item(selected,entry,flags);
    }
    private static void check(CancellationSignal signal){signal.throwIfCanceled();if(Thread.currentThread().isInterrupted())throw new OperationCanceledException();}
    private static IOException unavailable(Exception e){return e instanceof IOException?(IOException)e:new IOException("Storage or provider denied the operation",e);}
    static boolean validName(String name){return FileBatchPolicy.validName(name);}
    private static String requireName(String name)throws IOException {if(!validName(name))throw new IOException("Unsafe or invalid file name");return name;}
    private static boolean sameTree(Uri tree,Uri uri){
        try{return tree!=null&&uri!=null&&Objects.equals(tree.getAuthority(),uri.getAuthority())&&DocumentsContract.isTreeUri(uri)&&DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getDocumentId(uri)).equals(uri);}
        catch(RuntimeException malformed){return false;}
    }
    /** One allowed shared-volume snapshot per explicit operation, rechecked periodically
     * during walks instead of performing StorageManager Binder queries for every descendant. */
    private static final class LocalRoot {
        final Context context;final Uri tree;final SharedFiles.Volume volume;int sinceCheck;
        LocalRoot(Context context,Uri tree)throws IOException{
            this.context=context;this.tree=tree;volume=SharedFiles.volume(context,tree);
            if(volume==null)throw new IOException("Shared storage unavailable");
        }
        void mounted()throws IOException{
            SharedFiles.Volume current=SharedFiles.volume(context,tree);
            if(current==null||volume.readOnly!=current.readOnly||!volume.root.equals(current.root))throw new IOException("Storage authorization or mount changed");sinceCheck=0;
        }
        File file(Uri uri,boolean mutation)throws IOException{
            if((++sinceCheck&127)==0)mounted();
            if(!sameTree(tree,uri))throw new IOException("Outside the allowed storage");
            File f=SharedFiles.document(volume,uri);if(f==null)throw new IOException("Shared path unavailable");
            String id=DocumentsContract.getDocumentId(uri);
            // Never mutate roots or Android's container directories, even if listed.
            if(mutation&&!FileBatchPolicy.writableId(id,false))throw new IOException("Protected storage location");
            return f;
        }
        Uri uri(File path)throws IOException{
            String id=FileBatchPolicy.relative(volume.root.toPath(),path.toPath());if(id==null)throw new IOException("Outside the allowed storage");
            Uri uri=DocumentsContract.buildDocumentUriUsingTree(tree,id);File live=file(uri,false);
            if(!live.equals(path))throw new IOException("Storage path changed");return uri;
        }
        void path(File path,boolean mutation)throws IOException{file(uri(path),mutation);}
        void requireWritable()throws IOException{if(volume.readOnly)throw new IOException("Storage mounted read-only");}
        File writableDir(Uri dir)throws IOException{
            requireWritable();
            File f=file(dir,false);String id=DocumentsContract.getDocumentId(dir);
            if(!FileBatchPolicy.writableId(id,true)||!f.isDirectory()||!f.canWrite())throw new IOException("Folder is not writable");return f;
        }
        File child(File parent,String name)throws IOException{requireName(name);File f=new File(parent,name);uri(f);return f;}
    }
    static Intent share(Context c,List<FileFavorites.Favorite> selected,CancellationSignal signal)throws IOException {
        if(selected.isEmpty()||selected.size()>MAX_SHARE)throw new IOException("Select up to "+MAX_SHARE+" files, or archive the selection first");
        ArrayList<Uri> streams=new ArrayList<>();String type=null;
        for(FileFavorites.Favorite item:selected){
            Item live=live(c,item,signal);if(live.entry.directory)throw new IOException("Archive folders before sharing them");
            FilesOpener.File file=FilesOpener.inspect(c,item.uri,live.entry.name,live.entry.mime);
            if(file==null)throw new IOException("Unreadable file: "+item.name);
            type=FileBatchPolicy.commonMime(type,file.mime);
            streams.add(file.uri);
        }
        return new ShareRouting.Payload(streams.size()==1?Intent.ACTION_SEND:Intent.ACTION_SEND_MULTIPLE,
                type==null?"*/*":type,null,null,streams).intent();
    }
    static void delete(Context c,FileFavorites.Favorite selected,CancellationSignal signal)throws IOException {
        Item live=live(c,selected,signal);
        if(SharedFiles.own(selected.tree)){
            LocalRoot root=new LocalRoot(c,selected.tree);root.requireWritable();File f=root.file(selected.uri,true);
            List<File> plan=localPlan(root,f,signal);root.mounted();
            // Refuse a protected/symlink/special descendant before deleting anything.
            for(int i=plan.size()-1;i>=0;i--){check(signal);File p=plan.get(i);root.path(p,true);Files.delete(p.toPath());}
        }else{
            if(!FilesFolders.writable(c,selected.tree)||!sameTree(selected.tree,selected.uri)
                    ||DocumentsContract.getTreeDocumentId(selected.tree).equals(DocumentsContract.getDocumentId(selected.uri))
                    ||(live.flags&Document.FLAG_SUPPORTS_DELETE)==0)throw new IOException("This document provider has not authorized deletion");
            check(signal);
            if(!DocumentsContract.deleteDocument(c.getContentResolver(),selected.uri))throw new IOException("Provider did not delete the document");
        }
    }
    static Uri rename(Context c,FileFavorites.Favorite selected,String name,CancellationSignal signal)throws IOException {
        requireName(name);Item live=live(c,selected,signal);
        if(name.equals(live.entry.name))return selected.uri;
        if(SharedFiles.own(selected.tree)){
            LocalRoot root=new LocalRoot(c,selected.tree);root.requireWritable();File from=root.file(selected.uri,true),parent=from.getParentFile();
            File to=root.child(parent,name);if(Files.exists(to.toPath(),LinkOption.NOFOLLOW_LINKS))throw new IOException("A file or folder already has that name");
            root.path(to,true);check(signal);root.mounted();Files.move(from.toPath(),to.toPath());
            return root.uri(to);
        }
        if(!FilesFolders.writable(c,selected.tree)||!sameTree(selected.tree,selected.uri)
                ||DocumentsContract.getTreeDocumentId(selected.tree).equals(DocumentsContract.getDocumentId(selected.uri))
                ||(live.flags&Document.FLAG_SUPPORTS_RENAME)==0)throw new IOException("This document provider has not authorized renaming");
        check(signal);Uri result=DocumentsContract.renameDocument(c.getContentResolver(),selected.uri,name);
        if(result==null||!sameTree(selected.tree,result))throw new IOException("Provider did not return the renamed document");
        return result;
    }
    private static List<File> localPlan(LocalRoot root,File start,CancellationSignal signal)throws IOException {
        ArrayList<File> plan=new ArrayList<>();
        // No following symlinks. Every path is revalidated against the exact allowed shared volume.
        Files.walkFileTree(start.toPath(),EnumSet.noneOf(FileVisitOption.class),MAX_DEPTH,new SimpleFileVisitor<Path>(){
            private FileVisitResult add(Path path,BasicFileAttributes attrs)throws IOException {
                check(signal);if(plan.size()>=MAX_WORK||attrs.isSymbolicLink()||(!attrs.isDirectory()&&!attrs.isRegularFile()))throw new IOException("Unsafe or oversized folder tree");
                File f=path.toFile();root.path(f,true);plan.add(f);return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult preVisitDirectory(Path dir,BasicFileAttributes attrs)throws IOException{return add(dir,attrs);}
            @Override public FileVisitResult visitFile(Path file,BasicFileAttributes attrs)throws IOException{if(attrs.isDirectory())throw new IOException("Folder tree is too deep");return add(file,attrs);}
        });
        return plan;
    }
    interface Progress {void update(int documents,long bytes);}
    private static final class ProgressCounter {
        final Progress listener;int documents;long bytes,last;
        ProgressCounter(Progress listener){this.listener=listener;}
        void update(int additionalBytes){
            bytes+=additionalBytes;long now=System.nanoTime();
            if(listener!=null&&(last==0||now-last>350_000_000L)){last=now;listener.update(documents,bytes);}
        }
    }
    private static void stream(InputStream in,OutputStream out,CancellationSignal signal)throws IOException{stream(in,out,signal,null);}
    private static void stream(InputStream in,OutputStream out,CancellationSignal signal,ProgressCounter progress)throws IOException{
        if(in==null||out==null)throw new IOException("Storage stream unavailable");byte[] buf=new byte[64*1024];int n;
        while((n=in.read(buf))!=-1){check(signal);out.write(buf,0,n);if(progress!=null)progress.update(n);}check(signal);
    }
    static Uri transfer(Context c,FileFavorites.Favorite selected,Uri destTree,Uri destDir,boolean move,CancellationSignal signal)throws IOException {
        Item live=live(c,selected,signal);
        if(!SharedFiles.own(destTree)||!SharedFiles.own(selected.tree))throw new IOException("Copy and move currently require shared storage; use Archive for picked folders");
        LocalRoot sources=new LocalRoot(c,selected.tree),destinations=selected.tree.equals(destTree)?sources:new LocalRoot(c,destTree);
        File source=sources.file(selected.uri,true),dest=destinations.writableDir(destDir),target=destinations.child(dest,live.entry.name);
        if(dest.toPath().startsWith(source.toPath()))throw new IOException("Cannot put a folder inside itself");
        destinations.path(target,true);
        if(Files.exists(target.toPath(),LinkOption.NOFOLLOW_LINKS))throw new IOException("A file or folder with that name already exists in the destination");
        if(move){
            sources.requireWritable();
            if(!selected.tree.equals(destTree))throw new IOException("Move requires the same storage volume; copy instead");
            localPlan(sources,source,signal);check(signal);sources.mounted();Files.move(source.toPath(),target.toPath());
            return destinations.uri(target);
        }
        List<File> plan=localPlan(sources,source,signal);sources.mounted();if(destinations!=sources)destinations.mounted();List<File> created=new ArrayList<>();
        try {
            for(File f:plan){
                check(signal);sources.path(f,true);
                Path relative=source.toPath().relativize(f.toPath());File out=relative.toString().isEmpty()?target:new File(target,relative.toString());
                destinations.path(out,true);
                if(Files.isDirectory(f.toPath(),LinkOption.NOFOLLOW_LINKS)){Files.createDirectory(out.toPath());created.add(out);}
                else{
                    try(OutputStream to=Files.newOutputStream(out.toPath(),StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS)){
                        created.add(out);try(InputStream from=Files.newInputStream(f.toPath(),LinkOption.NOFOLLOW_LINKS)){stream(from,to,signal);}
                    }
                }
            }
            return destinations.uri(target);
        }catch(Exception e){
            boolean removed=true;
            for(int i=created.size()-1;i>=0;i--)try{File f=created.get(i);destinations.path(f,true);Files.deleteIfExists(f.toPath());}catch(Exception cleanup){removed=false;}
            if(!removed)throw new IOException("Copy incomplete; some new destination files could not be removed",e);
            if(e instanceof OperationCanceledException)throw (OperationCanceledException)e;
            throw unavailable(e);
        }
    }
    private static String zipName(String suggested,Set<String> used)throws IOException {
        requireName(suggested);String chosen=suggested;int number=1;
        while(!used.add(chosen)){
            chosen=suggested+" ("+(++number)+")";
            if(!validName(chosen)||number>MAX_WORK)throw new IOException("Duplicate archive entry names");
        }
        return chosen;
    }
    static String archive(Context c,List<FileFavorites.Favorite> selected,Uri destTree,Uri destDir,String name,CancellationSignal signal,Progress progress)throws IOException {
        requireName(name);if(!name.toLowerCase(Locale.ROOT).endsWith(".zip"))throw new IOException("Archive name must end in .zip");
        File dir=null,target=null,temp=null;Uri created=null;LocalRoot destination=null;
        if(SharedFiles.own(destTree)){
            destination=new LocalRoot(c,destTree);dir=destination.writableDir(destDir);target=destination.child(dir,name);
            destination.path(target,true);
            if(Files.exists(target.toPath(),LinkOption.NOFOLLOW_LINKS))throw new IOException("A file with that name already exists");
            // Avoid scanning our own temporary ZIP or recursively copying the output.
            for(FileFavorites.Favorite entry:selected)if(entry.directory&&SharedFiles.own(entry.tree)){
                File root=new LocalRoot(c,entry.tree).file(entry.uri,false);if(dir.toPath().startsWith(root.toPath()))throw new IOException("Choose a destination outside the selected folder");
            }
            temp=Files.createTempFile(dir.toPath(),".edgeswitch-",".part").toFile();
        }else{
            if(!sameTree(destTree,destDir)||!FilesFolders.writable(c,destTree))throw new IOException("Choose a writable destination folder");
            ensureCreate(c,destDir,name,signal);
            // Stage ZIP locally first; never expose a partially generated archive in a picked folder.
            temp=File.createTempFile("edgeswitch-archive-",".part",c.getCacheDir());
        }
        try {
            ProgressCounter count=new ProgressCounter(progress);Set<String> used=new HashSet<>();Set<Uri> seen=new HashSet<>();
            try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(temp.toPath(),StandardOpenOption.WRITE,StandardOpenOption.TRUNCATE_EXISTING,LinkOption.NOFOLLOW_LINKS)))){
                for(FileFavorites.Favorite chosen:selected){
                    Item live=live(c,chosen,signal);
                    LocalRoot root=SharedFiles.own(chosen.tree)?new LocalRoot(c,chosen.tree):null;
                    archiveEntry(c,chosen.tree,root,live.entry,zipName(live.entry.name,used),zip,seen,count,0,signal);
                }
            }
            check(signal);
            if(target!=null){
                destination.mounted();destination.path(target,true);Files.move(temp.toPath(),target.toPath());return target.getName();
            }
            Set<Uri> previous=ensureCreate(c,destDir,name,signal);
            Uri fresh=DocumentsContract.createDocument(c.getContentResolver(),destDir,"application/zip",name);
            if(fresh==null||!sameTree(destTree,fresh)||previous.contains(fresh))throw new IOException("Provider did not create a distinct new archive");
            created=fresh;
            try(InputStream in=new FileInputStream(temp);OutputStream out=c.getContentResolver().openOutputStream(created,"w")){stream(in,out,signal);}
            return FilesCatalog.label(c,created,signal);
        }catch(Exception e){
            if(created!=null&&sameTree(destTree,created))try{if(!DocumentsContract.deleteDocument(c.getContentResolver(),created))throw new IOException("Provider did not remove partial archive");}catch(Exception cleanup){throw new IOException("Archive incomplete; provider could not remove the partial file",e);}
            if(e instanceof OperationCanceledException)throw (OperationCanceledException)e;throw unavailable(e);
        }finally{
            if(temp!=null)try{Files.deleteIfExists(temp.toPath());}catch(IOException cleanup){throw new IOException("Temporary ZIP could not be removed; refresh and check storage",cleanup);}
        }
    }
    private static Set<Uri> ensureCreate(Context c,Uri dir,String name,CancellationSignal signal)throws IOException {
        try(Cursor r=c.getContentResolver().query(dir,new String[]{Document.COLUMN_MIME_TYPE,Document.COLUMN_FLAGS},null,signal)){
            if(r==null||!r.moveToFirst()||!Document.MIME_TYPE_DIR.equals(r.getString(0))||(r.getInt(1)&Document.FLAG_DIR_SUPPORTS_CREATE)==0)throw new IOException("Destination provider does not allow creating files");
        }
        Uri tree=DocumentsContract.buildTreeDocumentUri(dir.getAuthority(),DocumentsContract.getTreeDocumentId(dir));
        Set<Uri> previous=new HashSet<>();
        for(FilesCatalog.Entry child:children(c,tree,null,dir,signal)){
            if(name.equals(child.name))throw new IOException("A file with that name already exists");previous.add(child.uri);
        }
        return previous;
    }
    private static void archiveEntry(Context c,Uri tree,LocalRoot root,FilesCatalog.Entry entry,String path,ZipOutputStream zip,Set<Uri> seen,ProgressCounter count,int depth,CancellationSignal signal)throws IOException {
        check(signal);if(++count.documents>MAX_WORK||depth>MAX_DEPTH||!sameTree(tree,entry.uri)||!seen.add(entry.uri))throw new IOException("Archive contains duplicate, unsafe or oversized folder trees; select a parent or children, not both");
        count.update(0);
        if(entry.directory){
            zip.putNextEntry(new ZipEntry(path+"/"));zip.closeEntry();Set<String> used=new HashSet<>();
            for(FilesCatalog.Entry child:children(c,tree,root,entry.uri,signal))archiveEntry(c,tree,root,child,path+"/"+zipName(child.name,used),zip,seen,count,depth+1,signal);
        }else{
            ZipEntry z=new ZipEntry(path);if(entry.modified>0)z.setTime(entry.modified);zip.putNextEntry(z);
            if(root!=null){try(InputStream in=Files.newInputStream(root.file(entry.uri,false).toPath(),LinkOption.NOFOLLOW_LINKS)){stream(in,zip,signal,count);}}
            else try(android.content.res.AssetFileDescriptor afd=c.getContentResolver().openAssetFileDescriptor(entry.uri,"r",signal)){
                if(afd==null)throw new IOException("Provider did not supply a readable file");
                try(InputStream in=afd.createInputStream()){stream(in,zip,signal,count);}
            }
            zip.closeEntry();
        }
    }
    private static List<FilesCatalog.Entry> children(Context c,Uri tree,LocalRoot root,Uri dir,CancellationSignal signal)throws IOException {
        if(!sameTree(tree,dir))throw new IOException("Folder outside selected storage");
        List<FilesCatalog.Entry> list=new ArrayList<>();
        if(root!=null){
            File path=root.file(dir,false);
            if(DocumentsContract.getDocumentId(dir).equalsIgnoreCase("Android"))throw new IOException("Cannot archive Android's system container");
            try(DirectoryStream<Path> children=Files.newDirectoryStream(path.toPath())){
                for(Path child:children){check(signal);if(list.size()>=MAX_WORK)throw new IOException("Too many documents");
                    Uri uri=root.uri(child.toFile());BasicFileAttributes a=Files.readAttributes(child,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
                    if(!a.isDirectory()&&!a.isRegularFile())throw new IOException("Unsafe local file type");
                    String name=child.getFileName().toString();list.add(new FilesCatalog.Entry(uri,name,a.isDirectory()?Document.MIME_TYPE_DIR:SharedFiles.mime(child.toFile()),"",a.size(),a.lastModifiedTime().toMillis(),a.isDirectory()));
                }
            }
        }else{
            if(!FilesFolders.allowed(c,tree))throw new IOException("Folder access expired");
            Uri query=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getDocumentId(dir));
            try(Cursor r=c.getContentResolver().query(query,META,null,signal)){
                if(r==null||r.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING,false))throw new IOException("Folder contents not completely available");
                int id=r.getColumnIndexOrThrow(Document.COLUMN_DOCUMENT_ID),name=r.getColumnIndexOrThrow(Document.COLUMN_DISPLAY_NAME),mime=r.getColumnIndexOrThrow(Document.COLUMN_MIME_TYPE),size=r.getColumnIndex(Document.COLUMN_SIZE),modified=r.getColumnIndex(Document.COLUMN_LAST_MODIFIED);
                while(r.moveToNext()){
                    check(signal);if(list.size()>=MAX_WORK)throw new IOException("Too many documents");
                    String label=r.getString(name),type=r.getString(mime);if(label==null||type==null)throw new IOException("Provider omitted metadata");
                    Uri u=DocumentsContract.buildDocumentUriUsingTree(tree,r.getString(id));boolean folder=Document.MIME_TYPE_DIR.equals(type);
                    list.add(new FilesCatalog.Entry(u,label,type,"",size<0||r.isNull(size)?-1:r.getLong(size),modified<0||r.isNull(modified)?-1:r.getLong(modified),folder));
                }
            }
        }
        return list;
    }
}
