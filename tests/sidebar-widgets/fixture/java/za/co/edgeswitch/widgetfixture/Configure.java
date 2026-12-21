package za.co.edgeswitch.widgetfixture;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RemoteViews;

public final class Configure extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        final int id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID);
        if (id <= 0) { finish(); return; }
        Intent answer = new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id);
        setResult(RESULT_CANCELED,answer);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(25,160,25,40);
        Button accept = new Button(this);
        accept.setText("Save proof widget");
        accept.setOnClickListener(v -> {
            RemoteViews display = new RemoteViews(getPackageName(),R.layout.proof_widget);
            display.setTextViewText(R.id.proof,"Active EdgeSwitch proof widget");
            AppWidgetManager.getInstance(this).updateAppWidget(id,display);
            setResult(RESULT_OK,answer);
            finish();
        });
        Button cancel = new Button(this);
        cancel.setText("Cancel proof widget");
        cancel.setOnClickListener(v -> finish());
        root.addView(accept); root.addView(cancel);
        setContentView(root);
    }
}
