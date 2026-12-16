package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowManager;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

public final class RunningRecentsInstrumentation extends Instrumentation {
    private static final String LABEL="EdgeSwitch handle";
    private Context app;

    @Override public void onCreate(Bundle args){super.onCreate(args);start();}

    @Override public void onStart(){
        app=getTargetContext();
        Bundle report=new Bundle();
        int result=Activity.RESULT_CANCELED;
        try{
            Ui.prefs(app).edit().putBoolean(Ui.COMPACT_PANEL,true)
                    .putInt("tab",1).putInt(PanelEntrance.PREF,PanelEntrance.NONE).commit();
            startActivitySync(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(()->app.startForegroundService(new Intent(app,SidebarService.class)));
            View handle=waitForHandle();
            runOnMainSync(()->{
                try{verify(handle);}
                catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
            });
            report.putString("stream","\nPASS: running count groups green dots in both panel modes and restores the original timeline.\n");
            result=Activity.RESULT_OK;
        }catch(Throwable failure){
            report.putString("stream",android.util.Log.getStackTraceString(failure));
        }finally{
            runOnMainSync(()->app.stopService(new Intent(app,SidebarService.class)));
        }
        finish(result,report);
    }

    private void verify(View handle) throws ReflectiveOperationException {
        List<SidebarService.Entry> timeline=Arrays.asList(
                entry("demo.other","Recent","Recent",false),
                entry("demo.first","First","First green",false),
                entry("demo.second","Other","Other",false),
                entry("demo.last","Last","Second green",false),
                entry("demo.first","Alias","Duplicate",false),
                entry("demo.frozen","Frozen","Frozen",true));
        List<String> keys=new ArrayList<>();
        for(SidebarService.Entry entry:timeline)keys.add(entry.key);
        Ui.prefs(app).edit().putString("recent",AppOrder.encode(keys)).apply();
        ManualData.current=new ManualData.Snapshot(new SidebarService.Catalog(timeline,
                Collections.emptyMap(),Collections.emptyList(),Collections.emptyList(),false),
                ContactSearch.Index.EMPTY,"",null);

        require(handle.performClick(),"Could not open the real sidebar");
        View panel=find("EdgeSwitch panel");
        require(panel!=null,"Panel missing");
        Object service=get(panel,"this$0");
        Ui.prefs(app).edit().putBoolean(RecentTaskSnapshot.ROOT_ALLOWED,true).apply();
        // Inject the provider's result without starting a privileged task reader in this fixture.
        ((Handler)get(service,"main")).removeCallbacks((Runnable)get(service,"recentTaskRefresh"));
        set(service,"watchingRecentTasks",false);
        set(service,"recentSnapshotKnown",true);
        Map<String,Integer> live=new java.util.HashMap<>();
        live.put("demo.first",RecentTaskState.IN_MEMORY);
        live.put("demo.last",RecentTaskState.FOREGROUND);
        live.put("demo.frozen",RecentTaskState.IN_MEMORY);
        set(service,"recentTasks",live);
        ListView list=(ListView)get(service,"list");
        invoke(list.getAdapter(),"updateRunningOrder");
        invoke(service,"updateRecentSummary");
        TextView count=(TextView)get(service,"recentSummary");
        List<String> original=Arrays.asList("Recent","First green","Other","Second green","Duplicate","Frozen");
        List<String> grouped=Arrays.asList("First green","Second green","Recent","Other","Duplicate","Frozen");
        checkRows(list,original);
        require("2 apps running".contentEquals(count.getText()),"Count did not match the green-dot rows");
        require(count.performClick(),"Running count did not accept the first tap");
        checkRows(list,grouped);
        require(count.getText().toString().contains("Running first"),"Sorting state was not displayed");

        Ui.prefs(app).edit().putBoolean(Ui.COMPACT_PANEL,false).apply();
        ((Handler)get(service,"main")).removeCallbacks((Runnable)get(service,"recentTaskRefresh"));
        checkRows(list,grouped);
        require(count.performClick(),"Running count did not accept the second tap");
        checkRows(list,original);
        require(count.performClick(),"Running count did not toggle in full mode");
        checkRows(list,grouped);
        live.remove("demo.first");
        invoke(list.getAdapter(),"updateRunningOrder");
        checkRows(list,Arrays.asList("Second green","Recent","First green","Other","Duplicate","Frozen"));
    }

    private static SidebarService.Entry entry(String pkg,String activity,String label,boolean disabled){
        return new SidebarService.Entry(new ComponentName(pkg,pkg+"."+activity),label,disabled);
    }

    private static void checkRows(ListView list,List<String> expected){
        List<String> shown=new ArrayList<>();
        for(int i=0;i<list.getAdapter().getCount();i++)
            shown.add(((SidebarService.Entry)list.getAdapter().getItem(i)).label);
        require(expected.equals(shown),"Expected "+expected+", saw "+shown);
    }

    private static Object get(Object owner,String name) throws ReflectiveOperationException {
        Field field=owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    private static void set(Object owner,String name,Object value) throws ReflectiveOperationException {
        Field field=owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(owner,value);
    }

    private static void invoke(Object owner,String name) throws ReflectiveOperationException {
        Method method=owner.getClass().getDeclaredMethod(name);
        method.setAccessible(true);
        method.invoke(owner);
    }

    private View waitForHandle(){
        long until=SystemClock.elapsedRealtime()+10000;
        AtomicReference<View> found=new AtomicReference<>();
        while(SystemClock.elapsedRealtime()<until){
            runOnMainSync(()->found.set(find(LABEL)));
            if(found.get()!=null)return found.get();
            SystemClock.sleep(100);
        }
        throw new AssertionError("Handle unavailable");
    }

    private static View find(String title){
        for(View view:WindowInspector.getGlobalWindowViews())
            if(view.getLayoutParams() instanceof WindowManager.LayoutParams
                    &&title.contentEquals(((WindowManager.LayoutParams)view.getLayoutParams()).getTitle()))return view;
        return null;
    }

    private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
