package za.co.edgeswitch.filehandler;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
/** Non-launcher singleTask deep-link fixture, with true onNewIntent processing. */
public class SocialActivity extends Activity {
    @Override public void onCreate(Bundle saved){super.onCreate(saved);render(getIntent());}
    @Override protected void onNewIntent(Intent next){super.onNewIntent(next);setIntent(next);render(next);}
    private void render(Intent request){
        TextView text=new TextView(this);text.setTextSize(22);text.setPadding(20,100,20,20);
        text.setText("SOCIAL_OK "+request.getDataString());setContentView(text);
    }
}
