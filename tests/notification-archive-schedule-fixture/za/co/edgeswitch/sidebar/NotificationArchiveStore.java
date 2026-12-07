package za.co.edgeswitch.sidebar;
import android.content.Context;
final class NotificationArchiveStore {
    static int hours=12;
    static int intervalHours(Context c){return NotificationArchiveInterval.normalized(hours);}
}
