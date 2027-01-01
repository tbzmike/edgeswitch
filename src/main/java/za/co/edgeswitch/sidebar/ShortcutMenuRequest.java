package za.co.edgeswitch.sidebar;

import android.app.BroadcastOptions;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;

final class ShortcutMenuRequest {
    interface Reply {void received(int code,Bundle data);}
    private ShortcutMenuRequest() {}
    static void openOrRepair(android.app.Activity screen,SearchAction shortcut) {
        // Android may authorize shell shortcut metadata but deny a shell
        // activity launch under its background-activity rules. A returned
        // startShortcut call is therefore not proof of a foreground launch.
        // Use only the existing authorized launcher bridge or explicit repair.
        if(PulseLinks.publishedId(shortcut.packageName,shortcut.shortcutId())){unavailable(screen,shortcut);return;}
        openViaBridgeOrRepair(screen,shortcut);
    }

    static void unavailable(android.app.Activity screen,SearchAction shortcut) {
        if(screen.isFinishing()||screen.isDestroyed())return;
        if(SearchAction.frozen(screen,shortcut.packageName)){
            android.widget.Toast.makeText(screen,"App is still frozen. Shortcut retained; try again.",
                    android.widget.Toast.LENGTH_SHORT).show();
            screen.finish();
            return;
        }
        if(PulseLinks.publishedId(shortcut.packageName,shortcut.shortcutId())
                &&!PulseLinks.confirmedMissing(screen,shortcut.shortcutId())){
            android.widget.Toast.makeText(screen,"Remote temporarily unavailable. Shortcut retained; try again.",
                    android.widget.Toast.LENGTH_SHORT).show();
            screen.finish();
            return;
        }
        SavedShortcuts.failed(screen,shortcut);
        android.widget.Toast.makeText(screen,shortcut.savedPin?
                "Shortcut unavailable. Hidden from the panel; manage saved pins in Settings.":
                "Shortcut unavailable. Removed from the panel.",android.widget.Toast.LENGTH_SHORT).show();
        screen.finish();
    }

    private static void openViaBridgeOrRepair(android.app.Activity screen,SearchAction shortcut){
        Runnable repair=()->{
            unavailable(screen,shortcut);
        };
        if(SearchAction.frozen(screen,shortcut.packageName)||!shortcut.key.startsWith("shortcut:")||shortcut.shortcutId()==null
                ||!NativeSplitRequest.compatible(screen)){repair.run();return;}
        Handler main=new Handler(android.os.Looper.getMainLooper());
        final boolean[] finished={false};
        Runnable fail=()->{
            if(!finished[0]){finished[0]=true;repair.run();}
        };
        main.postDelayed(fail,3100);
        send(screen,main,shortcut.packageName,shortcut.shortcutId(),(code,data)->{
            if(finished[0])return;
            main.removeCallbacks(fail);
            if(code!=android.app.Activity.RESULT_OK){fail.run();return;}
            finished[0]=true;
            if(!screen.isFinishing()&&!screen.isDestroyed()){
                SavedShortcuts.opened(screen,shortcut);
                AppLaunch.remember(screen,shortcut.key,shortcut.packageName);
                screen.finish();
            }
        });
    }

    static void send(Context c,Handler main,String publisher,String id,Reply reply) {
        long issued=SystemClock.elapsedRealtime();
        try {
            BroadcastOptions options=BroadcastOptions.makeBasic();
            options.setShareIdentityEnabled(true);
            Intent request=new Intent("za.co.edgeswitch.sidebar.action."+(id==null?"LIST_APP_SHORTCUTS":"OPEN_APP_SHORTCUT"))
                    .setPackage(NativeSplitRequest.LAUNCHER).putExtra("publisher",publisher)
                    .putExtra("issued",issued);
            if(id!=null) request.putExtra("id",id);
            c.sendOrderedBroadcast(request,null,options.toBundle(),new BroadcastReceiver() {
                @Override public void onReceive(Context context,Intent ignored) {
                    if(SystemClock.elapsedRealtime()-issued<=3000) reply.received(getResultCode(),getResultExtras(false));
                    else reply.received(0,null);
                }
            },main,0,null,null);
        } catch(RuntimeException unavailable) { reply.received(0,null); }
    }
}
