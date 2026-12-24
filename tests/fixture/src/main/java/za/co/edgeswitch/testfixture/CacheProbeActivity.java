package za.co.edgeswitch.testfixture;
import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
import java.io.*;
import java.nio.charset.StandardCharsets;
/** A disposable app fixture, never a real Google package. */
public final class CacheProbeActivity extends Activity {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        try{
            write(new File(getCacheDir(),"maintenance-cache"),"cache");
            write(new File(getFilesDir(),"maintenance-data"),"persistent data");
            if(!getSharedPreferences("maintenance-sentinel",0).edit().putString("keep","persistent preference").commit())
                throw new IOException("Could not write preferences");
            TextView text=new TextView(this);text.setText("CACHE_FIXTURE_READY");setContentView(text);
        }catch(IOException fail){throw new IllegalStateException(fail);}
    }
    private void write(File f,String value)throws IOException{
        try(FileOutputStream out=new FileOutputStream(f)){out.write(value.getBytes(StandardCharsets.UTF_8));}
    }
}
