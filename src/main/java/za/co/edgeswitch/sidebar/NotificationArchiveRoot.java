package za.co.edgeswitch.sidebar;

import android.app.ActivityManager;
import android.os.Build;
import android.os.IBinder;
import android.os.Process;
import java.io.DataOutputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** A one-shot app_process entry point. It only reads Android's history Binder API. */
public final class NotificationArchiveRoot {
    private NotificationArchiveRoot() {}

    public static void main(String[] args) {
        if (args.length!=0 || Process.myUid()!=0 || Build.VERSION.SDK_INT!=36) System.exit(2);
        try {
            if ((int) ActivityManager.class.getMethod("getCurrentUser").invoke(null)!=0) System.exit(3);
            Class<?> sm=Class.forName("android.os.ServiceManager");
            IBinder binder=(IBinder)sm.getMethod("getService",String.class).invoke(null,"notification");
            if (binder==null) System.exit(3);
            Class<?> stub=Class.forName("android.app.INotificationManager$Stub");
            Class<?> api=Class.forName("android.app.INotificationManager");
            Object service=stub.getMethod("asInterface",IBinder.class).invoke(null,binder);
            Object history=api.getMethod("getNotificationHistory",String.class,String.class)
                    .invoke(service,"root",null);
            if(history==null) System.exit(3);
            Class<?> hist=Class.forName("android.app.NotificationHistory");
            Method hasNext=hist.getMethod("hasNextNotification"), next=hist.getMethod("getNextNotification");
            Class<?> row=Class.forName("android.app.NotificationHistory$HistoricalNotification");
            Method user=row.getMethod("getUserId"),uid=row.getMethod("getUid"),time=row.getMethod("getPostedTimeMs");
            Method pkg=row.getMethod("getPackage"),channel=row.getMethod("getChannelId");
            Method title=row.getMethod("getTitle"),body=row.getMethod("getText");
            List<NotificationArchiveWire.Row> rows=new ArrayList<>();
            int visited=0;
            while((boolean)hasNext.invoke(history)) {
                if(++visited>NotificationArchiveWire.MAX_ROWS) System.exit(4);
                Object item=next.invoke(history);
                if(item==null||(int)user.invoke(item)!=0)continue;
                int recordUid=(int)uid.invoke(item);
                long posted=(long)time.invoke(item);
                String name=(String)pkg.invoke(item);
                if(recordUid<0||recordUid>=100000||posted<=0||name==null||name.isEmpty())continue;
                rows.add(new NotificationArchiveWire.Row(0,recordUid,posted,name,
                        (String)channel.invoke(item),(String)title.invoke(item),(String)body.invoke(item)));
            }
            NotificationArchiveWire.write(new DataOutputStream(System.out),rows);
            System.exit(0);
        } catch (Exception | LinkageError e) {
            // Never log or include notification contents in an error.
            System.exit(3);
        }
    }
}
