package za.co.edgeswitch.folderfixture;
import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
public final class Downloads extends Activity {
 @Override public void onCreate(Bundle b) {
  super.onCreate(b);
  if(!"Download".equals(getIntent().getStringExtra("folder")) ||
      !"fixture://local/Download".equals(getIntent().getDataString())) throw new IllegalStateException("Not exact Downloads shortcut");
  TextView v=new TextView(this);v.setText("Exact Downloads folder opened");setContentView(v);
  android.util.Log.i("EdgeFolderFixture","EXACT_FOLDER_OPENED fixture://local/Download");
 }
}
