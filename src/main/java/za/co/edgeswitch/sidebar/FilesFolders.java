package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.net.Uri;
import android.provider.DocumentsContract;

final class FilesFolders {
    private FilesFolders() {}
    static boolean allowed(Context context, Uri tree) {
        if(tree==null || !"content".equals(tree.getScheme()) || !DocumentsContract.isTreeUri(tree)) return false;
        if(SharedFiles.own(tree))return SharedFiles.volume(context,tree)!=null;
        try {
            for(UriPermission permission:context.getContentResolver().getPersistedUriPermissions())
                if(permission.isReadPermission() && tree.equals(permission.getUri())) return true;
        } catch (RuntimeException unavailable) { }
        return false;
    }
    static boolean writable(Context context,Uri tree){
        if(tree==null)return false;
        if(SharedFiles.own(tree)){SharedFiles.Volume volume=SharedFiles.volume(context,tree);return volume!=null&&!volume.readOnly;}
        try{for(UriPermission permission:context.getContentResolver().getPersistedUriPermissions())
            if(tree.equals(permission.getUri())&&permission.isReadPermission()&&permission.isWritePermission())return true;
        }catch(RuntimeException unavailable){}
        return false;
    }
    private static Uri stored(Context context){
        String value=context.getSharedPreferences("files_folders",Context.MODE_PRIVATE).getString("active","");
        try{Uri uri=value.isEmpty()?null:Uri.parse(value);return uri!=null&&"content".equals(uri.getScheme())&&DocumentsContract.isTreeUri(uri)?uri:null;}
        catch(RuntimeException malformed){return null;}
    }
    static Uri current(Context context) {Uri uri=stored(context);return allowed(context,uri)?uri:null;}
    static void select(Context context,Uri tree) {
        if(allowed(context,tree)) context.getSharedPreferences("files_folders",Context.MODE_PRIVATE)
                .edit().putString("active",tree.toString()).apply();
    }
    static boolean accept(Context context,Intent result) {
        if(result==null || (result.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)==0) return false;
        Uri tree=result.getData();
        if(tree==null || !"content".equals(tree.getScheme()) || !DocumentsContract.isTreeUri(tree)) return false;
        Uri before=stored(context);
        try {
            int flags=Intent.FLAG_GRANT_READ_URI_PERMISSION|(result.getFlags()&Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            try {context.getContentResolver().takePersistableUriPermission(tree,flags);}
            catch(SecurityException noWrite){context.getContentResolver().takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
            if(!allowed(context,tree))return false;
            select(context,tree);
            if(before!=null&&!before.equals(tree)) release(context,before);
            return true;
        } catch (RuntimeException blocked) { return false; }
    }
    static void forget(Context context) {
        Uri before=stored(context);
        if(before!=null)release(context,before);
        context.getSharedPreferences("files_folders",Context.MODE_PRIVATE).edit().remove("active").apply();
    }
    private static void release(Context context,Uri tree) {
        try {
            // Release every mode still persisted for the selected URI, even if its read grant was revoked first.
            for(UriPermission grant:context.getContentResolver().getPersistedUriPermissions())if(tree.equals(grant.getUri())){
                int flags=(grant.isReadPermission()?Intent.FLAG_GRANT_READ_URI_PERMISSION:0)|(grant.isWritePermission()?Intent.FLAG_GRANT_WRITE_URI_PERMISSION:0);
                if(flags!=0)context.getContentResolver().releasePersistableUriPermission(tree,flags);
                return;
            }
        }catch(RuntimeException ignored) { }
    }
    static String title(Uri tree) {
        if(tree==null) return "Selected folder";
        if(SharedFiles.own(tree))return SharedFiles.title(tree);
        try {
            String id=DocumentsContract.getTreeDocumentId(tree);
            int split=Math.max(id.lastIndexOf('/'),id.lastIndexOf(':'));
            return split+1<id.length()?id.substring(split+1):"Selected folder";
        } catch (RuntimeException unknown) { return "Selected folder"; }
    }
}
