package za.co.edgeswitch.sidebar;

import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.CancellationSignal;
import android.provider.DocumentsContract;
import android.webkit.MimeTypeMap;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Read-only SAF file opening. UI, background execution and cancellation are owned by the panel. */
final class FilesOpener {
    private static final String PREFS="files_openers", BUILT_IN="preview";
    private FilesOpener() {}

    static File inspect(Context context,Uri uri,String name,String supplied) {
        // Only accept document URIs produced under a picker-selected tree. Never turn
        // arbitrary (possibly foreign) content/file URIs into permission grants.
        try {
            if(uri==null || !"content".equals(uri.getScheme()) || !DocumentsContract.isTreeUri(uri)
                    || (!SharedFiles.own(uri)&&!DocumentsContract.isDocumentUri(context,uri))
                    || !hasReadGrant(context,uri)
                    || DocumentsContract.Document.MIME_TYPE_DIR.equals(supplied)) return null;
        } catch(RuntimeException unavailable) { return null; }
        String ext=FileOpenPolicy.extension(name);
        String guessed=ext.isEmpty()?null:MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        String type=FileOpenPolicy.mime(supplied,guessed,name);
        return new File(uri,safeLabel(name),type,FileOpenPolicy.defaultKey(type,name),
                FileOpenPolicy.canPreview(type,name),FileOpenPolicy.markdown(type,name));
    }

    static List<Choice> choices(Context context,File file) {
        Map<ComponentName,Choice> found=new LinkedHashMap<>();
        find(context,file.uri,file.mime,true,found);
        // Markdown is readable as plain text. Do not expand handler search to arbitrary MIME types.
        if(file.markdown && !"text/plain".equals(file.mime)) find(context,file.uri,"text/plain",true,found);
        List<Choice> results=new ArrayList<>(found.values());
        results.sort(Comparator.comparing((Choice c)->c.label,String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Choice::id));
        Map<String,Integer> labels=new LinkedHashMap<>();
        for(Choice choice:results) labels.merge(choice.label,1,Integer::sum);
        for(int i=0;i<results.size();i++) {
            Choice choice=results.get(i);
            if(labels.getOrDefault(choice.label,0)>1)
                results.set(i,new Choice(choice.component,choice.mime,
                        choice.label+" · "+choice.component.getPackageName(),choice.disabled));
        }
        if(file.preview) results.add(0,new Choice(null,file.mime,"EdgeSwitch read-only preview",false));
        return results;
    }

    static Choice remembered(Context context,File file,List<Choice> available) {
        if(file.key==null) return null;
        SharedPreferences prefs=prefs(context);
        String saved=prefs.getString(file.key,"");
        if(saved.isEmpty()) return null;
        for(Choice choice:available) if(saved.equals(choice.id())) return choice;
        prefs.edit().remove(file.key).apply(); // no longer installed, enabled or compatible
        return null;
    }

    static void remember(Context context,File file,Choice choice) {
        if(file.key!=null && choice!=null) prefs(context).edit().putString(file.key,choice.id()).apply();
    }

    static void forget(Context context,File file) {
        if(file.key!=null) prefs(context).edit().remove(file.key).apply();
    }

    static boolean clearDefaults(Context context) {
        SharedPreferences prefs=prefs(context);
        if(prefs.getAll().isEmpty()) return false;
        prefs.edit().clear().apply();
        return true;
    }

    static boolean launch(Context context,File file,Choice choice) {
        if(choice==null || choice.isPreview()) return false;
        try {
            // Recheck compatibility, export, enabled state and permission on each launch.
            // A component may disappear after it was listed or a default was remembered.
            if(!hasReadGrant(context,file.uri)) return false;
            Map<ComponentName,Choice> current=new LinkedHashMap<>();
            find(context,file.uri,choice.mime,false,current);
            if(!current.containsKey(choice.component)) return false;
            Intent launch=intent(file.uri,choice.mime).setComponent(choice.component)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            launch.setClipData(ClipData.newRawUri("Read-only file",file.uri));
            context.startActivity(launch);
            return true;
        } catch (RuntimeException blocked) { return false; }
    }

    static FileOpenPolicy.Preview read(Context context,File file,CancellationSignal signal) throws IOException {
        if(!file.preview||FileOpenPolicy.image(file.mime)) throw new IOException("Not a supported text file");
        try(AssetFileDescriptor asset=context.getContentResolver().openAssetFileDescriptor(file.uri,"r",signal)) {
            if(asset==null) throw new IOException("No preview stream");
            try(InputStream stream=asset.createInputStream()) {
                return FileOpenPolicy.readPreview(stream);
            }
        }
    }

    static Bitmap readImage(Context context,File file,CancellationSignal signal) throws IOException {
        if(!FileOpenPolicy.image(file.mime)||!hasReadGrant(context,file.uri))
            throw new IOException("Not a readable image");
        try(AssetFileDescriptor asset=context.getContentResolver().openAssetFileDescriptor(file.uri,"r",signal)) {
            if(asset==null)throw new IOException("No preview stream");
            try(InputStream stream=asset.createInputStream()) {
                java.nio.ByteBuffer source=FileImageLimits.read(stream,asset.getLength(),signal::throwIfCanceled);
                signal.throwIfCanceled();
                Bitmap image=ImageDecoder.decodeBitmap(ImageDecoder.createSource(source),(decoder,info,ignored)->{
                    signal.throwIfCanceled();
                    if(!FileOpenPolicy.image(info.getMimeType()))
                        throw new IllegalArgumentException("Not a supported raster image");
                    int[] bounds=FileImageLimits.fit(info.getSize().getWidth(),info.getSize().getHeight());
                    decoder.setTargetSize(bounds[0],bounds[1]);
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    decoder.setTargetColorSpace(android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB));
                });
                if(signal.isCanceled()||Thread.currentThread().isInterrupted()){
                    image.recycle();
                    throw new java.io.InterruptedIOException("Preview closed");
                }
                return image;
            }
        }
    }

    private static boolean hasReadGrant(Context context,Uri uri) {
        if(SharedFiles.own(uri)) {
            java.io.File file=SharedFiles.document(context,uri);
            return file!=null&&file.isFile()&&file.canRead();
        }
        return context.checkUriPermission(uri,android.os.Process.myPid(),android.os.Process.myUid(),
                Intent.FLAG_GRANT_READ_URI_PERMISSION)==PackageManager.PERMISSION_GRANTED;
    }

    private static void find(Context context,Uri uri,String type,boolean includeDisabled,
                             Map<ComponentName,Choice> found) {
        try {
            PackageManager manager=context.getPackageManager();
            int flags=PackageManager.MATCH_DEFAULT_ONLY;
            if(includeDisabled) flags|=PackageManager.MATCH_DISABLED_COMPONENTS
                    |PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS;
            List<ResolveInfo> results=manager.queryIntentActivities(intent(uri,type),flags);
            for(ResolveInfo result:results) {
                ActivityInfo info=result.activityInfo;
                if(info==null || !info.exported || info.applicationInfo==null
                        || context.getPackageName().equals(info.packageName)
                        || info.name==null || info.packageName==null
                        || (info.permission!=null && context.checkSelfPermission(info.permission)!=PackageManager.PERMISSION_GRANTED)) continue;
                ComponentName name=new ComponentName(info.packageName,info.name);
                if(found.containsKey(name)) continue;
                try {
                    boolean componentEnabled=FileOpenPolicy.enabled(info.enabled,
                            manager.getComponentEnabledSetting(name));
                    boolean appEnabled=FileOpenPolicy.enabled(info.applicationInfo.enabled,
                            manager.getApplicationEnabledSetting(info.packageName));
                    // A frozen package can be thawed. A separately disabled activity
                    // would stay unavailable, so don't offer it or try to enable it.
                    if(!componentEnabled || (!appEnabled&&!includeDisabled)) continue;
                    CharSequence label=info.applicationInfo.loadLabel(manager);
                    found.put(name,new Choice(name,type,label==null?info.packageName:safeLabel(label.toString()),!appEnabled));
                } catch (RuntimeException unavailable) { /* One candidate disappeared; keep the rest. */ }
            }
        } catch(RuntimeException unavailable) {
            // A package can change between query and selection. Launch is also protected.
        }
    }

    private static Intent intent(Uri uri,String type) {
        return new Intent(Intent.ACTION_VIEW).setDataAndType(uri,type)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }

    private static String safeLabel(String name) {
        if(name==null || name.trim().isEmpty()) return "File";
        String value=name.replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]"," ").trim();
        if(value.isEmpty()) return "File";
        return value.length()>240?value.substring(0,240):value;
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE); }

    static final class File {
        final Uri uri;
        final String title,mime,key;
        final boolean preview,markdown;
        private File(Uri uri,String title,String mime,String key,boolean preview,boolean markdown) {
            this.uri=uri;this.title=title;this.mime=mime;this.key=key;this.preview=preview;this.markdown=markdown;
        }
    }

    static final class Choice {
        final ComponentName component;
        final String mime,label;
        final boolean disabled;
        private Choice(ComponentName component,String mime,String label,boolean disabled) {
            this.component=component;this.mime=mime;this.label=label;this.disabled=disabled;
        }
        boolean isPreview(){return component==null;}
        private String id(){return isPreview()?BUILT_IN:component.flattenToString();}
    }
}
