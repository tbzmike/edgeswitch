package za.co.edgeswitch.sidebar;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Process;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Off by default. No active-notification backfill, polling, network, alarms, or foreground service. */
public final class LiveNotificationArchive extends NotificationListenerService {
    private final ArrayDeque<Entry> pending=new ArrayDeque<>();
    private final Map<String,String> activeTexts=new LinkedHashMap<>();
    private boolean draining;
    private volatile boolean bound;
    private static volatile java.lang.ref.WeakReference<LiveNotificationArchive> connected;
    private static final int LIMIT=128, SEEN=256;
    private static final class Entry{
        final int generation;final NotificationArchiveWire.Row row;
        Entry(int generation,NotificationArchiveWire.Row row){this.generation=generation;this.row=row;}
    }
    static ComponentName component(Context c){return new ComponentName(c,LiveNotificationArchive.class);}
    static boolean granted(Context c){
        try{return c.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(component(c));}
        catch(RuntimeException x){return false;}
    }
    static boolean set(Context c,boolean on){
        if(on&&Process.myUid()/100000!=0)return false;
        if(!NotificationArchiveStore.liveOptIn(c,on))return false;
        try{
            c.getPackageManager().setComponentEnabledSetting(component(c),on
                    ?PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP);
            if(on&&granted(c))requestRebind(component(c));
            return true;
        }catch(RuntimeException x){
            if(on)NotificationArchiveStore.liveOptIn(c,false);
            return false;
        }
    }
    @Override public void onListenerConnected(){
        bound=true;
        connected=new java.lang.ref.WeakReference<>(this);
    }
    /** Used only when a user opted into Auto Freeze’s notification exception. No text is read. */
    static java.util.Set<String> activePackages(Context c){
        java.lang.ref.WeakReference<LiveNotificationArchive> ref=connected;
        LiveNotificationArchive listener=ref==null?null:ref.get();
        if(listener==null||!listener.bound||!NotificationArchiveStore.liveEnabled(c)||!granted(c))return null;
        try{
            StatusBarNotification[] active=listener.getActiveNotifications();
            if(active==null)return null;
            java.util.Set<String> packages=new java.util.HashSet<>();
            for(StatusBarNotification n:active)if(n!=null&&Process.myUserHandle().equals(n.getUser()))
                packages.add(n.getPackageName());
            return listener.bound&&NotificationArchiveStore.liveEnabled(c)&&granted(c)?packages:null;
        }catch(RuntimeException refused){return null;}
    }
    @Override public void onListenerDisconnected(){
        bound=false;
        synchronized(pending){pending.clear();activeTexts.clear();}
    }
    @Override public void onNotificationRemoved(StatusBarNotification sbn){
        if(sbn!=null)synchronized(pending){activeTexts.remove(sbn.getKey());}
    }
    @Override public void onNotificationPosted(StatusBarNotification sbn){
        if(!bound||sbn==null||!Process.myUserHandle().equals(sbn.getUser()))return;
        int generation=NotificationArchiveStore.liveToken(this);
        if(generation<0||!granted(this))return;
        String pkg=sbn.getPackageName();
        if(pkg==null||pkg.isEmpty()||pkg.length()>255||pkg.equals(getPackageName()))return;
        Notification n=sbn.getNotification();
        if(n==null||n.visibility==Notification.VISIBILITY_SECRET||(n.flags&Notification.FLAG_GROUP_SUMMARY)!=0)return;
        Bundle e=n.extras;
        if(e==null)return;
        String title,body;
        try{
            title=text(e,Notification.EXTRA_TITLE);
            body=text(e,Notification.EXTRA_TEXT);
            if(body==null)body=text(e,Notification.EXTRA_BIG_TEXT);
        }catch(RuntimeException rejected){return;}
        if(title==null&&body==null)return;
        int uid;
        try{uid=getPackageManager().getApplicationInfo(pkg,0).uid;}
        catch(PackageManager.NameNotFoundException|RuntimeException x){return;}
        long posted=sbn.getPostTime();
        if(!NotificationArchivePolicy.accept(0,0,posted,System.currentTimeMillis()))return;
        String channel=n.getChannelId();
        String digest=NotificationArchivePolicy.id(0,uid,1,pkg,channel,title,body,0);
        synchronized(pending){
            if(digest.equals(activeTexts.get(sbn.getKey())))return;
            if(activeTexts.size()>=SEEN)activeTexts.remove(activeTexts.keySet().iterator().next());
            activeTexts.put(sbn.getKey(),digest);
            if(pending.size()>=LIMIT)pending.removeFirst();
            pending.addLast(new Entry(generation,new NotificationArchiveWire.Row(0,uid,posted,pkg,channel,title,body)));
            if(draining)return;
            draining=true;
        }
        NotificationArchiveStore.WORK.execute(this::drain);
    }
    private void drain(){
        List<NotificationArchiveWire.Row> batch=new ArrayList<>();
        int generation=NotificationArchiveStore.liveToken(this);
        synchronized(pending){
            while(!pending.isEmpty()){
                Entry e=pending.removeFirst();
                if(generation>=0&&generation==e.generation)batch.add(e.row);
            }
            draining=false;
        }
        if(bound&&!batch.isEmpty()&&granted(this))
            NotificationArchiveStore.saveLive(getApplicationContext(),batch,generation);
    }
    private static String text(Bundle b,String key){
        CharSequence cs=b.getCharSequence(key);
        if(cs==null||cs.length()==0)return null;
        String s=cs.subSequence(0,Math.min(NotificationArchiveWire.MAX_FIELD,cs.length())).toString();
        return s.trim().isEmpty()?null:s;
    }
}
