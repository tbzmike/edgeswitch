package za.co.edgeswitch.recoveryfixture;
public final class Downloads extends android.app.Activity {
 @Override protected void onCreate(android.os.Bundle state) {
  super.onCreate(state);
  if(!"fixture://folder/Downloads".equals(getIntent().getDataString())) {finish();return;}
  android.util.Log.i("EdgePinFixture","ExactDownloads");
  android.widget.TextView label=new android.widget.TextView(this); label.setText("Exact Downloads");setContentView(label);
 }
}
