package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.UserManager;
import android.provider.Settings;

final class DeveloperState {
    private DeveloperState() {}
    static boolean enabled(Context c) {
        try {
            UserManager users=c.getSystemService(UserManager.class);
            return users!=null && !users.hasUserRestriction(UserManager.DISALLOW_DEBUGGING_FEATURES)
                    && Settings.Global.getInt(c.getContentResolver(),Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,0)==1;
        } catch (RuntimeException unavailable) {return false;}
    }
}
