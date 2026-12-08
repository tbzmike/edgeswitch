package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.os.Bundle;

/** Launcher shortcuts can open a review, never change package state directly. */
public final class FreezerShortcutEntryActivity extends Activity {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        FreezerBulkAction action=FreezerBulkAction.fromAction(getIntent().getAction());
        if(state==null&&action!=null)startActivity(AutoFreezeActivity.bulkIntent(this,action));
        finish();
    }
}
