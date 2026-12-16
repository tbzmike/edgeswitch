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
    private android.media.AudioTrack tone;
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
            if(tone!=null)android.util.Log.i("EdgeSwitchFixture","audio "+token+" "
                    +tone.getPlaybackHeadPosition()+" "+SystemClock.elapsedRealtime());
            main.postDelayed(this, 400);
        }
    };

    protected int background() { return 0xffbd24d6; }
    protected int pulseColor() { return 0xffd68f24; }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        if("za.co.edgeswitch.testfixture.PUBLISH_SHORTCUT".equals(getIntent().getAction())){
            android.content.Intent route=new android.content.Intent("za.co.edgeswitch.testfixture.OPEN_PRIVATE")
                    .setClass(this,PrivateShortcutActivity.class).putExtra("marker","dynamic-private");
            android.content.pm.ShortcutInfo shortcut=new android.content.pm.ShortcutInfo.Builder(this,"fixture-feed")
                    .setShortLabel("Feedmarker")
                    .setActivity(new android.content.ComponentName(this,FixtureActivity.class))
                    .setIntent(route).build();
            getSystemService(android.content.pm.ShortcutManager.class)
                    .setDynamicShortcuts(java.util.Collections.singletonList(shortcut));
        }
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
        if (getClass() == FixtureActivity.class) {
            android.widget.Button child = new android.widget.Button(this);
            child.setText("Open child window");
            child.setOnClickListener(view -> {
                android.content.Intent next = new android.content.Intent(this, SecondActivity.class)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                Bundle options = android.app.ActivityOptions.makeBasic().toBundle();
                options.putInt("android.activity.windowingMode", 1);
                startActivity(next, options);
            });
            pane.addView(child);
        }
        setContentView(pane);
        pane.requestFocus();
        if(getIntent().getBooleanExtra("screen_off_audio",false)){
            int rate=48000;
            short[] waveform=new short[rate/10];
            for(int i=0;i<waveform.length;i++)waveform[i]=(short)(500*Math.sin(i*2*Math.PI*440/rate));
            tone=new android.media.AudioTrack.Builder()
                    .setAudioAttributes(new android.media.AudioAttributes.Builder()
                             .setUsage(android.media.AudioAttributes.USAGE_MEDIA).build())
                    .setAudioFormat(new android.media.AudioFormat.Builder().setSampleRate(rate)
                             .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO)
                             .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(waveform.length*2)
                    .setTransferMode(android.media.AudioTrack.MODE_STATIC).build();
            tone.write(waveform,0,waveform.length);
            tone.setLoopPoints(0,waveform.length,-1);
            tone.play();
        }
        main.post(sample);
    }

    @Override protected void onDestroy() {
        main.removeCallbacks(sample);
        if(tone!=null){tone.release();tone=null;}
        super.onDestroy();
    }
}
