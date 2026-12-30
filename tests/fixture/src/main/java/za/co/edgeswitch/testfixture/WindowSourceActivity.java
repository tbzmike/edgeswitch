package za.co.edgeswitch.testfixture;
import android.app.Activity;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
/** Exact external intents from an actual foreground page; never accesses real user content. */
public final class WindowSourceActivity extends Activity {
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);layout.setPadding(12,100,12,0);
        TextView marker=new TextView(this);
        String page=saved==null?getIntent().getStringExtra("page"):saved.getString("page");
        marker.setText("Original source page: "+page);layout.addView(marker);
        add(layout,"Open exact link",()->startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.jw.org/finder?wtlocale=E&docid=123#section")).addCategory(Intent.CATEGORY_BROWSABLE)
                .setComponent(new ComponentName("za.co.edgeswitch.sidebar","za.co.edgeswitch.sidebar.WebLinkReceiver"))));
        add(layout,"Open link with web referrer",()->startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.jw.org/finder?wtlocale=E&docid=123#section")).addCategory(Intent.CATEGORY_BROWSABLE)
                .putExtra(Intent.EXTRA_REFERRER,Uri.parse("https://example.org/current-page"))
                .setComponent(new ComponentName("za.co.edgeswitch.sidebar","za.co.edgeswitch.sidebar.WebLinkReceiver"))));
        add(layout,"Resolve implicit link",()->startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.jw.org/finder?wtlocale=E&docid=123#section")).addCategory(Intent.CATEGORY_BROWSABLE)
                .putExtra(Intent.EXTRA_REFERRER,Uri.parse("android-app://com.android.chrome"))
                .setPackage("za.co.edgeswitch.sidebar")));
        add(layout,"Open single-task link",()->startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://social.edgeswitch.example/post?id=84#reply")).addCategory(Intent.CATEGORY_BROWSABLE)
                .putExtra(Intent.EXTRA_REFERRER,Uri.parse("https://example.org/current-page"))
                .setComponent(new ComponentName("za.co.edgeswitch.sidebar","za.co.edgeswitch.sidebar.WebLinkReceiver"))));
        add(layout,"Open non-resizable link",()->startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://social.edgeswitch.example/fixed?id=12#reply")).addCategory(Intent.CATEGORY_BROWSABLE)
                .setComponent(new ComponentName("za.co.edgeswitch.sidebar","za.co.edgeswitch.sidebar.WebLinkReceiver"))));
        add(layout,"Open exact file",()->{
            Intent request=new Intent(Intent.ACTION_VIEW).setDataAndType(FixtureFileSender.FILE,FixtureFileSender.MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                .setComponent(new ComponentName("za.co.edgeswitch.sidebar","za.co.edgeswitch.sidebar.OpenWithActivity"));
            request.setClipData(ClipData.newRawUri("Fixture",FixtureFileSender.FILE));
            startActivity(request);
        });
        add(layout,"Share exact text",()->startActivity(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT,"Exact window share content 572")
                .setComponent(new ComponentName("za.co.edgeswitch.sidebar","za.co.edgeswitch.sidebar.ShareWithActivity"))));
        add(layout,"Share exact web link",()->startActivity(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT,"HTTPS://www.jw.org/finder?wtlocale=E&docid=123%2F4#section!")
                .setComponent(new ComponentName("za.co.edgeswitch.sidebar","za.co.edgeswitch.sidebar.ShareWithActivity"))));
        setContentView(layout);
    }
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("page",getIntent().getStringExtra("page"));}
    private void add(LinearLayout root,String title,Runnable action){
        Button b=new Button(this);b.setText(title);b.setOnClickListener(v->action.run());root.addView(b);
    }
}
