package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

/** Exercises the real SidebarService screen receiver with real emulator sleep and wake. */
public final class CountdownInstrumentation extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        Context app=getTargetContext().getApplicationContext();
        try {
            shell("svc power stayon false");
            shell("input keyevent KEYCODE_WAKEUP");
            shell("wm dismiss-keyguard");
            startActivitySync(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            java.lang.reflect.Field armed=AutoFreeze.class.getDeclaredField("ARMED");
            armed.setAccessible(true);
            AtomicLong start=(AtomicLong)armed.get(null);
            runOnMainSync(()->{
                AutoFreeze.prefs(app).edit().putInt(AutoFreeze.DELAY,1).apply();
                AutoFreeze.save(app,Collections.singleton("test.uninstalled.placeholder"));
                app.startForegroundService(new Intent(app,SidebarService.class));
            });
            waitFor("sidebar running",()->SidebarService.running);
            require(ManualData.interactive(app)&&start.get()==-1,"An on-screen start must not arm a countdown");
            final long beforeFirst=SystemClock.elapsedRealtime();
            shell("input keyevent KEYCODE_SLEEP");
            waitFor("first screen off armed",()->!ManualData.interactive(app)&&start.get()>=beforeFirst);
            long first=start.get();
            shell("input keyevent KEYCODE_WAKEUP");
            waitFor("screen on canceled",()->ManualData.interactive(app)&&start.get()==-1);
            SystemClock.sleep(2200);
            require(start.get()==-1,"Countdown continued while screen was on");
            final long beforeSecond=SystemClock.elapsedRealtime();
            shell("input keyevent KEYCODE_SLEEP");
            waitFor("second screen off armed",()->!ManualData.interactive(app)&&start.get()>=beforeSecond);
            long second=start.get();
            require(second>first,"Original off-time was reused");
            require(!AutoFreezePolicy.due(1,second,second+59999,false)
                &&AutoFreezePolicy.due(1,second,second+60000,false),"Second countdown must use the full delay");
            shell("input keyevent KEYCODE_WAKEUP");
            waitFor("second wake canceled",()->ManualData.interactive(app)&&start.get()==-1);
            result.putString("stream","\nPASS: real screen off arms; wake cancels; next screen off restarts the entire delay.\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable e){
            result.putString("stream","\n"+android.util.Log.getStackTraceString(e)+"\n");
            finish(Activity.RESULT_CANCELED,result);
        }finally{
            try{shell("input keyevent KEYCODE_WAKEUP");}catch(Exception ignored){}
            app.stopService(new Intent(app,SidebarService.class));
        }
    }
    private void shell(String cmd)throws Exception {
        try(ParcelFileDescriptor.AutoCloseInputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(cmd))){
            byte[] b=new byte[1024];while(in.read(b)!=-1){}
        }
    }
    private static void require(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static void waitFor(String description,BooleanSupplier condition){
        long end=SystemClock.elapsedRealtime()+7000;
        do{if(condition.getAsBoolean())return;SystemClock.sleep(150);}while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError(description);
    }
}
