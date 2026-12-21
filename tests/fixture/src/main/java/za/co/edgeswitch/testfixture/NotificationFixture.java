package za.co.edgeswitch.testfixture;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class NotificationFixture extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent request){
        NotificationManager manager=context.getSystemService(NotificationManager.class);
        if("cancel".equals(request.getAction())){manager.cancelAll();return;}
        if(!"post".equals(request.getAction()))return;
        manager.createNotificationChannel(new NotificationChannel("preview_test","Preview test",
                NotificationManager.IMPORTANCE_LOW));
        post(context,manager,1,"Preview sample title",Notification.VISIBILITY_PRIVATE,0);
        post(context,manager,2,"Secret test title",Notification.VISIBILITY_SECRET,0);
        post(context,manager,3,"Group summary test title",Notification.VISIBILITY_PUBLIC,Notification.FLAG_GROUP_SUMMARY);
    }
    private static void post(Context context,NotificationManager manager,int id,String title,int visibility,int flags){
        Notification.Builder b=new Notification.Builder(context,"preview_test")
                .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title)
                .setContentText(id==1?"Preview sample body":"Hidden sample body")
                .setVisibility(visibility);
        if(id==1||flags!=0)b.setGroup("test_summary");
        if(flags!=0)b.setGroupSummary(true);
        manager.notify(id,b.build());
    }
}
