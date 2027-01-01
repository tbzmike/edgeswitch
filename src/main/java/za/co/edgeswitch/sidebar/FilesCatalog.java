package za.co.edgeswitch.sidebar;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.webkit.MimeTypeMap;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/** Reads document metadata solely under the tree the user granted through Android's folder picker. */
final class FilesCatalog {
    enum Kind { ALL,FOLDERS,IMAGES,VIDEOS,AUDIO,DOCUMENTS,OTHER }
    enum Order { NAME,SIZE,MODIFIED }
    private static final int MAX_DOCUMENTS=200000, SEARCH_DOCUMENTS=100000, RECENT_DOCUMENTS=5000, MAX_FOLDERS=500;
    interface Progress { void page(List<Entry> entries); }
    /** First small result page promptly, then throttled snapshots on the existing worker. */
    static final class Pages {
        private final Progress progress;
        private long last=System.nanoTime();
        private int lastSize,published;
        Pages(Progress progress){this.progress=progress;}
        void found(List<Entry> rows){
            if(progress==null||published>=12)return;
            long now=System.nanoTime();int size=rows.size();
            if((published==0&&(size>=32||now-last>=200_000_000L))
                    ||(published>0&&size-lastSize>=256&&now-last>=750_000_000L)){
                published++;last=now;lastSize=size;progress.page(new ArrayList<>(rows));
            }
        }
    }
    private static final String GENERIC="application/octet-stream";
    private static final Pattern MIME=Pattern.compile("[-+.a-z0-9]+/[-+.a-z0-9]+");
    private static final String[] COLUMNS={
            Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,Document.COLUMN_LAST_MODIFIED};

    static final class Entry {
        final Uri uri;
        final String name,mime,path;
        final long size,modified;
        final boolean directory;
        final Kind kind;
        Entry(Uri uri,String name,String mime,String path,long size,long modified,boolean directory) {
            this.uri=uri;this.name=name;this.mime=mime;this.path=path;
            this.size=size;this.modified=modified;this.directory=directory;
            this.kind=classify(name,mime,directory);
        }
    }

    static final class Result {
        final List<Entry> entries;
        final boolean limited;
        Result(List<Entry> entries,boolean limited) {
            this.entries=Collections.unmodifiableList(entries);this.limited=limited;
        }
    }

    static Uri root(Uri tree) {
        validateTree(tree);
        return DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
    }

    /** Best effort label, fetched only on a viewer worker. */
    static String label(Context context,Uri directory,CancellationSignal signal) {
        try(Cursor c=context.getContentResolver().query(directory,
                new String[]{Document.COLUMN_DISPLAY_NAME},null,signal)) {
            if(c!=null && c.moveToFirst()) {
                int column=c.getColumnIndex(Document.COLUMN_DISPLAY_NAME);
                if(column>=0) return displayName(c.getString(column));
            }
        }
        return "Selected folder";
    }

    static Result query(Context context,Uri tree,Uri directory,String search,Kind filter,
                        Order order,boolean ascending,CancellationSignal cancellation) {
        return query(context,tree,directory,search,filter,order,ascending,cancellation,null);
    }
    static Result query(Context context,Uri tree,Uri directory,String search,Kind filter,
                        Order order,boolean ascending,CancellationSignal cancellation,Progress progress) {
        return scan(context,tree,directory,search,filter,order,ascending,cancellation,false,progress);
    }

    /** On-demand metadata catalogue for Recents. Includes folders, never opens file bytes. */
    static Result recent(Context context,Uri tree,CancellationSignal cancellation) {
        return scan(context,tree,null,"",Kind.ALL,Order.MODIFIED,false,cancellation,true,null);
    }

    private static Result scan(Context context,Uri tree,Uri directory,String search,Kind filter,
                        Order order,boolean ascending,CancellationSignal cancellation,boolean recent,Progress progress) {
        validateTree(tree);
        String start=DocumentsContract.getTreeDocumentId(tree);
        if(directory!=null) {
            if(!"content".equals(directory.getScheme())||
                    !Objects.equals(tree.getAuthority(),directory.getAuthority())||
                    !DocumentsContract.isTreeUri(directory)||
                    !start.equals(DocumentsContract.getTreeDocumentId(directory)))
                throw new IllegalArgumentException("Directory outside selected tree");
            start=DocumentsContract.getDocumentId(directory);
        }
        final String rootId=start;
        final String needle=fold(search==null?"":search.trim());
        final ArrayList<Entry> rows=new ArrayList<>();
        final ContentResolver resolver=context.getContentResolver();
        final Row[] current={null};
        final boolean[] providerPartial={false};
        final Pages pages=new Pages(progress);
        boolean limited=FileWalk.walk(start,recent||!needle.isEmpty(),recent?RECENT_DOCUMENTS:needle.isEmpty()?MAX_DOCUMENTS:SEARCH_DOCUMENTS,MAX_FOLDERS,
                ()->{if(cancellation!=null)cancellation.throwIfCanceled();},
                (parent,visitor)->{
                    Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent);
                    try(Cursor cursor=resolver.query(children,COLUMNS,null,cancellation)) {
                        if(cursor==null) throw new IllegalStateException("Folder unavailable");
                        int id=cursor.getColumnIndex(Document.COLUMN_DOCUMENT_ID),
                                name=cursor.getColumnIndex(Document.COLUMN_DISPLAY_NAME),
                                mime=cursor.getColumnIndex(Document.COLUMN_MIME_TYPE),
                                size=cursor.getColumnIndex(Document.COLUMN_SIZE),
                                modified=cursor.getColumnIndex(Document.COLUMN_LAST_MODIFIED);
                        if(id<0 || mime<0) throw new IllegalStateException("Incomplete folder data");
                        Bundle extras=cursor.getExtras();
                        if(extras!=null && extras.getBoolean(DocumentsContract.EXTRA_LOADING,false))
                            providerPartial[0]=true;
                        while(cursor.moveToNext()) {
                            if(cancellation!=null)cancellation.throwIfCanceled();
                            String fileId=cursor.getString(id),shown=displayName(name<0?null:cursor.getString(name));
                            String type=cursor.getString(mime);
                            boolean dir=Document.MIME_TYPE_DIR.equals(type);
                            current[0]=new Row(dir?Document.MIME_TYPE_DIR:concreteMime(shown,type),
                                    dir?-1:number(cursor,size,false),number(cursor,modified,true));
                            if(!visitor.visit(fileId,shown,dir)) break;
                        }
                    } catch(android.os.OperationCanceledException canceled){throw canceled;}
                    catch(RuntimeException unavailable){
                        if(!recent||rootId.equals(parent))throw unavailable;
                        providerPartial[0]=true;
                    } finally { current[0]=null; }
                },(id,name,dir,path)->{
                    if(!fold(name).contains(needle)) return;
                    Row data=current[0];
                    Kind kind=classify(name,data.mime,dir);
                    if(filter!=Kind.ALL&&filter!=kind) return;
                    rows.add(new Entry(DocumentsContract.buildDocumentUriUsingTree(tree,id),
                            name,data.mime,path,data.size,data.modified,dir));
                    pages.found(rows);
                });
        rows.sort(comparator(order,ascending));
        if(cancellation!=null)cancellation.throwIfCanceled();
        return new Result(rows,limited||providerPartial[0]);
    }

    private static final class Row {
        final String mime; final long size,modified;
        Row(String mime,long size,long modified){this.mime=mime;this.size=size;this.modified=modified;}
    }

    private static void validateTree(Uri tree) {
        if(tree==null || !"content".equals(tree.getScheme()) || tree.getAuthority()==null ||
                !DocumentsContract.isTreeUri(tree))
            throw new IllegalArgumentException("Use Android’s folder picker");
    }

    private static long number(Cursor c,int index,boolean timestamp) {
        if(index<0||c.isNull(index)) return -1;
        long value=c.getLong(index);
        return (value<0 || timestamp&&value==0)?-1:value;
    }

    private static String displayName(String name) {
        if(name==null||name.isEmpty()) return "Unnamed document";
        return name.length()>512?name.substring(0,511)+"…":name;
    }

    private static String fold(String value) { return value.toLowerCase(Locale.ROOT); }

    static Comparator<Entry> comparator(Order order,boolean ascending) {
        return (a,b)->{
            int c=0;
            if(order!=Order.NAME) {
                long x=order==Order.SIZE?a.size:a.modified, y=order==Order.SIZE?b.size:b.modified;
                // Unknown metadata is always at the end, independent of direction.
                if(x<0 || y<0) c=Boolean.compare(x<0,y<0);
                else c=ascending?Long.compare(x,y):Long.compare(y,x);
            } else c=ascending?a.name.compareToIgnoreCase(b.name):b.name.compareToIgnoreCase(a.name);
            if(c!=0) return c;
            c=a.name.compareToIgnoreCase(b.name);
            if(c!=0) return c;
            c=a.path.compareToIgnoreCase(b.path);
            if(c!=0 || a.uri==null || b.uri==null) return c;
            return a.uri.toString().compareTo(b.uri.toString());
        };
    }

    private static String extension(String name) {
        int dot=name.lastIndexOf('.');
        return dot<0?"":fold(name.substring(dot+1));
    }

    static String concreteMime(String name,String mime) {
        String clean=mime==null?"":fold(mime.trim());
        int semicolon=clean.indexOf(';');
        if(semicolon>=0)clean=clean.substring(0,semicolon).trim();
        boolean concrete=MIME.matcher(clean).matches()&&!GENERIC.equals(clean);
        if(concrete) return clean;
        String ext=extension(name);
        if(ext.equals("md")||ext.equals("markdown")) return "text/markdown";
        if(ext.equals("txt")) return "text/plain";
        String mapped=MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return mapped==null?GENERIC:mapped;
    }

    static Kind classify(String name,String mime,boolean directory) {
        if(directory) return Kind.FOLDERS;
        if(mime.startsWith("image/")) return Kind.IMAGES;
        if(mime.startsWith("video/")) return Kind.VIDEOS;
        if(mime.startsWith("audio/")) return Kind.AUDIO;
        if(mime.startsWith("text/")||mime.equals("application/pdf")
                ||mime.startsWith("application/vnd.openxmlformats-officedocument.")
                ||mime.startsWith("application/vnd.oasis.opendocument.")
                ||mime.equals("application/rtf")||mime.equals("application/msword")
                ||mime.equals("application/vnd.ms-excel")||mime.equals("application/vnd.ms-powerpoint"))
            return Kind.DOCUMENTS;
        switch(extension(name)) {
            case "md": case "markdown": case "txt": case "pdf": case "doc": case "docx":
            case "xls": case "xlsx": case "ppt": case "pptx": case "odt": case "ods": case "odp":
            case "rtf": case "epub": return Kind.DOCUMENTS;
            default: return Kind.OTHER;
        }
    }

    private FilesCatalog() {}
}
