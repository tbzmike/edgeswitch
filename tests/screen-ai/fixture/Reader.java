package za.co.edgeswitch.screenfixture;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class Reader extends Activity {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        String mode=getIntent().getStringExtra("mode");
        if("secure".equals(mode))getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if("web".equals(mode)){
            android.webkit.WebView page=new android.webkit.WebView(this);
            page.getSettings().setJavaScriptEnabled(false);
            page.loadDataWithBaseURL(null,"<html><body><h1>ES WEB ARTICLE</h1><p>The synthetic library opens at noon on Friday.</p><p>Readers can reserve a book at the front desk.</p></body></html>","text/html","utf-8",null);
            setContentView(page);return;
        }
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(20,20,20,20);
        TextView title=new TextView(this);title.setTextSize(24);
        title.setText("secure".equals(mode)?"ES PRIVATE FIXTURE MARKER":
                "password".equals(mode)?"Password confirmation":
                "unlisted".equals(mode)?"ES UNLISTED FOREGROUND MARKER":
                "second".equals(mode)?"ES SECOND FOREGROUND READER":"ES FIRST FOREGROUND READER");
        root.addView(title);
        TextView body=new TextView(this);body.setTextSize(18);
        body.setText("Meeting 2027-02-10\nreader@example.org\nhttps://example.org/news\nTODO: Submit the report");
        root.addView(body);
        if("password".equals(mode)){
            EditText field=new EditText(this);field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
            field.setText("ES DUMMY PASSWORD FIXTURE");root.addView(field);
            root.setFocusableInTouchMode(true);root.requestFocus();
        }
        setContentView(root);
    }
}
