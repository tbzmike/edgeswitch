package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/** Initiate an exact, user-selected saved launch from the foreground. */
public final class SavedShortcutLaunchActivity extends Activity {
    static final String KEY="saved_shortcut_key";
    private boolean handled;
    static Intent intent(Context c,String key) {
        return new Intent(c,SavedShortcutLaunchActivity.class).putExtra(KEY,key)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @Override protected void onPostResume() {
        super.onPostResume();
        // A translucent activity may resume without a focus callback.
        getWindow().getDecorView().post(this::launch);
    }

    private void launch() {
        if(handled||isFinishing()||isDestroyed()) return;
        String key=getIntent().getStringExtra(KEY);
        SearchAction shortcut=key==null?null:SavedShortcuts.find(this,key);
        if(shortcut==null) { finish();return; }
        if(!SearchAction.frozen(this,shortcut.packageName)&&!shortcut.contact
                &&AppLockController.intercept(this,shortcut.packageName,AppLockController.componentClass(this,shortcut),
                        this::launch,this::finish))return;
        handled=true;
        try {
            if(SearchAction.frozen(this,shortcut.packageName)) {
                startActivity(EnableActivity.forShortcut(this,key,FloatActivity.NORMAL));
            } else if(shortcut.open(this)) {
                AppLaunch.remember(this,key,shortcut.packageName);
            } else {
                ShortcutMenuRequest.openOrRepair(this,shortcut);
                return;
            }
        } catch(RuntimeException unavailable) {
            ShortcutMenuRequest.openOrRepair(this,shortcut);
            return;
        }
        finish();
    }
}
