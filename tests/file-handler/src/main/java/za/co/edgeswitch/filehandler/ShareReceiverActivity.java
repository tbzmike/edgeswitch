package za.co.edgeswitch.filehandler;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

public final class ShareReceiverActivity extends Activity {
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        // Only ordinary launcher fixture redirects. Exact SEND/VIEW routes retain
        // their established receiver behavior and grants.
        if(Intent.ACTION_MAIN.equals(getIntent().getAction())&&getIntent().hasCategory(Intent.CATEGORY_LAUNCHER)){
            startActivity(new Intent(this,RedirectDestinationActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
            finish();return;
        }
        TextView title=new TextView(this);
        title.setPadding(24,110,24,24);
        title.setTextSize(18);
        title.setText(result());
        setContentView(title);
    }
    private String result(){
        Intent share=getIntent();
        int forbidden=Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                |Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION;
        if((share.getFlags()&forbidden)!=0)return "SHARE_FAILED unexpected flags";
        ArrayList<Uri> streams=new ArrayList<>();
        if(Intent.ACTION_SEND_MULTIPLE.equals(share.getAction())){
            ArrayList<Uri> supplied=share.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if(supplied==null)return "SHARE_FAILED missing attachments";
            streams.addAll(supplied);
        }else if(share.hasExtra(Intent.EXTRA_STREAM))streams.add(share.getParcelableExtra(Intent.EXTRA_STREAM));
        StringBuilder out=new StringBuilder("SHARE_OK ").append(streams.size()).append("\n")
                .append(share.getStringExtra(Intent.EXTRA_TEXT));
        for(Uri uri:streams){
            if(uri==null||checkUriPermission(uri,android.os.Process.myPid(),android.os.Process.myUid(),
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==PackageManager.PERMISSION_GRANTED)
                return "SHARE_FAILED unexpected write grant";
            try(InputStream stream=getContentResolver().openInputStream(uri)){
                byte[] buffer=new byte[256];
                int n=stream==null?-1:stream.read(buffer);
                if(n<0)return "SHARE_FAILED empty attachment";
                out.append("\n").append(new String(buffer,0,n,StandardCharsets.UTF_8));
            }catch(Exception e){return "SHARE_FAILED "+e.getClass().getSimpleName()+" "+e.getMessage();}
        }
        return out.toString();
    }
}
