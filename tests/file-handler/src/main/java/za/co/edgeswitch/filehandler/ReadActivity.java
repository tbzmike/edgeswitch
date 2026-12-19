package za.co.edgeswitch.filehandler;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

public final class ReadActivity extends Activity {
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        TextView text=new TextView(this);
        text.setPadding(20,100,20,20);
        text.setTextSize(18);
        String result="READ_FAILED: missing URI or unexpected write grant";
        Uri uri=getIntent().getData();
        int unsafeGrants=Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                |Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION;
        if(uri!=null && (getIntent().getFlags()&unsafeGrants)==0
                && checkUriPermission(uri,android.os.Process.myPid(),android.os.Process.myUid(),
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION)!=PackageManager.PERMISSION_GRANTED) {
            try(InputStream in=getContentResolver().openInputStream(uri)) {
                if(in!=null) {
                    ByteArrayOutputStream body=new ByteArrayOutputStream();
                    byte[] buf=new byte[256];
                    int n=in.read(buf);
                    if(n>0)body.write(buf,0,n);
                    result="READ_ONLY_OK\n"+body.toString("UTF-8");
                }
            } catch (Exception error) { result="READ_FAILED: "+error.getClass().getSimpleName()+" "+error.getMessage(); }
        }
        text.setText(result);
        android.widget.LinearLayout layout=new android.widget.LinearLayout(this);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.addView(text);
        android.widget.Button done=new android.widget.Button(this);
        done.setText("Close fixture viewer");
        done.setOnClickListener(v->{setResult(RESULT_OK);finish();});
        layout.addView(done);
        setContentView(layout);
    }
}
