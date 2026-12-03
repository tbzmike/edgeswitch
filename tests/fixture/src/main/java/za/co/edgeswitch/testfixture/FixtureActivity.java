package za.co.edgeswitch.testfixture;
import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
public class FixtureActivity extends Activity {
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        TextView v = new TextView(this);
        v.setText("Edge Test App opened");
        setContentView(v);
    }
}
