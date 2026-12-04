package za.co.edgeswitch.folderfixture;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.os.Bundle;
import android.widget.TextView;
public final class Publisher extends Activity {
 @Override public void onCreate(Bundle b) {
  super.onCreate(b);
  TextView v=new TextView(this);v.setText("Add Downloads to Home");setContentView(v);
  v.setOnClickListener(x->request());
  if(getIntent().getBooleanExtra("request",false)) v.postDelayed(this::request,600);
 }
 private void request() {
  Intent exact=new Intent(this,Downloads.class).setAction(Intent.ACTION_VIEW)
      .setData(android.net.Uri.parse("fixture://local/Download")).putExtra("folder","Download");
  ShortcutInfo item=new ShortcutInfo.Builder(this,"fixture-Download")
      .setShortLabel("Downloads").setIntent(exact).build();
  boolean accepted=getSystemService(ShortcutManager.class).requestPinShortcut(item,null);
  android.util.Log.i("EdgeFolderFixture","requestPinShortcut="+accepted);
 }
}
