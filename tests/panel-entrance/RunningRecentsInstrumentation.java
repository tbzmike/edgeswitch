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
            verifyFreezeSettings();
            verifySettingsRollback();
            startActivitySync(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(()->app.startForegroundService(new Intent(app,SidebarService.class)));
            View handle=waitForHandle();
            AtomicReference<Throwable> error=new AtomicReference<>();
            runOnMainSync(()->{
                try{verify(handle);verifyRunningTab(handle);verifyBluetoothProfile(handle);}
                catch(Throwable failure){error.set(failure);}
            });
            if(error.get()!=null)throw new AssertionError(error.get());
            report.putString("stream","\nPASS: running count groups green dots in both panel modes and restores the original timeline.\nPASS: Running tab tracks background apps and restores the last tab.\nPASS: Compact Running appears and disappears, and both panel modes share the auto-links toggle.\nPASS: the green dot shows the attributed last Auto Freeze decision without inspecting another package.\nPASS: Freeze controls settings toggle, retain preferences and clear the recorded report.\nPASS: Bluetooth profile reorders the actual Compact and full panels and restores the original layout without changing packages.\nPASS: Settings rollback previews exact sleep values, rejects stale confirmations, and restores a supported setting once.\n");
            result=Activity.RESULT_OK;
        }catch(Throwable failure){
            report.putString("stream",android.util.Log.getStackTraceString(failure));
        }finally{
            runOnMainSync(()->app.stopService(new Intent(app,SidebarService.class)));
        }
        finish(result,report);
    }

    private void verifyFreezeSettings(){
        Activity activity=startActivitySync(new Intent(app,AutoFreezeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        AtomicReference<Throwable> error=new AtomicReference<>();
        runOnMainSync(()->{
            try{
                View control=findLabel(activity.getWindow().getDecorView(),"Freeze controls");
                require(control!=null&&control.performClick(),"Freeze controls was not in Auto Freeze settings");
            }catch(Throwable failure){error.set(failure);}
        });
        if(error.get()!=null)throw new AssertionError(error.get());
        runOnMainSync(()->{
            try{
                android.widget.Switch use=(android.widget.Switch)findGlobalLabel("Use once");
                android.widget.Switch ask=(android.widget.Switch)findGlobalLabel("Ask before refreezing");
                android.widget.Switch undo=(android.widget.Switch)findGlobalLabel("Undo Freeze All");
                android.widget.Switch review=(android.widget.Switch)findGlobalLabel("Review apps before restoring");
                android.widget.Switch reasons=(android.widget.Switch)findGlobalLabel("Freeze explanations");
                android.widget.Switch dot=(android.widget.Switch)findGlobalLabel("Show on green-dot hold");
                require(use!=null&&ask!=null&&undo!=null&&review!=null&&reasons!=null&&dot!=null,
                        "Freeze controls switches missing");
                require(use.isChecked()&&ask.isChecked()&&undo.isChecked()&&review.isChecked()&&reasons.isChecked()
                        &&dot.isChecked(),"Default protection and review options must be on");
                use.setChecked(false);undo.setChecked(false);reasons.setChecked(false);
                require(!FreezeControls.useOnceEnabled(app)&&!FreezeControls.undoEnabled(app)
                        &&!FreezeControls.reasonsEnabled(app)&&!ask.isEnabled()&&!review.isEnabled()&&!dot.isEnabled(),
                        "Turning off a feature did not disable its dependent controls");
                use.setChecked(true);undo.setChecked(true);reasons.setChecked(true);
                ask.setChecked(false);review.setChecked(false);dot.setChecked(false);
                require(!FreezeControls.askEnd(app)&&!FreezeControls.reviewUndo(app)&&!FreezeControls.greenDot(app),
                        "The independent options did not persist");
                ask.setChecked(true);review.setChecked(true);dot.setChecked(true);
                FreezeRunReport.Run report=new FreezeRunReport.Run(app,Arrays.asList("com.android.settings"));
                report.record("com.android.settings",FreezeRunReport.Decision.CHARGING);report.save(app);
                require(AutoFreeze.prefs(app).contains(FreezeRunReport.KEY),"Expected a recorded report");
                View clear=findGlobalLabel("Clear last reason report");
                require(clear!=null&&clear.performClick()&&!AutoFreeze.prefs(app).contains(FreezeRunReport.KEY),
                        "Clear last reason report did not clear the stored app record");
                // Simulate an in-flight write: clearing the report also rejects old writes.
                report.save(app);
                require(!AutoFreeze.prefs(app).contains(FreezeRunReport.KEY),"An old write restored the deleted report");
                View done=findGlobalLabel("Done");
                if(done!=null)done.performClick();
                activity.finish();
            }catch(Throwable failure){error.set(failure);}
        });
        if(error.get()!=null)throw new AssertionError(error.get());
    }

    private void verifySettingsRollback() throws ReflectiveOperationException{
        Ui.prefs(app).edit().putInt(SidebarIdle.PREF,30).remove(SettingsRollback.RECORD).commit();
        Activity activity=startActivitySync(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        View idle=(View)get(activity,"idleSleep");
        View undo=findLabel(activity.getWindow().getDecorView(),"Undo last settings change");
        require(undo!=null,"Undo last settings change entry not found");
        checkedMain(()->require(idle.performClick(),"Idle sleep did not open"));
        chooseIdle(7,"45 minutes");
        require(Ui.prefs(app).getInt(SidebarIdle.PREF,0)==45,"New sleep delay not saved");
        checkedMain(()->require(undo.performClick(),"Undo did not open"));
        checkedMain(()->{
            require(anyWindowContains("Current: 45 minutes")&&anyWindowContains("Restore: 30 minutes"),"Undo showed the wrong settings values");
            View cancel=findGlobalLabel("Cancel");
            require(cancel!=null&&cancel.performClick(),"Undo confirmation could not be canceled");
        });
        require(Ui.prefs(app).getInt(SidebarIdle.PREF,0)==45,"Cancel modified the setting");
        checkedMain(()->require(undo.performClick(),"Undo did not reopen"));
        checkedMain(()->{
            Ui.prefs(app).edit().putInt(SidebarIdle.PREF,20).commit();
            View restore=findGlobalLabel("Restore");
            require(restore!=null&&restore.performClick(),"Restore button missing");
        });
        require(Ui.prefs(app).getInt(SidebarIdle.PREF,0)==20,"Rollback overwrote a newer setting");

        checkedMain(()->require(idle.performClick(),"Idle sleep did not reopen"));
        chooseIdle(7,"45 minutes");
        checkedMain(()->require(undo.performClick(),"Fresh rollback did not open"));
        checkedMain(()->{
            require(anyWindowContains("Restore: 20 minutes"),"Latest rollback did not retain the previous value");
            View restore=findGlobalLabel("Restore");
            require(restore!=null&&restore.performClick(),"Fresh Restore button missing");
        });
        require(Ui.prefs(app).getInt(SidebarIdle.PREF,0)==20&&!Ui.prefs(app).contains(SettingsRollback.RECORD),
                "Rollback did not restore 20 minutes exactly once");
        Ui.prefs(app).edit().putInt(SidebarIdle.PREF,30).commit();
    }

    private void chooseIdle(int position,String label){
        checkedMain(()->{
            for(View window:WindowInspector.getGlobalWindowViews()){
                ListView list=findChoice(window,position,label);
                if(list==null)continue;
                require(list.performItemClick(list.getChildAt(position-list.getFirstVisiblePosition()),position,list.getItemIdAtPosition(position)),
                        "Could not select "+label);
                return;
            }
            throw new AssertionError("Idle sleep choice missing: "+label);
        });
    }

    private static ListView findChoice(View v,int position,String label){
        if(v instanceof ListView){
            ListView list=(ListView)v;
            if(list.getCount()>position&&label.contentEquals(String.valueOf(list.getItemAtPosition(position))))return list;
        }
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++){
                ListView test=findChoice(group.getChildAt(i),position,label);
                if(test!=null)return test;
            }
        }
        return null;
    }
    private boolean anyWindowContains(String text){
        for(View v:WindowInspector.getGlobalWindowViews())if(containsText(v,text))return true;
        return false;
    }
    private void checkedMain(Runnable call){
        AtomicReference<Throwable> result=new AtomicReference<>();
        runOnMainSync(()->{try{call.run();}catch(Throwable failure){result.set(failure);}});
        if(result.get()!=null)throw new AssertionError(result.get());
    }

    private static View findGlobalLabel(String text){
        for(View window:WindowInspector.getGlobalWindowViews()){
            View found=findLabel(window,text);
            if(found!=null)return found;
        }
        return null;
    }
    private static View findLabel(View v,String text){
        if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup g=(android.view.ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){View found=findLabel(g.getChildAt(i),text);if(found!=null)return found;}
        }
        return null;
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

    private void verifyRunningTab(View handle) throws ReflectiveOperationException{
        Object service=get(find("EdgeSwitch panel"),"this$0");
        invoke(service,"closePanel");
        String target="za.co.edgeswitch.testfixture";
        List<SidebarService.Entry> catalog=Arrays.asList(
                entry(target,"Main","Fixture app",false),
                entry(target,"Alias","Fixture alias",false),
                entry("com.android.settings","Settings","Settings app",false),
                entry("demo.notinstalled","Gone","Gone app",false));
        Ui.prefs(app).edit().putInt("tab",1).putString("recent",AppOrder.encode(Arrays.asList(catalog.get(2).key)))
                .putBoolean(Ui.KEYBOARD_ON_LAUNCH,false).apply();
        ManualData.current=new ManualData.Snapshot(new SidebarService.Catalog(catalog,
                Collections.emptyMap(),Collections.emptyList(),Collections.emptyList(),false),
                ContactSearch.Index.EMPTY,"",null);
        require(handle.performClick(),"Failed to reopen panel");
        TextView running=(TextView)get(service,"runningTab");
        TextView recent=(TextView)get(service,"recentTab");
        ListView list=(ListView)get(service,"list");
        require(running.getVisibility()==View.GONE&&recent.isSelected(),"Running tab was advertised before verification");
        Map<String,Integer> live=new java.util.HashMap<>();
        live.put(target,RecentTaskState.IN_MEMORY);
        live.put("com.android.settings",RecentTaskState.FOREGROUND);
        live.put("demo.notinstalled",RecentTaskState.IN_MEMORY);
        applySnapshot(service,live);
        require(running.getVisibility()==View.VISIBLE,"Running tab did not appear");
        require(running.getParent()==recent.getParent()&&
                ((android.view.ViewGroup)running.getParent()).indexOfChild(running)
                ==((android.view.ViewGroup)recent.getParent()).indexOfChild(recent)+1,"Running tab is not next to Recent");
        require(running.performClick()&&running.isSelected(),"Could not select Running tab");
        checkRows(list,Arrays.asList("Fixture app"));
        FreezeRunReport.Run decisions=new FreezeRunReport.Run(app,Arrays.asList(target,"com.android.settings"));
        decisions.record(target,FreezeRunReport.Decision.NOTIFICATION);
        decisions.blockRemaining(FreezeRunReport.Decision.CHARGING);
        decisions.save(app);
        require(FreezeRunReport.explain(app,"com.android.settings").contains("Charging protection"),
                "Global outcome did not reach an otherwise unchecked app");
        require(!FreezeRunReport.explain(app,"demo.notinstalled").contains("Charging"),
                "Run assigned an outcome to a package it did not check");
        View rendered=list.getAdapter().getView(0,null,list);
        View dot=(View)get(rendered,"running");
        require(dot.performLongClick(),"Green-dot explanation gesture unavailable");
        require(containsText((View)get(service,"itemMenu"),"Protected by an active notification."),
                "The explanation did not show the package-specific reason");
        invoke(service,"dismissItemMenu");
        invoke(service,"closePanel");
        require(handle.performClick(),"Failed to reopen on remembered Running");
        applySnapshot(service,live);
        running=(TextView)get(service,"runningTab");
        recent=(TextView)get(service,"recentTab");
        list=(ListView)get(service,"list");
        require(running.isSelected(),"Running selection did not survive dismissal");
        checkRows(list,Arrays.asList("Fixture app"));
        live.remove(target);
        applySnapshot(service,live);
        require(running.getVisibility()==View.GONE&&recent.isSelected(),"Empty Running did not hide and fall back to Recent");
        checkRows(list,Arrays.asList("Settings app"));
        live.put(target,RecentTaskState.IN_MEMORY);
        applySnapshot(service,live);
        require(running.getVisibility()==View.VISIBLE,"Running did not reappear");
        View current=find("EdgeSwitch panel");
        android.widget.Switch auto=(android.widget.Switch)get(current,"autoLinks");
        require(auto.isShown()&&!auto.isChecked(),"Full panel should show the default-off auto-links toggle");
        auto.performClick();
        require(auto.isChecked()&&RoutePrefs.autoSite(app),"Full panel did not change link preference");
        Ui.prefs(app).edit().putBoolean(Ui.COMPACT_PANEL,true).apply();
        applySnapshot(service,live);
        View compactTabs=(View)get(current,"compactTabs");
        TextView compactRunning=(TextView)get(current,"compactRunning");
        require(auto.isShown()&&auto.isChecked(),"Compact panel did not retain the same toggle");
        require(compactTabs.isShown()&&compactRunning.performClick()&&compactRunning.isSelected(),
                "Compact Running tab did not select background apps");
        checkRows(list,Arrays.asList("Fixture app"));
        invoke(service,"closePanel");
        require(handle.performClick(),"Failed to reopen Compact Running");
        applySnapshot(service,live);
        current=find("EdgeSwitch panel");
        require(((TextView)get(current,"compactRunning")).isSelected(),"Compact Running was not restored");
        checkRows((ListView)get(service,"list"),Arrays.asList("Fixture app"));
        live.remove(target);
        applySnapshot(service,live);
        require(!((View)get(current,"compactTabs")).isShown(),"Compact Running stayed visible without green dots");
        checkRows((ListView)get(service,"list"),Arrays.asList("Settings app"));
        live.put(target,RecentTaskState.IN_MEMORY);
        applySnapshot(service,live);
        require(((View)get(current,"compactTabs")).isShown(),"Compact Running did not return");
        auto=(android.widget.Switch)get(current,"autoLinks");
        auto.performClick();
        require(!auto.isChecked()&&!RoutePrefs.autoSite(app),"Compact toggle did not turn auto links off");
        Ui.prefs(app).edit().putBoolean(Ui.COMPACT_PANEL,false).apply();
        require(auto.isShown()&&!auto.isChecked(),"Full panel did not reflect Compact setting");
        TextView all=(TextView)get(service,"allTab");
        require(all.performClick()&&all.isSelected(),"Could not switch to All apps");
        invoke(service,"closePanel");
        require(handle.performClick(),"Failed to reopen on All apps");
        require(((TextView)get(service,"allTab")).isSelected(),"Last ordinary tab was not retained");
        applySnapshot(service,live);
        Ui.prefs(app).edit().putBoolean(RecentTaskSnapshot.ENABLED,false).apply();
        require(((TextView)get(service,"runningTab")).getVisibility()==View.GONE,"Running did not hide with Live Recents off");
        require(((TextView)get(service,"filesTab")).performClick(),"Could not open Files");
        invoke(service,"closePanel");
        require(handle.performClick()&&get(service,"filesPanel")!=null,"Files tab was not restored");
        invoke(service,"backInPanel");
        require(((TextView)get(service,"allTab")).isSelected(),"Back from Files did not return to All apps");
        require(((TextView)get(service,"pairsTab")).performClick(),"Could not open Pairs");
        invoke(service,"closePanel");
        require(handle.performClick(),"Could not reopen Pairs");
        View actions=(View)get(find("EdgeSwitch panel"),"actions");
        require(actions.getVisibility()==View.VISIBLE,"Pairs tab was not restored");
    }

    private void verifyBluetoothProfile(View handle) throws ReflectiveOperationException{
        Object service=get(find("EdgeSwitch panel"),"this$0");
        invoke(service,"closePanel");
        String firstPkg="za.co.edgeswitch.testfixture", secondPkg="za.co.edgeswitch.filehandler";
        String device="02:11:22:33:44:55";
        SidebarService.Entry normal=entry("com.android.settings","Normal","Normal entry",false);
        SidebarService.Entry first=entry(firstPkg,"FixtureActivity","Fixture profile app",false);
        SidebarService.Entry second=entry(secondPkg,"WebBrowser","Browser profile app",false);
        List<SidebarService.Entry> catalog=Arrays.asList(normal,first,second);
        String recent=AppOrder.encode(Arrays.asList(normal.key,first.key)), pinned=AppOrder.encode(Arrays.asList(normal.key));
        Ui.prefs(app).edit().putString("recent",recent).putString("pins",pinned).putInt("tab",1)
                .putBoolean(Ui.COMPACT_PANEL,true).apply();
        ManualData.current=new ManualData.Snapshot(new SidebarService.Catalog(catalog,
                Collections.emptyMap(),Collections.emptyList(),Collections.emptyList(),false),
                ContactSearch.Index.EMPTY,"",null);
        int beforeFirst=app.getPackageManager().getApplicationEnabledSetting(firstPkg);
        int beforeSecond=app.getPackageManager().getApplicationEnabledSetting(secondPkg);
        BluetoothPanelProfiles.save(app,device,"Test Mazda",Arrays.asList(secondPkg,firstPkg));
        Object receiver=get(service,"bluetoothRules");
        require(receiver!=null,"Normal sidebar must have a Bluetooth receiver");
        Method adapter=receiver.getClass().getDeclaredMethod("setAdapterState",int.class);
        adapter.setAccessible(true);
        adapter.invoke(receiver,android.bluetooth.BluetoothAdapter.STATE_ON);
        Method event=receiver.getClass().getDeclaredMethod("onLink",String.class,int.class,boolean.class);
        event.setAccessible(true);
        require(handle.performClick(),"Failed to open Compact panel");
        ListView list=(ListView)get(service,"list");
        TextView label=(TextView)get(find("EdgeSwitch panel"),"panelProfile");
        checkRows(list,Arrays.asList("Normal entry","Fixture profile app"));
        require(label.getVisibility()==View.GONE,"Profile appeared while disconnected");
        event.invoke(receiver,device,1,true);
        require(!((BluetoothRuleReceiver)receiver).blocksSleep(),"A layout-only profile must not block idle sleep");
        checkRows(list,Arrays.asList("Browser profile app","Fixture profile app","Normal entry"));
        BluetoothPanelProfiles.save(app,device,"Test Mazda",Arrays.asList(firstPkg,secondPkg));
        checkRows(list,Arrays.asList("Fixture profile app","Browser profile app","Normal entry"));
        BluetoothPanelProfiles.save(app,device,"Test Mazda",Arrays.asList(secondPkg,firstPkg));
        require(label.isShown()&&label.getText().toString().contains("Test Mazda"),"Profile label missing");
        android.widget.EditText query=(android.widget.EditText)get(service,"search");
        query.setText("Normal entry");
        require(label.getVisibility()==View.GONE,"Profile badge expected outside search only");
        require(((SidebarService.Entry)list.getAdapter().getItem(0)).label.equals("Normal entry"),
                "Profile changed the search ranking");
        query.setText("");
        Ui.prefs(app).edit().putBoolean(Ui.COMPACT_PANEL,false).apply();
        TextView pinnedTab=(TextView)get(service,"pinnedTab");
        require(pinnedTab.performClick(),"Could not open Pinned in full panel");
        checkRows(list,Arrays.asList("Browser profile app","Fixture profile app","Normal entry"));
        event.invoke(receiver,device,1,false);
        checkRows(list,Arrays.asList("Normal entry"));
        require(label.getVisibility()==View.GONE,"Disconnect left the profile applied");
        require(recent.equals(Ui.prefs(app).getString("recent",""))&&pinned.equals(Ui.prefs(app).getString("pins","")),
                "Bluetooth events must not rewrite the normal layout");
        require(beforeFirst==app.getPackageManager().getApplicationEnabledSetting(firstPkg)
                &&beforeSecond==app.getPackageManager().getApplicationEnabledSetting(secondPkg),
                "A layout-only connection changed package enabled state");
    }

    private static void applySnapshot(Object service,Map<String,Integer> live) throws ReflectiveOperationException{
        ((Handler)get(service,"main")).removeCallbacks((Runnable)get(service,"recentTaskRefresh"));
        set(service,"recentSnapshotKnown",true);
        set(service,"recentTasks",new java.util.HashMap<>(live));
        invoke(service,"applyRunningSnapshot");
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

    private static boolean containsText(View view,String needle){
        if(view instanceof TextView&&((TextView)view).getText().toString().contains(needle))return true;
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)if(containsText(group.getChildAt(i),needle))return true;
        }
        return false;
    }

    private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
