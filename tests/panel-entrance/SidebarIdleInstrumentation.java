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
    private boolean testRealMinute;

    @Override public void onCreate(Bundle args){
        super.onCreate(args);
        testRealMinute=args!=null&&"true".equals(args.getString("realMinute"));
        start();
    }

    @Override public void onStart(){
        app=getTargetContext();
        Bundle report=new Bundle();
        int result=Activity.RESULT_CANCELED;
        try{
            if(testRealMinute){
                verifyRealMinute();
                report.putString("stream","\nPASS: Settings saves 1, 5, and 10 minutes; production sidebar sleeps after a real 60 seconds and wakes from the handle.\n");
            }else{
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
            }
            result=Activity.RESULT_OK;
        }catch(Throwable failure){
            report.putString("stream",android.util.Log.getStackTraceString(failure));
        } finally {
            try{battery("reset");}catch(Exception ignored){}
            runOnMainSync(()->app.stopService(new Intent(app,SidebarService.class)));
        }
        finish(result,report);
    }

    private void verifyRealMinute() throws Exception {
        require(SidebarIdle.remaining(1,0,0)==60_000L,"Expected the production one-minute timer");
        require(!Ui.prefs(app).contains(SidebarIdle.PREF),"Expected the default on a clean install");
        battery("unplug");
        MainActivity activity=(MainActivity)startActivitySync(new Intent(app,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        java.lang.reflect.Field input=MainActivity.class.getDeclaredField("idleSleep");
        input.setAccessible(true);
        android.widget.TextView row=(android.widget.TextView)input.get(activity);
        runOnMainSync(()->require("Idle sleep: 30 minutes".contentEquals(row.getText()),"Default changed"));
        selectSleep(row,2,10,"10 minutes");
        selectSleep(row,1,5,"5 minutes");
        selectSleep(row,0,1,"1 minute");
        runOnMainSync(()->app.startForegroundService(new Intent(app,SidebarService.class)));
        await("handle",()->visible(HANDLE));
        tapHandle();
        long opened=SystemClock.elapsedRealtime();
        await("catalog loaded",()->visible(PANEL)&&ManualData.current.catalog!=null);
        SystemClock.sleep(Math.max(0,opened+55_000L-SystemClock.elapsedRealtime()));
        require(visible(PANEL)&&ManualData.current.catalog!=null,"Panel slept before its minute elapsed");
        await("real minute sleep",()->!visible(PANEL)&&ManualData.current.catalog==null);
        require(SystemClock.elapsedRealtime()-opened>=59_000L,"The panel slept too early");
        require(visible(HANDLE),"Handle disappeared during sleep");
        tapHandle();
        await("reload after the real-minute timer",()->visible(PANEL)&&ManualData.current.catalog!=null);
    }

    private void selectSleep(android.widget.TextView row,int position,int minutes,String label){
        runOnMainSync(()->require(row.performClick(),"Could not open Idle sleep settings"));
        runOnMainSync(()->{
            android.widget.ListView choices=null;
            for(View window:WindowInspector.getGlobalWindowViews()){
                choices=findChoiceList(window);
                if(choices!=null)break;
            }
            require(choices!=null&&label.contentEquals(String.valueOf(choices.getItemAtPosition(position))),
                    "Missing sleep choice: "+label);
            require(choices.performItemClick(choices.getChildAt(position),position,choices.getItemIdAtPosition(position)),
                    "Could not choose "+label);
            require(("Idle sleep: "+label).contentEquals(row.getText()),"Settings did not reflect "+label);
        });
        require(Ui.prefs(app).getInt(SidebarIdle.PREF,-1)==minutes,"Did not save "+label);
    }

    private static android.widget.ListView findChoiceList(View view){
        if(view instanceof android.widget.ListView){
            android.widget.ListView list=(android.widget.ListView)view;
            if(list.getCount()>0&&"1 minute".contentEquals(String.valueOf(list.getItemAtPosition(0))))return list;
        }
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                android.widget.ListView found=findChoiceList(group.getChildAt(i));
                if(found!=null)return found;
            }
        }
        return null;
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
