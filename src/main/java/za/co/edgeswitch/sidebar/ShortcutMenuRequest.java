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
        // Published shortcuts are not user pins. Use Android's normal shortcut
        // API via already-authorized shell access before offering any repair UI.
        if(shortcut.key.startsWith("shortcut:")&&PlatformPublisherShortcuts.valid(shortcut.packageName,shortcut.shortcutId())
                &&android.os.Process.myUid()/100000==0
                &&(ShizukuEnable.allowed()||Ui.prefs(screen).getBoolean(AppLaunch.ROOT_OPT_IN,false))){
            Context app=screen.getApplicationContext();
            java.util.function.BooleanSupplier active=()->!screen.isFinishing()&&!screen.isDestroyed()
                    &&ManualData.interactive(app);
            new Thread(()->{
                boolean opened=false;
                try{
                    if(active.getAsBoolean()&&ShizukuEnable.allowed()){
                        try(ShizukuRecents access=new ShizukuRecents(app,"publisher_launch")){
                            opened=access.openPublisherShortcut(shortcut.packageName,shortcut.shortcutId(),4500,active);
                        }
                    }
                    if(!opened&&active.getAsBoolean())
                        opened=PlatformPublisherShortcuts.openWithRoot(app,shortcut.packageName,shortcut.shortcutId(),false);
                }catch(InterruptedException stopped){Thread.currentThread().interrupt();return;}
                catch(RuntimeException unavailable){}
                boolean ok=opened;
                screen.runOnUiThread(()->{
                    if(screen.isFinishing()||screen.isDestroyed())return;
                    if(ok){AppLaunch.remember(screen,shortcut.key,shortcut.packageName);screen.finish();}
                    else openViaBridgeOrRepair(screen,shortcut);
                });
            },"EdgeSwitch exact publisher shortcut").start();
            return;
        }
        openViaBridgeOrRepair(screen,shortcut);
    }

    private static void openViaBridgeOrRepair(android.app.Activity screen,SearchAction shortcut){
        Runnable repair=()->{
            if(screen.isFinishing()||screen.isDestroyed())return;
            screen.startActivity(ShortcutCaptureActivity.repairIntent(screen,shortcut.key));
            screen.finish();
        };
        if(!shortcut.key.startsWith("shortcut:")||shortcut.shortcutId()==null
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
