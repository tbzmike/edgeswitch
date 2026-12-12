package za.co.edgeswitch.webrecentsfixture;
import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
public final class Browser extends Activity {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        TextView view=new TextView(this);
        view.setPadding(30,180,30,30);
        view.setTextSize(20);
        view.setText((getIntent().getBooleanExtra("androidx.browser.customtabs.extra.ENABLE_EPHEMERAL_BROWSING",false)
                ?"Private: ":"Normal: ")+getIntent().getDataString());
        setContentView(view);
    }
}
