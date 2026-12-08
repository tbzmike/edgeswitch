package za.co.edgeswitch.testfixture;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Non-SAF synthetic attachments exposed only under exact URI grants. */
public final class FixtureFileProvider extends ContentProvider {
    static final String BODY="%PDF-fixture\nEdgeSwitch routed the same file.";
    static final String BODY2="%PDF-fixture\nSecond shared file.";
    private String body(Uri uri){
        if(FixtureFileSender.FILE.equals(uri))return BODY;
        if(FixtureShareSender.SECOND.equals(uri))return BODY2;
        if(FixtureShareSender.VIDEO.equals(uri))return "Synthetic video routing marker.";
        return null;
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){
        return FixtureShareSender.VIDEO.equals(uri)?"video/mp4":body(uri)!=null?FixtureFileSender.MIME:null;
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        String content=body(uri);
        if(content==null)return null;
        String[] columns=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor out=new MatrixCursor(columns);
        MatrixCursor.RowBuilder row=out.newRow();
        for(String column:columns)row.add(OpenableColumns.DISPLAY_NAME.equals(column)?uri.getLastPathSegment()
                :OpenableColumns.SIZE.equals(column)?content.length():null);
        return out;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        String content=body(uri);
        if(content==null||!"r".equals(mode))throw new FileNotFoundException();
        try {
            ParcelFileDescriptor[] pair=ParcelFileDescriptor.createPipe();
            new Thread(()->{
                try(ParcelFileDescriptor.AutoCloseOutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(pair[1])){
                    out.write(content.getBytes(StandardCharsets.UTF_8));
                }catch(IOException ignored){}
            }).start();
            return pair[0];
        }catch(IOException e){throw new FileNotFoundException();}
    }
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String where,String[] args){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String where,String[] args){throw new UnsupportedOperationException();}
}
