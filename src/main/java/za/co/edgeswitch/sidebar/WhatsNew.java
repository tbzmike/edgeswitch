package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

/** An installed-version notice, independent of onboarding and saved user settings. */
final class WhatsNew {
    private static final String STORE="edge_update_news",SEEN="last_seen_version";
    static final String DESTINATION="guide_destination";
    private static final String CHANNEL="release_news";
    private static final int NOTICE=18201;
    private WhatsNew(){}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(STORE,Context.MODE_PRIVATE);}
    static PackageInfo installed(Context c){
        try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0);}
        catch(android.content.pm.PackageManager.NameNotFoundException|RuntimeException unavailable){return null;}
    }
    static boolean pending(Context c){
        PackageInfo p=installed(c);
        return p!=null&&ReleaseLog.shouldShow(p.firstInstallTime,p.lastUpdateTime,p.getLongVersionCode(),
                prefs(c).getLong(SEEN,0));
    }
    static boolean maybeOpen(Activity a){
        if(!pending(a))return false;
        try{a.startActivity(new Intent(a,WhatsNewActivity.class));return true;}
        catch(RuntimeException unavailable){return false;}
    }
    static void seen(Context c){
        PackageInfo p=installed(c);
        if(p!=null){
            long version=Math.max(p.getLongVersionCode(),prefs(c).getLong(SEEN,0));
            prefs(c).edit().putLong(SEEN,version).apply();
        }
        NotificationManager notifications=c.getSystemService(NotificationManager.class);
        if(notifications!=null)notifications.cancel(NOTICE);
    }
    static void notifyUpdate(Context c){
        if(!pending(c))return;
        try{
            NotificationManager manager=c.getSystemService(NotificationManager.class);
            if(manager==null||!manager.areNotificationsEnabled())return;
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,"EdgeSwitch update notes",NotificationManager.IMPORTANCE_DEFAULT));
            PackageInfo p=installed(c);
            if(p==null)return;
            PendingIntent open=PendingIntent.getActivity(c,NOTICE,new Intent(c,WhatsNewActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            manager.notify(NOTICE,new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_status)
                    .setContentTitle("What's new in EdgeSwitch "+p.versionName)
                    .setContentText("See the changes and open the new features directly.")
                    .setContentIntent(open).setAutoCancel(true).build());
        }catch(RuntimeException unavailable){/* The next Settings launch can still announce the update. */}
    }
    static String version(Context c){PackageInfo p=installed(c);return p==null?"":p.versionName;}
    static List<ReleaseLog.Entry> log(Context c){
        return ReleaseLog.merge(read(c,"edgeswitch-public-releases.md",true),read(c,"edgeswitch-releases.md",false));
    }
    private static List<ReleaseLog.Entry> read(Context c,String name,boolean published){
        try(BufferedReader in=new BufferedReader(new InputStreamReader(c.getAssets().open(name),StandardCharsets.UTF_8))){
            StringBuilder notes=new StringBuilder();
            String line;
            while((line=in.readLine())!=null)notes.append(line).append('\n');
            return ReleaseLog.parse(notes.toString(),published);
        }catch(java.io.IOException|RuntimeException unavailable){return Collections.emptyList();}
    }
}
