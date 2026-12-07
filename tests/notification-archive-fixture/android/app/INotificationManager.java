package android.app;
import android.os.IBinder;
public interface INotificationManager {
    NotificationHistory getNotificationHistory(String callingPkg,String tag);
    class Stub {
        public static INotificationManager asInterface(IBinder target){
            return (pkg,tag)->{
                if(!"root".equals(pkg)||tag!=null) throw new SecurityException();
                if(Boolean.getBoolean("archive.fake.deny"))throw new SecurityException();
                return new NotificationHistory();
            };
        }
    }
}
