package za.co.edgeswitch.testhome;
public final class Home extends android.app.Activity {
    @Override protected void onCreate(android.os.Bundle b){
        super.onCreate(b);
        android.widget.TextView page=new android.widget.TextView(this);
        page.setText("EdgeSwitch test Home");setContentView(page);
    }
}
