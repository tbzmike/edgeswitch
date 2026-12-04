package za.co.edgeswitch.searchfixture;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
public final class PublicActivity extends Activity {
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        TextView text=new TextView(this);
        text.setText("Fixture shortcut opened");
        setContentView(text);
        android.util.Log.i("EdgeSearchFixture","SEARCH_FIXTURE_OPENED:"+getIntent().getAction());
    }
}
