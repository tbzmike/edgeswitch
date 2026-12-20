package za.co.edgeswitch.testfixture;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

/** Synthetic external sender for the Android chooser workflow. Never accesses device files. */
public final class FixtureFileSender extends Activity {
    static final Uri FILE=Uri.parse("content://za.co.edgeswitch.testfixture.sendfile/sample/report.pdf");
    static final String MIME="application/vnd.edgeswitch.fixture.pdf";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if(state!=null)return;
        Intent view=new Intent(Intent.ACTION_VIEW).setDataAndType(FILE,MIME);
        view.setClipData(ClipData.newRawUri("Fixture report",FILE));
        String mode=getIntent().getStringExtra("mode");
        if("external-web".equals(mode)){
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://store.edgeswitch.example/product/default-browser?q=exact&second=value#details"))
                    .addCategory(Intent.CATEGORY_BROWSABLE));
            finish();
            return;
        }
        if(!"no-grant".equals(mode))view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                |Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if("wildcard".equals(mode))view.setDataAndType(FILE,"*/*");
        if("existing-grant".equals(mode)){
            grantUriPermission("za.co.edgeswitch.sidebar",FILE,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            view.setFlags(0);
        }
        // Exercise the system chooser once, then use an explicit resolved target
        // to exercise re-entry and permission errors independent of chooser history.
        if("chooser".equals(mode))startActivity(Intent.createChooser(view,"Open fixture report with"));
        else startActivity(view.setComponent(new android.content.ComponentName(
                "za.co.edgeswitch.sidebar","za.co.edgeswitch.sidebar.OpenWithActivity")));
        finish();
    }
}
