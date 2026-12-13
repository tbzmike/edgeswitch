package za.co.edgeswitch.splitfixture;
public final class Second extends android.app.Activity {
    @Override protected void onCreate(android.os.Bundle b){
        super.onCreate(b);
        android.widget.TextView label=new android.widget.TextView(this);
        label.setText("Second EdgeSwitch split fixture");
        setContentView(label);
    }
}
