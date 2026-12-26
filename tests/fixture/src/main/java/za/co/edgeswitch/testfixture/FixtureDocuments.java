package za.co.edgeswitch.testfixture;

import android.database.Cursor;
import android.database.MatrixCursor;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsContract.Root;
import android.provider.DocumentsProvider;
import java.io.FileNotFoundException;
import java.nio.charset.StandardCharsets;

/** A deterministic document tree exposed only through the Android picker in emulator tests. */
public final class FixtureDocuments extends DocumentsProvider {
    private static final String[] DOC = {Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,Document.COLUMN_FLAGS,Document.COLUMN_SIZE,Document.COLUMN_LAST_MODIFIED};
    private static final String[] ROOT = {Root.COLUMN_ROOT_ID,Root.COLUMN_DOCUMENT_ID,Root.COLUMN_TITLE,
            Root.COLUMN_FLAGS,Root.COLUMN_MIME_TYPES,Root.COLUMN_AVAILABLE_BYTES};
    @Override public boolean onCreate(){return true;}
    @Override public Cursor queryRoots(String[] projection) {
        MatrixCursor c=new MatrixCursor(projection==null?ROOT:projection);
        put(c,"root","root","EdgeSwitch QA files",Root.FLAG_LOCAL_ONLY|Root.FLAG_SUPPORTS_IS_CHILD,"*/*",1_000_000L);
        put(c,"large","large","EdgeSwitch large directory",Root.FLAG_LOCAL_ONLY|Root.FLAG_SUPPORTS_IS_CHILD,"*/*",1_000_000L);
        return c;
    }
    @Override public Cursor queryDocument(String id,String[] projection) throws FileNotFoundException {
        MatrixCursor c=new MatrixCursor(projection==null?DOC:projection);
        doc(c,id);return c;
    }
    @Override public Cursor queryChildDocuments(String id,String[] projection,String sort)
            throws FileNotFoundException {
        MatrixCursor c=new MatrixCursor(projection==null?DOC:projection);
        if("root".equals(id)) for(String child:new String[]{"alpha","zeta","clips","sound"})doc(c,child);
        else if("clips".equals(id))doc(c,"nested");
        else if("large".equals(id)){
            for(int i=0;i<31830;i++){
                String digits="00000"+i;doc(c,"bulk-"+digits.substring(digits.length()-5));
            }
            doc(c,"large-folder");
        }
        return c;
    }
    @Override public boolean isChildDocument(String parent,String child){
        return "root".equals(parent)&&("alpha".equals(child)||"zeta".equals(child)||"clips".equals(child)
                ||"nested".equals(child)||"sound".equals(child)) || "clips".equals(parent)&&"nested".equals(child)
                ||"large".equals(parent)&&("large-folder".equals(child)||bulk(child));
    }
    @Override public ParcelFileDescriptor openDocument(String id,String mode,CancellationSignal signal)
            throws FileNotFoundException {
        if(!"r".equals(mode))throw new FileNotFoundException("Test fixture is read only");
        String text=bulk(id)?"Large fixture file "+id.substring(5):"nested".equals(id)?"# Nested QA note\nRead-only preview marker"
                :"alpha".equals(id)?"# Alpha QA note": "Zeta note with more text than Alpha";
        try {
            ParcelFileDescriptor[] pipe=ParcelFileDescriptor.createPipe();
            new Thread(()->{
                try(ParcelFileDescriptor.AutoCloseOutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])) {
                    out.write(text.getBytes(StandardCharsets.UTF_8));
                } catch(java.io.IOException ignored) {}
            }).start();
            return pipe[0];
        } catch(java.io.IOException unavailable){throw new FileNotFoundException("Could not open test document");}
    }
    private static void put(MatrixCursor c,Object... v) {
        MatrixCursor.RowBuilder b=c.newRow();
        for(String col:c.getColumnNames()) {
            Object item=null;
            for(int i=0;i<ROOT.length;i++) if(ROOT[i].equals(col)){item=v[i];break;}
            b.add(item);
        }
    }
    private static boolean bulk(String id){
        if(id==null||!id.matches("bulk-[0-9]{5}"))return false;
        return Integer.parseInt(id.substring(5))<31830;
    }
    private static void doc(MatrixCursor c,String id) throws FileNotFoundException {
        String title,mime;
        Long size;
        switch(id) {
            case "root": title="EdgeSwitch QA files";mime=Document.MIME_TYPE_DIR;size=null;break;
            case "large": title="EdgeSwitch large directory";mime=Document.MIME_TYPE_DIR;size=null;break;
            case "large-folder": title="Large nested folder";mime=Document.MIME_TYPE_DIR;size=null;break;
            case "clips": title="Clips";mime=Document.MIME_TYPE_DIR;size=null;break;
            case "alpha": title="Alpha.md";mime="text/markdown";size=15L;break;
            case "zeta": title="Zeta.txt";mime="text/plain";size=35L;break;
            case "nested": title="Subnote.md";mime="text/markdown";size=39L;break;
            case "sound": title="Audio.mp3";mime="audio/mpeg";size=90L;break;
            default:
                if(!bulk(id))throw new FileNotFoundException(id);
                title="Batch-"+id.substring(5)+".txt";mime="text/plain";size=32L;break;
        }
        MatrixCursor.RowBuilder b=c.newRow();
        for(String col:c.getColumnNames()) {
            switch(col) {
                case Document.COLUMN_DOCUMENT_ID: b.add(id); break;
                case Document.COLUMN_DISPLAY_NAME: b.add(title);break;
                case Document.COLUMN_MIME_TYPE: b.add(mime);break;
                case Document.COLUMN_SIZE: b.add(size);break;
                case Document.COLUMN_FLAGS: b.add(0);break;
                case Document.COLUMN_LAST_MODIFIED: b.add(1600000000000L+(size==null?0:size)*100000000L);break;
                default:b.add(null);
            }
        }
    }
}
