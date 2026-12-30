package za.co.edgeswitch.a11yfixture;
public class FixtureActivity extends android.app.Activity {
 @Override protected void onCreate(android.os.Bundle state){super.onCreate(state);android.widget.TextView text=new android.widget.TextView(this);text.setText("Synthetic accessibility fixture");setContentView(text);}
}
