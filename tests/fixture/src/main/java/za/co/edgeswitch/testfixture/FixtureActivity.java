package za.co.edgeswitch.testfixture;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public class FixtureActivity extends Activity {
    private LinearLayout pane;
    private final String token = java.util.UUID.randomUUID().toString();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable sample = new Runnable() {
        @Override public void run() {
            if (pulseColor() != background()) {
                pane.setBackgroundColor((SystemClock.elapsedRealtime() / 1100) % 2 == 0
                        ? background() : pulseColor());
            }
            if (getDisplay() != null) android.util.Log.i("EdgeSwitchFixture", "state "
                    + getTaskId() + " " + getDisplay().getDisplayId() + " " + token + " " + SystemClock.elapsedRealtime());
            main.postDelayed(this, 400);
        }
    };

    protected int background() { return 0xffbd24d6; }
    protected int pulseColor() { return 0xffd68f24; }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        if("za.co.edgeswitch.testfixture.EXACT_ACTION".equals(getIntent().getAction()))
            android.util.Log.i("EdgeSwitchFixture","exact-action:"+getIntent().getDataString()+":"+getIntent().getStringExtra("marker"));
        pane = new LinearLayout(this);
        pane.setOrientation(LinearLayout.VERTICAL);
        if (getIntent().getBooleanExtra("keyboard_fixture",false)) {
            if(getActionBar()!=null)getActionBar().hide();
            pane.setPadding(0,Math.round(56*getResources().getDisplayMetrics().density),0,0);
        }
        pane.setBackgroundColor(background());
        pane.setFocusableInTouchMode(true);
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("Window keyboard test");
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                android.util.Log.i("EdgeSwitchFixture", "typed " + s);
            }
            public void afterTextChanged(Editable s) {}
        });
        pane.addView(input, new LinearLayout.LayoutParams(-1, -2));
        TextView label = new TextView(this);
        label.setText("Edge Test App opened");
        pane.addView(label);
        setContentView(pane);
        pane.requestFocus();
        main.post(sample);
    }

    @Override protected void onDestroy() {
        main.removeCallbacks(sample);
        super.onDestroy();
    }
}
