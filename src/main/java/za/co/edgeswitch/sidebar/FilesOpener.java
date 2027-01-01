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
import android.database.Cursor;
import android.provider.OpenableColumns;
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
    private static final String PREFS="files_openers", RECEIVED_PREFS="received_file_openers", BUILT_IN="preview";
    static final String RECEIVED_FILE="received_file";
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
                FileOpenPolicy.canPreview(type,name),FileOpenPolicy.markdown(type,name),false);
    }

    static File inspectReceived(Context c,Intent request,CancellationSignal signal) {
        try {
            Uri uri=request.getData();
            if(!Intent.ACTION_VIEW.equals(request.getAction()) || !isReceivedUri(uri)
                    || !hasTemporaryRead(c,uri)) return null;
            // A chooser/provider may hold an existing URI grant without preserving
            // the original flag. Check the effective grant, not the sender's flags.
            // The outgoing intent always grants only this exact URI, read-only.
            String requested=FileOpenPolicy.cleanMime(request.getType());
            if(requested!=null&&!FileOpenPolicy.fileMime(requested))return null;
            // Accept only a single item. Never interpret an embedded Intent or any sender extras.
            ClipData clip=request.getClipData();
            if(clip!=null&&(clip.getItemCount()!=1||!uri.equals(clip.getItemAt(0).getUri())
                    ||clip.getItemAt(0).getIntent()!=null))return null;
            signal.throwIfCanceled();
            String actual=null;
            try {actual=FileOpenPolicy.cleanMime(c.getContentResolver().getType(uri));}
            catch(RuntimeException unavailable) { /* A provider can omit MIME metadata. */ }
            if(actual!=null&&!FileOpenPolicy.fileMime(actual))return null;
            String name=uri.getLastPathSegment();
            try(Cursor rows=c.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},
                    null,signal)) {
                if(rows!=null&&rows.moveToFirst()&&rows.getColumnIndex(OpenableColumns.DISPLAY_NAME)>=0)
                    name=rows.getString(rows.getColumnIndex(OpenableColumns.DISPLAY_NAME));
            } catch(android.os.OperationCanceledException closed) { return null; }
            catch(RuntimeException unavailable) { /* Some providers supply MIME but no display name. */ }
            signal.throwIfCanceled();
            String type=FileOpenPolicy.receivedMime(requested,actual,
                    MimeTypeMap.getSingleton().getMimeTypeFromExtension(FileOpenPolicy.extension(name)),name);
            return received(c,uri,name,type);
        } catch(RuntimeException unavailable) { return null; }
    }

    /** This handoff is used only by the unexported EnableActivity. */
    static File inspectEnable(Context c,Intent request) {
        Uri uri=request.getData();
        String name=request.getStringExtra("file_title"),type=request.getStringExtra("file_mime");
        return request.getBooleanExtra(RECEIVED_FILE,false)
                ?received(c,uri,name,type):inspect(c,uri,name,type);
    }

    private static File received(Context c,Uri uri,String name,String type) {
        if(!isReceivedUri(uri)||!FileOpenPolicy.fileMime(type)||!hasTemporaryRead(c,uri))return null;
        return new File(uri,safeLabel(name),type,FileOpenPolicy.defaultKey(type,name),false,
                FileOpenPolicy.markdown(type,name),true);
    }

    private static boolean isReceivedUri(Uri uri) {
        return uri!=null&&"content".equals(uri.getScheme())&&uri.getAuthority()!=null
                &&!uri.getAuthority().isEmpty()&&uri.toString().length()<=16384;
    }

    static boolean canEnableReceived(Context c,File file,Choice wanted) {
        if(!file.external)return true;
        if(!hasTemporaryRead(c,file.uri))return false;
        for(Choice live:choices(c,file))if(wanted.component.equals(live.component)&&wanted.mime.equals(live.mime))
            return true;
        return false;
    }

    static List<Choice> choices(Context context,File file) {
        Map<ComponentName,Choice> found=new LinkedHashMap<>();
        find(context,file.uri,file.mime,true,file.external,found);
        // Markdown is readable as plain text. Do not expand handler search to arbitrary MIME types.
        if(file.markdown && !"text/plain".equals(file.mime)) find(context,file.uri,"text/plain",true,file.external,found);
        List<Choice> results=new ArrayList<>(found.values());
        results.sort(Comparator.comparingInt((Choice c)->-c.match).thenComparing(c->c.label,String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Choice::id));
        Map<String,Integer> labels=new LinkedHashMap<>();
        for(Choice choice:results) labels.merge(choice.label,1,Integer::sum);
        for(int i=0;i<results.size();i++) {
            Choice choice=results.get(i);
            if(labels.getOrDefault(choice.label,0)>1)
                results.set(i,new Choice(choice.component,choice.mime,
                        choice.label+" · "+choice.component.getPackageName(),choice.disabled,choice.match));
        }
        if(file.preview) results.add(0,new Choice(null,file.mime,"EdgeSwitch read-only preview",false,3));
        return results;
    }

    static List<InstalledApp> otherInstalled(Context context,List<Choice> choices) {
        java.util.Set<String> matched=new java.util.HashSet<>();
        for(Choice choice:choices)if(choice.component!=null)matched.add(choice.component.getPackageName());
        List<InstalledApp> apps=new ArrayList<>();
        PackageManager pm=context.getPackageManager();
        for(android.content.pm.ApplicationInfo info:pm.getInstalledApplications(
                PackageManager.MATCH_DISABLED_COMPONENTS|PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS)) {
            if((info.flags&android.content.pm.ApplicationInfo.FLAG_INSTALLED)==0
                    ||matched.contains(info.packageName)||context.getPackageName().equals(info.packageName))continue;
            try {
                CharSequence label=info.loadLabel(pm);
                apps.add(new InstalledApp(info.packageName,label==null?info.packageName:safeLabel(label.toString()),
                        !FileOpenPolicy.enabled(info.enabled,pm.getApplicationEnabledSetting(info.packageName))));
            } catch(RuntimeException removed){ /* Package changed during enumeration. */ }
        }
        apps.sort(Comparator.comparing((InstalledApp a)->a.label,String.CASE_INSENSITIVE_ORDER).thenComparing(a->a.pkg));
        return apps;
    }
    static final class InstalledApp {
        final String pkg,label;
        final boolean disabled;
        InstalledApp(String pkg,String label,boolean disabled){this.pkg=pkg;this.label=label;this.disabled=disabled;}
    }

    static Choice remembered(Context context,File file,List<Choice> available) {
        if(file.key==null) return null;
        SharedPreferences prefs=prefs(context,file.external);
        String saved=prefs.getString(file.key,"");
        if(saved.isEmpty()) return null;
        for(Choice choice:available) if(saved.equals(choice.id())&&(choice.match>=2||file.external)) return choice;
        prefs.edit().remove(file.key).apply(); // no longer installed, enabled or compatible
        return null;
    }

    static void remember(Context context,File file,Choice choice) {
        if(file.key!=null && choice!=null && (choice.match>=2||file.external)) prefs(context,file.external).edit().putString(file.key,choice.id()).apply();
    }

    static void forget(Context context,File file) {
        if(file.key!=null) prefs(context,file.external).edit().remove(file.key).apply();
    }

    static boolean clearDefaults(Context context) {
        SharedPreferences internal=prefs(context,false),external=prefs(context,true);
        boolean changed=!internal.getAll().isEmpty()||!external.getAll().isEmpty();
        if(changed) {
            internal.edit().clear().apply();
            external.edit().clear().apply();
        }
        return changed;
    }

    static boolean launch(Context context,File file,Choice choice) {
        if(choice==null || choice.isPreview()) return false;
        try {
            // Recheck compatibility, export, enabled state and permission on each launch.
            // A component may disappear after it was listed or a default was remembered.
            if(!hasReadGrant(context,file.uri)) return false;
            if(file.external && !hasTemporaryRead(context,file.uri))return false;
            Map<ComponentName,Choice> current=new LinkedHashMap<>();
            find(context,file.uri,choice.mime,false,file.external,current);
            if(!current.containsKey(choice.component)) return false;
            Intent launch=intent(file.uri,choice.mime).setComponent(choice.component);
            // A chooser Activity already has a task. Keep a fresh, temporarily
            // granted external document in that task instead of resurfacing an
            // old viewer task that may no longer own its previous read grant.
            if(!file.external||!(context instanceof android.app.Activity))
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            launch.setClipData(ClipData.newRawUri("Read-only file",file.uri));
            context.startActivity(launch);
            // Record only actual browser opens, not transient incoming URI grants.
            FileRecents.record(context,file);
            return true;
        } catch (RuntimeException blocked) { return false; }
    }

    static boolean launchWindow(Context context,File file,Choice choice,android.os.Bundle options){
        if(choice==null||choice.isPreview()||!hasReadGrant(context,file.uri)
                ||file.external&&!hasTemporaryRead(context,file.uri))return false;
        try{
            Map<ComponentName,Choice> current=new LinkedHashMap<>();
            find(context,file.uri,choice.mime,false,file.external,current);
            if(!current.containsKey(choice.component))return false;
            Intent open=intent(file.uri,choice.mime).setComponent(choice.component)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_NEW_DOCUMENT|Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
            open.setClipData(ClipData.newRawUri("Read-only file",file.uri));
            // Android associates the read grant with the fresh recipient task.
            // No persistable/write/package-wide grant and no privileged URI.
            context.startActivity(open,options);
            FileRecents.record(context,file);return true;
        }catch(RuntimeException unavailable){return false;}
    }

    /**
     * Forward from the original picker after the frozen viewer has been enabled.
     * Let Android own the exact read-only grant on the receiving Activity.
     * An explicit package grant has no Activity lifetime and can outlive the viewer.
     */
    static boolean launchExternal(android.app.Activity context,File file,Choice choice,int request) {
        return file.external&&launchOwned(context,file,choice,request);
    }

    /** Browser-owned file thaw also delivers into a fresh Activity-owned grant. */
    static boolean launchThawed(android.app.Activity context,File file,Choice choice,int request){
        return !file.external&&launchOwned(context,file,choice,request);
    }

    private static boolean launchOwned(android.app.Activity context,File file,Choice choice,int request){
        if(choice==null||choice.isPreview()||!hasReadGrant(context,file.uri)
                ||(file.external&&!hasTemporaryRead(context,file.uri)))return false;
        try {
            Map<ComponentName,Choice> current=new LinkedHashMap<>();
            find(context,file.uri,choice.mime,false,file.external,current);
            if(!current.containsKey(choice.component))return false;
            Intent launch=intent(file.uri,choice.mime).setComponent(choice.component);
            launch.setClipData(ClipData.newRawUri("Read-only file",file.uri));
            context.startActivityForResult(launch,request);
            FileRecents.record(context,file);
            return true;
        } catch(RuntimeException blocked) {return false;}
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
        return hasTemporaryRead(context,uri);
    }

    private static boolean hasTemporaryRead(Context context,Uri uri) {
        return context.checkUriPermission(uri,android.os.Process.myPid(),android.os.Process.myUid(),
                Intent.FLAG_GRANT_READ_URI_PERMISSION)==PackageManager.PERMISSION_GRANTED;
    }

    private static void find(Context context,Uri uri,String type,boolean includeDisabled,boolean external,
                             Map<ComponentName,Choice> found) {
        try {
            PackageManager manager=context.getPackageManager();
            int flags=PackageManager.GET_RESOLVED_FILTER;
            if(!external)flags|=PackageManager.MATCH_DEFAULT_ONLY;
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
                Choice existing=found.get(name);
                int match=PickerCapabilities.specificity(result.filter,java.util.Collections.singletonList(type));
                if(match==0||(existing!=null&&existing.match>=match)) continue;
                try {
                    boolean componentEnabled=FileOpenPolicy.enabled(info.enabled,
                            manager.getComponentEnabledSetting(name));
                    boolean appEnabled=FileOpenPolicy.enabled(info.applicationInfo.enabled,
                            manager.getApplicationEnabledSetting(info.packageName));
                    // A frozen package can be thawed. A separately disabled activity
                    // would stay unavailable, so don't offer it or try to enable it.
                    if(!componentEnabled || (!appEnabled&&!includeDisabled)) continue;
                    CharSequence label=info.applicationInfo.loadLabel(manager);
                    found.put(name,new Choice(name,type,label==null?info.packageName:safeLabel(label.toString()),!appEnabled,match));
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

    private static SharedPreferences prefs(Context c,boolean external) {
        return c.getSharedPreferences(external?RECEIVED_PREFS:PREFS,Context.MODE_PRIVATE);
    }

    static final class File {
        final Uri uri;
        final String title,mime,key;
        final boolean preview,markdown,external;
        private File(Uri uri,String title,String mime,String key,boolean preview,boolean markdown,boolean external) {
            this.uri=uri;this.title=title;this.mime=mime;this.key=key;this.preview=preview;
            this.markdown=markdown;this.external=external;
        }
    }

    static final class Choice {
        final ComponentName component;
        final String mime,label;
        final boolean disabled;
        final int match;
        private Choice(ComponentName component,String mime,String label,boolean disabled,int match) {
            this.component=component;this.mime=mime;this.label=label;this.disabled=disabled;this.match=match;
        }
        String explanation(){return isPreview()?"Opens on-device without editing":PickerMatch.explanation(false,mime,false,match);}
        boolean isPreview(){return component==null;}
        private String id(){return isPreview()?BUILT_IN:component.flattenToString();}
    }
}
