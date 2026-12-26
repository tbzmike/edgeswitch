package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.provider.Settings;
import android.widget.Toast;

/** A transparent foreground activity owns the launcher search panel until Android leaves it. */
public final class OpenSearchActivity extends Activity {
    static final String ACTION = "za.co.edgeswitch.sidebar.action.OPEN_SEARCH";
    static final String SESSION_ID = "launcher_search_session";
    static final String SHOW_RECENTS = "show_recents";
    static final LauncherSearchSession SESSION = new LauncherSearchSession();
    private boolean dispatched;
    private long sessionId;

    @Override protected void onPostResume() {
        super.onPostResume();
        if (dispatched) return;
        dispatched = true;
        try {
            KeyguardManager keyguard = getSystemService(KeyguardManager.class);
            if (!ACTION.equals(getIntent().getAction()) || !ManualData.interactive(this)
                    || (keyguard != null && keyguard.isKeyguardLocked())) {
                finish();
                return;
            }
            boolean automatic = getIntent().getBooleanExtra(PixelSwipePolicy.AUTOMATIC, false);
            if (!PixelSwipePolicy.acceptsLaunch(automatic,
                    Ui.prefs(this).getBoolean(PixelSwipePolicy.PREF, true))) {
                finish();
                return;
            }
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this,"Allow display over other apps in EdgeSwitch first.",
                        Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            sessionId = SESSION.begin(this::finish);
            if (sessionId == 0) {
                finish();
                return;
            }
            startForegroundService(new Intent(this,SidebarService.class).setAction(ACTION)
                    .putExtra(SESSION_ID, sessionId)
                    .putExtra(SHOW_RECENTS,getIntent().getBooleanExtra(SHOW_RECENTS,false)));
        } catch (RuntimeException e) {
            Toast.makeText(this,"Could not open EdgeSwitch search.",Toast.LENGTH_SHORT).show();
            leave();
        }
    }

    @Override protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        leave();
    }

    @Override protected void onStop() {
        super.onStop();
        leave();
    }

    @Override protected void onDestroy() {
        SESSION.activityLeft(sessionId);
        super.onDestroy();
    }

    private void leave() {
        SESSION.activityLeft(sessionId);
        sessionId = 0;
        if (!isFinishing()) finish();
    }
}
