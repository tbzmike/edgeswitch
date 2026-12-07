package za.co.edgeswitch.sidebar;
import android.content.Context;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.LinkedHashMap;
import java.util.Map;

final class NotificationArchiveStore {
    static final Map<String,BackupArchive.Row> rows=new LinkedHashMap<>();
    static void writeBackup(Context c,OutputStream target)throws IOException {
        BackupArchive.Writer writer=new BackupArchive.Writer(target);
        for(BackupArchive.Row row:rows.values())writer.row(row);
        writer.finish();
    }
    static int mergeBackup(Context c,InputStream in)throws IOException {
        Map<String,BackupArchive.Row> pending=new LinkedHashMap<>(rows);
        BackupArchive.read(in,row->pending.putIfAbsent(row.id,row));
        int added=pending.size()-rows.size();
        rows.clear();rows.putAll(pending);
        return added;
    }
}
