package za.co.edgeswitch.testfixture;

public final class FixturePreferences extends android.app.Activity {
    @Override public void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        android.widget.TextView label=new android.widget.TextView(this);
        label.setText("Exact calibration settings opened");
        setContentView(label);
    }
}
