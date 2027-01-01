package za.co.edgeswitch.lockfixture;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.*;
public final class MainActivity extends Activity {
    @Override public void onCreate(Bundle state){super.onCreate(state);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        TextView title=new TextView(this);title.setText("Fixture home");root.addView(title);
        Button feature=new Button(this);feature.setText("Open protected feature");feature.setOnClickListener(v->startActivity(new Intent(this,FeatureActivity.class)));root.addView(feature);
        Button a=new Button(this);a.setText("Open shared screen A");a.setOnClickListener(v->startActivity(new Intent(this,SharedActivity.class).putExtra("screen",true)));root.addView(a);
        Button b=new Button(this);b.setText("Open shared screen B");b.setOnClickListener(v->startActivity(new Intent(this,SharedActivity.class).putExtra("screen",false)));root.addView(b);setContentView(root);
    }
}
