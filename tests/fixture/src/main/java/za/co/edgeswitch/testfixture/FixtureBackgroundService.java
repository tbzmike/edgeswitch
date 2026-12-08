package za.co.edgeswitch.testfixture;

public final class FixtureBackgroundService extends android.app.Service {
    @Override public int onStartCommand(android.content.Intent i,int flags,int id){
        android.app.NotificationManager manager=getSystemService(android.app.NotificationManager.class);
        manager.createNotificationChannel(new android.app.NotificationChannel("fixture","Fixture",2));
        startForeground(701,new android.app.Notification.Builder(this,"fixture")
                .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Background fixture").build());
        return START_NOT_STICKY;
    }
    @Override public android.os.IBinder onBind(android.content.Intent i){return null;}
}
