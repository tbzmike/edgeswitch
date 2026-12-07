package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.Build;
import android.os.Process;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

final class NotificationArchiveImport {
    static boolean supported() {return Build.VERSION.SDK_INT==36 && Process.myUid()>=10000 && Process.myUid()<100000;}

    static String command(String path) throws IOException {
        if(path==null||!path.matches("/data/app/[A-Za-z0-9_./=~+\\-]+/base\\.apk")
                ||path.contains("/../")||path.contains("/./")) throw new IOException("Unsupported install location");
        return "CLASSPATH='"+path+"' exec /system/bin/app_process /system/bin "
                +"za.co.edgeswitch.sidebar.NotificationArchiveRoot";
    }

    static List<NotificationArchiveWire.Row> read(Context c) throws Exception {
        if(!supported())throw new IOException("Use Android 16 owner profile");
        String path=c.getApplicationInfo().sourceDir;
        if(path==null||!new File(path).isFile())throw new IOException("App package unavailable");
        java.lang.Process proc=new ProcessBuilder("su","-c",command(path))
                .redirectError(new File("/dev/null")).start();
        FutureTask<List<NotificationArchiveWire.Row>> decode=new FutureTask<>(()->{
            try(DataInputStream stream=new DataInputStream(proc.getInputStream())) {
                return NotificationArchiveWire.read(stream);
            }
        });
        Thread reader=new Thread(decode,"Archive read");reader.setDaemon(true);reader.start();
        try {
            // Allow time for a first-time Magisk grant, without leaving a long-running process.
            List<NotificationArchiveWire.Row> rows=decode.get(18,TimeUnit.SECONDS);
            if(!proc.waitFor(2,TimeUnit.SECONDS)||proc.exitValue()!=0)
                throw new IOException("Android history not available");
            return rows;
        } finally {
            decode.cancel(true);
            if(proc.isAlive())proc.destroyForcibly();
        }
    }
}
