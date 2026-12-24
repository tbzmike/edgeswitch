package za.co.edgeswitch.testfixture;

import android.app.Activity;
import android.content.Intent;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.util.Log;
import android.view.KeyEvent;
import android.widget.TextView;

/** Silent test session: no music, audio output, network, or recording. */
public final class FixtureMediaActivity extends Activity {
    private MediaSession session;
    private android.media.AudioTrack silence;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        TextView title=new TextView(this);
        title.setText("EdgeSwitch media control fixture");
        setContentView(title);
        session=new MediaSession(this,"EdgeSwitchMediaControlFixture");
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS|MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setCallback(new MediaSession.Callback(){
            @Override public boolean onMediaButtonEvent(Intent event){
                KeyEvent key=event.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
                if(key!=null&&key.getAction()==KeyEvent.ACTION_DOWN)
                    Log.i("EdgeSwitchMedia","key="+key.getKeyCode());
                return true;
            }
        });
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE
                        |PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS)
                .setState(PlaybackState.STATE_PLAYING,0,1f).build());
        session.setActive(true);
        // A silent, active media stream gives Android a real playback UID to route
        // system media buttons to. It produces no sound.
        int samples=1600;
        silence=new android.media.AudioTrack.Builder()
                .setAudioAttributes(new android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_MEDIA).build())
                .setAudioFormat(new android.media.AudioFormat.Builder().setSampleRate(16000)
                        .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(samples*2)
                .setTransferMode(android.media.AudioTrack.MODE_STATIC).build();
        silence.write(new short[samples],0,samples);
        silence.setLoopPoints(0,samples,-1);
        silence.play();
        Log.i("EdgeSwitchMedia","session-active");
    }
    @Override protected void onDestroy(){
        if(silence!=null){silence.release();silence=null;}
        if(session!=null){session.setActive(false);session.release();}
        super.onDestroy();
    }
}
