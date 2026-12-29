package za.co.edgeswitch.sidebar;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** A tile is an authenticated-control shortcut, not an unauthenticated master switch. */
public final class AppLockTileService extends TileService {
    @Override public void onStartListening(){
        Tile tile=getQsTile();
        if(tile==null)return;
        tile.setLabel("App Lock");
        if(Build.VERSION.SDK_INT>=29)tile.setSubtitle("Secure controls");
        // Deliberately avoid leaking current protection/suspension state on the lock screen.
        tile.setState(Tile.STATE_INACTIVE);tile.updateTile();
    }
    @Override public void onClick(){
        if(isLocked())unlockAndRun(this::open);else open();
    }
    @SuppressWarnings("deprecation") private void open(){
        Intent intent=AppLockControlsActivity.intent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if(Build.VERSION.SDK_INT>=34){
            startActivityAndCollapse(PendingIntent.getActivity(this,6301,intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        }else startActivityAndCollapse(intent);
    }
}