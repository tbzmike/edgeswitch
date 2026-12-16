package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowManager;
import android.view.inspector.WindowInspector;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

public final class SidebarIdleInstrumentation extends Instrumentation {
    private static final String HANDLE="EdgeSwitch handle", PANEL="EdgeSwitch panel";
    private Context app;

    @Override public void onCreate(Bundle args){super.onCreate(args);start();}

    @Override public void onStart(){
        app=getTargetContext();
        Bundle report=new Bundle();
        int result=Activity.RESULT_CANCELED;
        try{
            require(SidebarIdle.remaining(30,0,0)==6000,"Use the accelerated test build only");
            require(!Ui.prefs(app).contains(SidebarIdle.PREF),"Expected the default sleep setting on a clean install");
            Ui.prefs(app).edit().putInt(PanelEntrance.PREF,PanelEntrance.NONE).commit();
            battery("unplug");
            battery("set ac 1");
            startActivitySync(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(()->app.startForegroundService(new Intent(app,SidebarService.class)));
            await("handle",()->visible(HANDLE));
            tapHandle();
            await("catalog loaded",()->visible(PANEL)&&ManualData.current.catalog!=null);
            String previous=null;
            for(String source:new String[]{"ac","usb","wireless"}){
                battery("set "+source+" 1");
                if(previous!=null)battery("set "+previous+" 0");
                SystemClock.sleep(6800);
                require(visible(PANEL)&&ManualData.current.catalog!=null,
                        source+" power did not prevent idle sleep");
                previous=source;
            }
            battery("unplug");
            await("idle sleep",()->!visible(PANEL)&&ManualData.current.catalog==null);
            require(visible(HANDLE),"The handle disappeared during sleep");
            require(ManualData.current.contacts==ContactSearch.Index.EMPTY&&ManualData.current.icons==null,
                    "The sidebar held its cached contacts or icon pack during sleep");

            tapHandle();
            await("reload after wake",()->visible(PANEL)&&ManualData.current.catalog!=null);
            tapHandle();
            await("closed sidebar cache released",()->!visible(PANEL)&&ManualData.current.catalog==null);

            runOnMainSync(()->Ui.prefs(app).edit().putInt(SidebarIdle.PREF,0).apply());
            tapHandle();
            await("catalog with sleep disabled",()->visible(PANEL)&&ManualData.current.catalog!=null);
            SystemClock.sleep(6800);
            require(visible(PANEL)&&ManualData.current.catalog!=null,"No sleep still put the sidebar to sleep");
            report.putString("stream","\nPASS: sidebar sleeps and releases caches after any power source is removed; handle stays available, returns on tap, and No sleep keeps it awake.\n");
            result=Activity.RESULT_OK;
        }catch(Throwable failure){
            report.putString("stream",android.util.Log.getStackTraceString(failure));
        } finally {
            try{battery("reset");}catch(Exception ignored){}
            runOnMainSync(()->app.stopService(new Intent(app,SidebarService.class)));
        }
        finish(result,report);
    }

    private void battery(String args) throws java.io.IOException {
        try(android.os.ParcelFileDescriptor fd=getUiAutomation().executeShellCommand("cmd battery "+args);
            java.io.InputStream in=new java.io.FileInputStream(fd.getFileDescriptor())){
            byte[] data=new byte[512];
            while(in.read(data)!=-1){}
        }
    }

    private void tapHandle(){
        runOnMainSync(()->{
            View handle=find(HANDLE);
            require(handle!=null&&handle.performClick(),"Could not tap the handle");
        });
    }

    private boolean visible(String label){
        AtomicBoolean visible=new AtomicBoolean();
        runOnMainSync(()->{
            View root=find(label);
            visible.set(root!=null&&root.isAttachedToWindow());
        });
        return visible.get();
    }

    private static View find(String title){
        for(View view:WindowInspector.getGlobalWindowViews())
            if(view.getLayoutParams() instanceof WindowManager.LayoutParams
                    &&title.contentEquals(((WindowManager.LayoutParams)view.getLayoutParams()).getTitle()))return view;
        return null;
    }

    private static void await(String label,BooleanSupplier condition){
        long until=SystemClock.elapsedRealtime()+16000;
        do{
            if(condition.getAsBoolean())return;
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<until);
        throw new AssertionError("Timed out waiting for "+label);
    }

    private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
