package za.co.edgeswitch.dragfixture;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Bundle;

public final class StubActivity extends Activity {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        apply(getIntent());
    }

    @Override protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        apply(intent);
    }

    private void apply(android.content.Intent intent){
        NotificationManager manager=getSystemService(NotificationManager.class);
        if(intent.getBooleanExtra("dismiss_notification",false)){
            manager.cancel("freeze-fixture",801);
            finish();
            return;
        }
        if(!intent.getBooleanExtra("test_notification",false))return;
        manager.createNotificationChannel(new NotificationChannel("freezer_test","Freezer test",NotificationManager.IMPORTANCE_LOW));
        manager.notify("freeze-fixture",801,new Notification.Builder(this,"freezer_test")
                .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Synthetic Freezer test").build());
    }
}
