package za.co.edgeswitch.recoveryfixture;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.net.Uri;
import android.os.Bundle;
import java.util.Collections;
public final class Publisher extends Activity {
 @Override protected void onCreate(Bundle state) {
  super.onCreate(state);
  ShortcutManager manager=getSystemService(ShortcutManager.class);
  manager.setDynamicShortcuts(Collections.singletonList(new ShortcutInfo.Builder(this,"private-defrost")
    .setShortLabel("Fixture Defrost All").setIntent(new Intent(Intent.ACTION_VIEW,Uri.parse("fixture://private/Defrost"))
        .setClass(this,PrivateTarget.class)).build()));
 }
}
