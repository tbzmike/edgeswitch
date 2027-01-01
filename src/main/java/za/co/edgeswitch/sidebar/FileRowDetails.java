package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.util.LruCache;
import android.util.Size;
import java.io.File;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Visible-row details only. No index, background traversal or permission expansion. */
final class FileRowDetails {
    static final class Result {
        final Bitmap icon;
        final String count;
        Result(Bitmap icon,String count){this.icon=icon;this.count=count;}
    }
    private final Context context;
    private final LruCache<String,Result> cache=new LruCache<String,Result>(2*1024*1024){
        @Override protected int sizeOf(String key,Result value){
            return value.icon==null?128:Math.max(128,value.icon.getAllocationByteCount());
        }
    };
    FileRowDetails(Context c){context=c.getApplicationContext();}
    synchronized Result cached(String key){return cache.get(key);}
    synchronized void discard(){cache.evictAll();}
    static boolean wants(FilesCatalog.Entry e){
        return e.directory||e.kind==FilesCatalog.Kind.IMAGES||"application/pdf".equals(e.mime)
                ||e.name.toLowerCase(java.util.Locale.ROOT).endsWith(".apk");
    }
    static String key(FilesCatalog.Entry e){return e.uri+":"+e.modified+":"+e.size;}
    Result load(Uri tree,FilesCatalog.Entry e,CancellationSignal cancel){
        String key=key(e);Result existing=cached(key);if(existing!=null)return existing;
        cancel.throwIfCanceled();
        if(!FilesFolders.allowed(context,tree))return new Result(null,null);
        Bitmap bitmap=null;String count=null;
        try{
            if(e.directory)count=folderCount(tree,e.uri,cancel);
            else if(e.kind==FilesCatalog.Kind.IMAGES)bitmap=image(e,cancel);
            else if("application/pdf".equals(e.mime))bitmap=pdf(e,cancel);
            else if(e.name.toLowerCase(java.util.Locale.ROOT).endsWith(".apk"))bitmap=apk(e,cancel);
        }catch(android.os.OperationCanceledException canceled){throw canceled;}
        catch(Exception unavailable){/* A generic file icon remains. */}
        if(cancel.isCanceled()&&bitmap!=null)bitmap.recycle();
        cancel.throwIfCanceled();
        Result value=new Result(bitmap,count);
        synchronized(this){cache.put(key,value);}
        return value;
    }
    private String folderCount(Uri tree,Uri uri,CancellationSignal cancel)throws Exception{
        final int limit=5000;
        int count=0;
        if(SharedFiles.own(tree)){
            File folder=SharedFiles.document(context,uri);
            if(folder==null||!folder.isDirectory())return null;
            String id=DocumentsContract.getDocumentId(uri);
            try(DirectoryStream<Path> children=Files.newDirectoryStream(folder.toPath())){
                for(Path child:children){
                    cancel.throwIfCanceled();
                    String key=id.equals("/")?child.getFileName().toString():id+"/"+child.getFileName();
                    if(!SharedPath.visible(key)||Files.isSymbolicLink(child))continue;
                    if(++count>=limit)return limit+"+ items";
                }
            }
        }else{
            Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getDocumentId(uri));
            try(android.database.Cursor cursor=context.getContentResolver().query(children,
                    new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID},null,cancel)){
                if(cursor==null)return null;
                while(cursor.moveToNext()){
                    cancel.throwIfCanceled();
                    if(++count>=limit)return limit+"+ items";
                }
            }
        }
        return count+(count==1?" item":" items");
    }
    private Bitmap image(FilesCatalog.Entry e,CancellationSignal cancel)throws Exception{
        if(Build.VERSION.SDK_INT>=29)try{return context.getContentResolver().loadThumbnail(e.uri,new Size(96,96),cancel);}
        catch(android.os.OperationCanceledException canceled){throw canceled;}
        catch(Exception unavailable){/* Some SAF providers don't advertise thumbnails. */}
        // Only decode a modest known-size source as a fallback. A full-size
        // image is never decoded for a row; cap both output dimensions.
        if(e.size<0||e.size>8*1024*1024)return null;
        cancel.throwIfCanceled();
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.getContentResolver(),e.uri),
                (decoder,info,source)->{
                    cancel.throwIfCanceled();
                    Size size=info.getSize();
                    double scale=Math.min(1.0,96.0/Math.max(size.getWidth(),size.getHeight()));
                    decoder.setTargetSize(Math.max(1,(int)(size.getWidth()*scale)),Math.max(1,(int)(size.getHeight()*scale)));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
    }
    private Bitmap pdf(FilesCatalog.Entry e,CancellationSignal cancel)throws Exception{
        if(e.size<0||e.size>32*1024*1024)return null;
        try(ParcelFileDescriptor fd=context.getContentResolver().openFileDescriptor(e.uri,"r",cancel)){
            if(fd==null)return null;
            // PdfRenderer owns its descriptor: duplicate so closing the original
            // and the renderer is well-defined on all Android versions.
            ParcelFileDescriptor copy=ParcelFileDescriptor.dup(fd.getFileDescriptor());
            try(PdfRenderer renderer=new PdfRenderer(copy)){
                copy=null; // Ownership transfers only if renderer construction succeeded.
                if(renderer.getPageCount()<1)return null;
                try(PdfRenderer.Page page=renderer.openPage(0)){
                    cancel.throwIfCanceled();
                    double scale=96.0/Math.max(page.getWidth(),page.getHeight());
                    Bitmap out=Bitmap.createBitmap(Math.max(1,(int)(page.getWidth()*scale)),
                            Math.max(1,(int)(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                    out.eraseColor(Color.WHITE);page.render(out,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);return out;
                }
            }finally{if(copy!=null)copy.close();}
        }
    }
    private Bitmap apk(FilesCatalog.Entry e,CancellationSignal cancel){
        if(e.size<0||e.size>128*1024*1024||!SharedFiles.own(e.uri))return null;
        File file=SharedFiles.document(context,e.uri);
        if(file==null||!file.isFile())return null;
        cancel.throwIfCanceled();
        PackageManager pm=context.getPackageManager();
        PackageInfo info=pm.getPackageArchiveInfo(file.getAbsolutePath(),0);
        if(info==null||info.applicationInfo==null)return null;
        ApplicationInfo app=info.applicationInfo;app.sourceDir=file.getAbsolutePath();app.publicSourceDir=app.sourceDir;
        Drawable icon=app.loadIcon(pm);if(icon==null)return null;
        Bitmap bitmap=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);icon.setBounds(0,0,96,96);icon.draw(canvas);return bitmap;
    }
    /** Compact familiar file glyphs drawn directly; scrolling allocates no bitmap per row. */
    static Drawable glyph(Context c,boolean directory,String name,String mime){
        return new Drawable(){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override public void draw(Canvas canvas){
                android.graphics.Rect b=getBounds();canvas.save();canvas.translate(b.left,b.top);canvas.scale(b.width()/48f,b.height()/48f);
                if(directory){
                    p.setColor(0xffe4ae4f);canvas.drawRoundRect(new RectF(4,9,24,20),4,4,p);
                    canvas.drawRoundRect(new RectF(4,14,44,41),5,5,p);
                    p.setColor(0xffffcd68);canvas.drawRoundRect(new RectF(4,21,44,41),4,4,p);
                }else{
                    String ext="";int dot=name.lastIndexOf('.');if(dot>=0&&dot<name.length()-1)ext=name.substring(dot+1).toUpperCase(java.util.Locale.ROOT);
                    if(ext.length()>4)ext=ext.substring(0,4);
                    int color=mime.startsWith("image/")?0xff4ca89d:mime.startsWith("video/")?0xff9874d1:
                        mime.startsWith("audio/")?0xffd38d4b:"application/pdf".equals(mime)?0xffd96363:
                        ext.equals("APK")?0xff70a879:0xff709acb;
                    p.setColor(color);canvas.drawRoundRect(new RectF(8,4,40,44),6,6,p);
                    p.setColor(0xbfffffff);canvas.drawRoundRect(new RectF(13,9,26,12),2,2,p);
                    p.setColor(Color.WHITE);p.setTextSize(10);p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                    p.setTextAlign(Paint.Align.CENTER);canvas.drawText(ext.isEmpty()?"FILE":ext,24,35,p);
                }
                canvas.restore();
            }
            @Override public void setAlpha(int a){}
            @Override public void setColorFilter(android.graphics.ColorFilter f){}
            @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
        };
    }
}
