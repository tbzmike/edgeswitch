package za.co.edgeswitch.lockfixture;
import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
public final class SharedActivity extends Activity {
    private TextView header;
    @Override public void onCreate(Bundle state){super.onCreate(state);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        header=new TextView(this);header.setId(getResources().getIdentifier("toolbar_title","id",getPackageName()));header.setTextSize(24);root.addView(header);
        TextView body=new TextView(this);body.setText("Fixture message body never queried");root.addView(body);
        Button a=new Button(this);a.setText("Switch to A");a.setOnClickListener(v->set(true));root.addView(a);
        Button b=new Button(this);b.setText("Switch to B");b.setOnClickListener(v->set(false));root.addView(b);
        set(getIntent().getBooleanExtra("screen",false));setContentView(root);
    }
    private void set(boolean a){header.setText(a?"Owner private conversation":"Public conversation");}
}
