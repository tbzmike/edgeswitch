package za.co.edgeswitch.sidebar;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;

/** Static one-tap action. No updates while idle and no extra service or polling. */
public final class StartSidebarWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c,AppWidgetManager manager,int[] ids){
        for(int id:ids){
            RemoteViews view=new RemoteViews(c.getPackageName(),R.layout.start_sidebar_widget);
            PendingIntent start=PendingIntent.getActivity(c,id,StartSidebarActivity.intent(c),
                    PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            view.setOnClickPendingIntent(R.id.start_sidebar_widget,start);
            manager.updateAppWidget(id,view);
        }
    }
}
