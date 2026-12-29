package za.co.edgeswitch.sidebar;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;

/** Only a secure settings launcher; no widget background work or sensitive status. */
public final class AppLockWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c,AppWidgetManager manager,int[] ids){
        for(int id:ids){
            RemoteViews view=new RemoteViews(c.getPackageName(),R.layout.app_lock_widget);
            PendingIntent open=PendingIntent.getActivity(c,id,AppLockControlsActivity.intent(c),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            view.setOnClickPendingIntent(R.id.app_lock_widget,open);
            manager.updateAppWidget(id,view);
        }
    }
}