package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;

/** Inert migration for old installations. No detector, prompts, rules or service. */
final class LegacyAppLockRemoval {
    private LegacyAppLockRemoval(){}
    static void retire(Context context){
        SharedPreferences old=context.getSharedPreferences("private_app_lock",Context.MODE_PRIVATE);
        if(old.getBoolean("enabled",false)||old.getBoolean("auto_add_new_apps",false))
            old.edit().putBoolean("enabled",false).putBoolean("auto_add_new_apps",false).commit();
    }
}
