package za.co.edgeswitch.a11yfixture;
public class FixtureActivity extends android.app.Activity {
 @Override protected void onCreate(android.os.Bundle state){
  super.onCreate(state);
  String mode=getIntent().getStringExtra("fixture_notification");
  if(mode!=null){
   android.app.NotificationManager n=getSystemService(android.app.NotificationManager.class);
   if("disable_self".equals(mode)){
    First f=First.connected;if(f!=null)f.disableSelf();
   }else if("post".equals(mode)){
    n.createNotificationChannel(new android.app.NotificationChannel("fixture","Fixture",android.app.NotificationManager.IMPORTANCE_LOW));
    n.notify(107,new android.app.Notification.Builder(this,"fixture").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Synthetic freezer exception").setOngoing(true).build());
   }else if("cancel".equals(mode))n.cancel(107);
   finishAndRemoveTask();return;
  }
  android.widget.TextView text=new android.widget.TextView(this);
  String tool=getIntent().getStringExtra("tool");
  if("smart-select".equals(tool))text.setText("Smart Select fixture opened · "+(First.connected!=null?"service connected":"service disconnected"));
  else if("ordinary".equals(tool))text.setText("Ordinary tool fixture opened · "+(First.connected!=null?"service connected":"service disconnected"));
  else text.setText("Synthetic accessibility fixture");setContentView(text);
 }
}
