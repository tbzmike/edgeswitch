package za.co.edgeswitch.lockfixture;
import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
public final class FeatureActivity extends Activity {
    @Override public void onCreate(Bundle state){super.onCreate(state);TextView text=new TextView(this);text.setText("Fixture protected feature");setContentView(text);}
}
