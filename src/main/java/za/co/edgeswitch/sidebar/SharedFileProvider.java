package za.co.edgeswitch.sidebar;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/** Non-exported; only exact content URIs granted to a chosen app can be read. */
public final class SharedFileProvider extends ContentProvider {
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){
        File f=SharedFiles.document(getContext(),uri);
        return f==null||!f.isFile()?null:SharedFiles.mime(f);
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor cursor=new MatrixCursor(cols,1);
        File f=SharedFiles.document(getContext(),uri);
        if(f==null||(!f.isFile()&&!f.isDirectory()))return cursor;
        Object[] row=new Object[cols.length];
        for(int i=0;i<cols.length;i++)switch(cols[i]){
            case OpenableColumns.DISPLAY_NAME:row[i]=f.getName();break;
            case OpenableColumns.SIZE:row[i]=f.isDirectory()?null:f.length();break;
            case Document.COLUMN_DOCUMENT_ID:row[i]=DocumentsContract.getDocumentId(uri);break;
            case Document.COLUMN_MIME_TYPE:row[i]=SharedFiles.mime(f);break;
            case Document.COLUMN_LAST_MODIFIED:row[i]=f.lastModified();break;
            default:break;
        }
        cursor.addRow(row);return cursor;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException {
        if(!"r".equals(mode))throw new FileNotFoundException("Read only");
        File file=SharedFiles.document(getContext(),uri);
        if(file==null||!file.isFile())throw new FileNotFoundException("File unavailable");
        return ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String where,String[] args){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String where,String[] args){throw new UnsupportedOperationException();}
}
