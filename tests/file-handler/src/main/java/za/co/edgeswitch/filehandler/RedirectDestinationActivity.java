package za.co.edgeswitch.filehandler;
import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
public final class RedirectDestinationActivity extends Activity {
    @Override public void onCreate(Bundle b){super.onCreate(b);
        TextView label=new TextView(this);label.setPadding(30,130,30,30);label.setTextSize(22);
        label.setText("REDIRECT_DESTINATION_OK");setContentView(label);
    }
}
