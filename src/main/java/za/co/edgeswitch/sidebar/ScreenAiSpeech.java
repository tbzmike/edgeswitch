package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/** A transient Android TTS session. No network voice, foreground service or idle engine. */
final class ScreenAiSpeech implements AutoCloseable {
    private final Context app;
    private final Handler main=new Handler(Looper.getMainLooper());
    private TextToSpeech tts;
    private Runnable timeout;
    private int epoch;
    ScreenAiSpeech(Context c){app=c.getApplicationContext();}
    boolean active(){return tts!=null;}
    void speak(String text,Consumer<String> status){
        close();
        if(!ScreenAiController.unlocked(app)||text==null||text.isEmpty()||ScreenAiPrivacy.sensitiveText(text)){
            status.accept("No safe text to read aloud.");return;
        }
        final int id=++epoch;
        status.accept("Opening an installed offline voice…");
        timeout=()->{if(id==epoch){close();status.accept("Offline speech initialization timed out.");}};
        main.postDelayed(timeout,8000);
        try{
            tts=new TextToSpeech(app,code->main.post(()->{
                if(id!=epoch||tts==null)return;
                if(timeout!=null){main.removeCallbacks(timeout);timeout=null;}
                if(code!=TextToSpeech.SUCCESS||!selectOffline()){
                    close();status.accept("No installed offline voice. Choose/install one in Android text-to-speech settings.");return;
                }
                if(!ScreenAiController.unlocked(app)){close();return;}
                tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                List<String> chunks=chunks(text,Math.min(3000,TextToSpeech.getMaxSpeechInputLength()));
                String finalId=id+":"+ (chunks.size()-1);
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                    @Override public void onStart(String utteranceId){}
                    @Override public void onDone(String utteranceId){if(finalId.equals(utteranceId))main.post(()->{
                        if(id==epoch){close();status.accept("Finished reading.");}
                    });}
                    @Override public void onError(String utteranceId){main.post(()->{
                        if(id==epoch){close();status.accept("The installed voice could not read this text.");}
                    });}
                });
                for(int i=0;i<chunks.size();i++){
                    int result=tts.speak(chunks.get(i),i==0?TextToSpeech.QUEUE_FLUSH:TextToSpeech.QUEUE_ADD,null,id+":"+i);
                    if(result!=TextToSpeech.SUCCESS){close();status.accept("The offline voice could not read this text.");return;}
                }
                status.accept("Reading aloud · offline voice");
            }));
        }catch(RuntimeException unavailable){close();status.accept("Android text-to-speech is unavailable.");}
    }
    private boolean selectOffline(){
        try{
            Set<Voice> available=tts.getVoices();
            if(available==null||available.isEmpty())return false;
            Locale preferred=Locale.getDefault();
            List<Voice> voices=new ArrayList<>();
            for(Voice voice:available){
                if(voice==null||voice.isNetworkConnectionRequired()||voice.getFeatures()!=null
                        &&voice.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))continue;
                if(voice.getLocale()!=null&&voice.getLocale().getLanguage().equals(preferred.getLanguage()))voices.add(voice);
            }
            voices.sort(Comparator.comparingInt((Voice voice)->voice.getLocale().equals(preferred)?0:1)
                    .thenComparing(Voice::getName));
            for(Voice voice:voices)if(tts.setVoice(voice)==TextToSpeech.SUCCESS){
                Voice selected=tts.getVoice();
                if(selected!=null&&!selected.isNetworkConnectionRequired()
                        &&(selected.getFeatures()==null||!selected.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)))return true;
            }
        }catch(RuntimeException unavailable){}
        return false;
    }
    private static List<String> chunks(String text,int limit){
        ArrayList<String> result=new ArrayList<>();
        if(limit<1)limit=2000;
        for(int from=0;from<text.length();){
            int to=Math.min(text.length(),from+limit);
            if(to<text.length()){
                int space=text.lastIndexOf(' ',to);
                if(space>from+limit/2)to=space+1;
                if(to<text.length()&&Character.isHighSurrogate(text.charAt(to-1)))to--;
            }
            result.add(text.substring(from,to));from=to;
        }
        return result;
    }
    @Override public void close(){
        epoch++;
        if(timeout!=null){main.removeCallbacks(timeout);timeout=null;}
        if(tts!=null){try{tts.stop();tts.shutdown();}catch(RuntimeException ignored){}tts=null;}
    }
}
