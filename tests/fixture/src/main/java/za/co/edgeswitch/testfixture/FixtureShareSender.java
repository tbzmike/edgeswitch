package za.co.edgeswitch.testfixture;

import android.app.Activity;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import java.util.ArrayList;
import java.util.Arrays;

public final class FixtureShareSender extends Activity {
    static final Uri SECOND=Uri.parse("content://za.co.edgeswitch.testfixture.sendfile/sample/second.pdf");
    static final Uri VIDEO=Uri.parse("content://za.co.edgeswitch.testfixture.sendfile/sample/video.mp4");
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        if(b!=null)return;
        String mode=getIntent().getStringExtra("mode");
        String example="jw-link".equals(mode)?"See this: (https://www.jw.org/finder?wtlocale=E&docid=123)."
                :"web-link".equals(mode)?"Try www.example.org/story."
                :"multi-link".equals(mode)?"https://www.jw.org/finder?srcid=demo and https://www.facebook.com/watch/?v=123"
                :"link".equals(mode)?"https://example.org/example":null;
        boolean plain="text".equals(mode)||example!=null,multiple="multiple".equals(mode);
        Uri attachment="video-mislabeled".equals(mode)?VIDEO:FixtureFileSender.FILE;
        Intent share=new Intent(multiple?Intent.ACTION_SEND_MULTIPLE:Intent.ACTION_SEND)
                .setType(plain?"text/plain":FixtureFileSender.MIME)
                .putExtra(Intent.EXTRA_TEXT,example!=null?example:plain?"Original shared text":"Synthetic attachment note");
        if(!plain){
            ClipData clip=ClipData.newRawUri("Test attachment",attachment);
            if(multiple){
                clip.addItem(new ClipData.Item(SECOND));
                share.putParcelableArrayListExtra(Intent.EXTRA_STREAM,
                        new ArrayList<>(Arrays.asList(FixtureFileSender.FILE,SECOND)));
            }else share.putExtra(Intent.EXTRA_STREAM,attachment);
            share.setClipData(clip);
            if(!"no-grant".equals(mode))share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    |Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        }
        if("chooser".equals(mode))startActivity(Intent.createChooser(share,"Share fixture attachment"));
        else startActivity(share.setComponent(new ComponentName(
                "za.co.edgeswitch.sidebar","za.co.edgeswitch.sidebar.ShareWithActivity")));
        finish();
    }
}
