package za.co.edgeswitch.testfixture;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

public class ExactShortcutActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String value=getIntent().getStringExtra("marker");
        TextView text=new TextView(this);
        text.setText("EXACT SHORTCUT: "+value);
        setContentView(text);
    }
}
