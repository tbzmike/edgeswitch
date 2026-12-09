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
    private android.media.MediaPlayer video;
    private android.view.Surface videoSurface;
    private long videoTimestamp=-1;
    private int videoFrames;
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
            if(video!=null)android.util.Log.i("EdgeSwitchFixture","video-clock "+token+" "
                    +video.getCurrentPosition()+" "+video.isPlaying()+" "+hasWindowFocus()+" "
                    +pane.getWindowVisibility()+" "+getDisplay().getState()+" "+SystemClock.elapsedRealtime());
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
        if(getIntent().getBooleanExtra("screen_off_video",false))addVideo();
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

    private void addVideo(){
        int raw=getResources().getIdentifier("screen_off_fixture","raw",getPackageName());
        if(raw==0)throw new IllegalStateException("No compiled video fixture");
        android.view.TextureView picture=new android.view.TextureView(this);
        pane.addView(picture,new LinearLayout.LayoutParams(-1,0,1f));
        picture.setSurfaceTextureListener(new android.view.TextureView.SurfaceTextureListener(){
            @Override public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture texture,int w,int h){
                videoSurface=new android.view.Surface(texture);
                if(video==null){
                    video=android.media.MediaPlayer.create(FixtureActivity.this,raw);
                    if(video==null)throw new IllegalStateException("Could not decode fixture MP4");
                    video.setLooping(true);
                    video.setSurface(videoSurface);
                    video.start();
                }else video.setSurface(videoSurface);
            }
            @Override public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture t,int w,int h){}
            @Override public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture t){
                if(video!=null)video.setSurface(null);
                if(videoSurface!=null){videoSurface.release();videoSurface=null;}
                return true;
            }
            @Override public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture t){
                long at=t.getTimestamp();
                if(at<=0||at==videoTimestamp)return;
                videoTimestamp=at;
                videoFrames++;
                if(videoFrames%3==0)android.util.Log.i("EdgeSwitchFixture","video "+token+" "
                        +videoFrames+" "+SystemClock.elapsedRealtime());
            }
        });
    }

    @Override protected void onDestroy() {
        main.removeCallbacks(sample);
        if(tone!=null){tone.release();tone=null;}
        if(video!=null){video.release();video=null;}
        if(videoSurface!=null){videoSurface.release();videoSurface=null;}
        super.onDestroy();
    }
}
