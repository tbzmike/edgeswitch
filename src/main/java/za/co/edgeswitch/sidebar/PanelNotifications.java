package za.co.edgeswitch.sidebar;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.Process;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Read-only notification access. No notification text is retained by the listener. */
public final class PanelNotifications extends NotificationListenerService {
    private static final String ENABLED="panel_notification_previews";
    private static final int PREVIEW_MAX=8;
    private static volatile WeakReference<PanelNotifications> listener=new WeakReference<>(null);
    private static Runnable visiblePanel;
    private static java.util.function.Consumer<String> visibleAvatars;
    private volatile boolean connected;

    private static ComponentName component(Context c){return new ComponentName(c,PanelNotifications.class);}
    private static android.content.SharedPreferences prefs(Context c){
        // Separate from settings backup and notification capture.
        return c.getSharedPreferences("notification_preview_consent",MODE_PRIVATE);
    }
    static boolean enabled(Context c){return prefs(c).getBoolean(ENABLED,false);}
    static boolean granted(Context c){
        try{return c.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(component(c));}
        catch(RuntimeException unavailable){return false;}
    }
    static boolean set(Context c,boolean on){
        if(on&&Process.myUid()/100000!=0)return false;
        try{
            if(!prefs(c).edit().putBoolean(ENABLED,on).commit())return false;
            c.getPackageManager().setComponentEnabledSetting(component(c),on
                    ?PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP);
            if(on&&granted(c))requestRebind(component(c));
            return true;
        }catch(RuntimeException unavailable){
            if(on)prefs(c).edit().putBoolean(ENABLED,false).apply();
            return false;
        }finally{changed();avatarsChanged(null);}
    }

    // Listener callbacks and the panel use the main thread. Unregister on panel close.
    static void observe(Runnable callback){visiblePanel=callback;}
    static void forget(Runnable callback){if(visiblePanel==callback)visiblePanel=null;}
    static void observeAvatars(java.util.function.Consumer<String> callback){visibleAvatars=callback;}
    static void forgetAvatars(java.util.function.Consumer<String> callback){if(visibleAvatars==callback)visibleAvatars=null;}
    private static void avatarsChanged(String key){if(visibleAvatars!=null)visibleAvatars.accept(key);}
    private static void changed(){if(visiblePanel!=null)visiblePanel.run();}
    private void avatarChanged(StatusBarNotification row){
        // Invalidate the identity even when a previous non-group notification
        // was changed to group/secret or removed. Never read secret content.
        if(row==null||getPackageName().equals(row.getPackageName())||!Process.myUserHandle().equals(row.getUser()))return;
        Notification n=row.getNotification();
        if(n!=null&&n.getShortcutId()!=null)
            avatarsChanged(ShortcutSearch.key(row.getPackageName(),n.getShortcutId()));
    }
    @Override public void onListenerConnected(){
        connected=true;
        listener=new WeakReference<>(this);
        changed();avatarsChanged(null);
    }
    @Override public void onListenerDisconnected(){disconnected();}
    @Override public void onDestroy(){disconnected();super.onDestroy();}
    private void disconnected(){
        connected=false;
        if(listener.get()==this){listener.clear();changed();avatarsChanged(null);}
    }
    @Override public void onNotificationPosted(StatusBarNotification n){changed();avatarChanged(n);}
    @Override public void onNotificationRemoved(StatusBarNotification n){changed();avatarChanged(n);}

    static boolean readable(Context c){
        PowerManager power=c.getSystemService(PowerManager.class);
        KeyguardManager lock=c.getSystemService(KeyguardManager.class);
        return power!=null&&power.isInteractive()&&lock!=null&&!lock.isKeyguardLocked()&&enabled(c)&&granted(c);
    }
    private static StatusBarNotification[] active(Context c){
        PanelNotifications service=listener.get();
        if(service==null||!service.connected||!readable(c))return null;
        try{return service.getActiveNotifications();}
        catch(RuntimeException unavailable){return null;}
    }
    private static Notification eligible(StatusBarNotification item, String own){
        if(item==null||own.equals(item.getPackageName())||!Process.myUserHandle().equals(item.getUser()))return null;
        Notification n=item.getNotification();
        return n==null||n.visibility==Notification.VISIBILITY_SECRET
                ||(n.flags&Notification.FLAG_GROUP_SUMMARY)!=0?null:n;
    }
    static Map<String,Integer> counts(Context c){
        StatusBarNotification[] active=active(c);
        if(active==null)return Collections.emptyMap();
        Map<String,Integer> counts=new HashMap<>();
        for(StatusBarNotification item:active)
            if(eligible(item,c.getPackageName())!=null)counts.merge(item.getPackageName(),1,Integer::sum);
        return counts;
    }
    /** An exact Android conversation shortcut may expose its sender's picture.
     * Never associate an avatar by a display name, or use arbitrary chat data.
     * Group conversation avatars belong to the shortcut itself, not a sender. */
    static android.graphics.drawable.Icon conversationAvatar(Context c,String pkg,String shortcutId){
        if(pkg==null||shortcutId==null||AppLockController.suppressNotification(c,pkg))return null;
        StatusBarNotification[] rows=active(c);
        if(rows==null)return null;
        long newest=-1;
        android.graphics.drawable.Icon best=null;
        for(StatusBarNotification row:rows){
            if(row==null||!pkg.equals(row.getPackageName()))continue;
            Notification n=eligible(row,c.getPackageName());
            if(n==null||!shortcutId.equals(n.getShortcutId())||row.getPostTime()<newest)continue;
            try{
                Bundle extras=n.extras;
                if(extras==null||extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION,true))continue;
                List<Notification.MessagingStyle.Message> messages=Notification.MessagingStyle.Message
                        .getMessagesFromBundleArray(extras.getParcelableArray(Notification.EXTRA_MESSAGES));
                for(int i=messages.size()-1;i>=0;i--){
                    android.app.Person sender=messages.get(i).getSenderPerson();
                    if(sender!=null&&sender.getIcon()!=null){
                        best=sender.getIcon();newest=row.getPostTime();break;
                    }
                }
            }catch(RuntimeException unavailable){/* Provider can withdraw access. */}
        }
        return best;
    }
    static final class Preview {
        final long at;
        final String title,body;
        Preview(long at,String title,String body){this.at=at;this.title=title;this.body=body;}
    }
    static List<Preview> previews(Context c,String target){
        if(AppLockController.suppressNotification(c,target))return Collections.emptyList();
        StatusBarNotification[] active=active(c);
        if(active==null)return Collections.emptyList();
        List<Preview> result=new ArrayList<>();
        for(StatusBarNotification item:active){
            if(item==null||!target.equals(item.getPackageName()))continue;
            Notification n=eligible(item,c.getPackageName());
            if(n==null)continue;
            String title="",body="";
            try{
                Bundle data=n.extras;
                title=text(data,Notification.EXTRA_TITLE,140);
                body=text(data,Notification.EXTRA_BIG_TEXT,500);
                if(body.isEmpty())body=text(data,Notification.EXTRA_TEXT,500);
            }catch(RuntimeException unavailable){title="";body="";}
            result.add(new Preview(item.getPostTime(),title,body));
        }
        result.sort((a,b)->Long.compare(b.at,a.at));
        if(result.size()>PREVIEW_MAX)result.subList(PREVIEW_MAX,result.size()).clear();
        return result;
    }
    private static String text(Bundle data,String key,int max){
        CharSequence value=data==null?null:data.getCharSequence(key);
        if(value==null)return "";
        return value.subSequence(0,Math.min(max,value.length())).toString().trim();
    }
}
