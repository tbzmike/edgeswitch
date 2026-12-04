package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import java.util.concurrent.atomic.AtomicReference;

/** Drives the actual overlay views while Android rotates the display. */
public final class LandscapeTest extends Instrumentation {
    @Override public void onCreate(Bundle args) { super.onCreate(args);start(); }
    @Override public void onStart() {
        Bundle report=new Bundle();
        UiAutomation automation=null;
        try {
            automation=getUiAutomation();
            require(automation.setRotation(UiAutomation.ROTATION_FREEZE_0),"Set portrait rotation");
            Ui.prefs(getTargetContext()).edit().putBoolean(Ui.KEYBOARD_ON_LAUNCH,false).commit();
            Activity settings=startActivitySync(new Intent(getTargetContext(),MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(()-> settings.startForegroundService(new Intent(settings,SidebarService.class)));
            View handle=awaitWindow("EdgeSwitch handle");
            runOnMainSync(handle::performClick);
            View panel=awaitWindow("EdgeSwitch panel");
            await(()->portrait(panel),"Portrait panel bounds");
            await(()->ManualData.current.catalog!=null,"First-open minimal catalog");
            ManualData.Snapshot initial=ManualData.current;
            require(initial.contacts==ContactSearch.Index.EMPTY,"First-open snapshot indexed contacts");
            phase("Portrait opened with minimal catalog and no contact index.");
            int height=panel.getHeight();
            runOnMainSync(()->((EditText)findType(panel,EditText.class)).setText("landscape fixture"));
            require(automation.setRotation(UiAutomation.ROTATION_FREEZE_90),"Set landscape rotation");
            await(()->landscape(panel,height),"Panel did not reflow in place");
            require(ManualData.current==initial,"Typing or rotating replaced the data snapshot");
            phase("Landscape reflow did not refresh search data.");
            runOnMainSync(()->{
                require(window("EdgeSwitch panel")==panel,"Panel closed or rebuilt during rotation");
                EditText search=(EditText)findType(panel,EditText.class);
                require(search!=null&&"landscape fixture".contentEquals(search.getText()),"Search was reset");
                require((search.getImeOptions()&android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN)!=0,
                        "Search permits full-screen landscape keyboard editing");
                require(findType(panel,ListView.class)!=null,"List missing");
                require(findText(panel,"Refresh")!=null,"Refresh missing");
                require(findText(panel,settings.getString(R.string.sidebar_show_keyboard))!=null,"Keyboard action missing");
                require(findText(panel,settings.getString(R.string.sidebar_close))!=null,"Close action missing");
                findText(panel,"Refresh").performClick();
            });
            await(()->ManualData.current!=initial,"Top Refresh did not replace the data snapshot");
            ManualData.Snapshot refreshed=ManualData.current;
            phase("Top Refresh replaced the data snapshot.");
            runOnMainSync(()->findText(panel,settings.getString(R.string.sidebar_close)).performClick());
            await(()->onMain(()->window("EdgeSwitch panel")==null),"Footer did not close sidebar");

            shell(automation,"input keyevent KEYCODE_SLEEP");
            await(()->onMain(()->window("EdgeSwitch panel")==null&&window("EdgeSwitch handle")==null),
                    "Screen-off did not remove sidebar UI");
            require(ManualData.current==refreshed,"Screen-off refreshed or discarded data");
            shell(automation,"input keyevent KEYCODE_WAKEUP");
            shell(automation,"wm dismiss-keyguard");
            View restoredHandle=awaitWindow("EdgeSwitch handle");
            await(()->ManualData.interactive(getTargetContext()),"Display remained off");
            require(ManualData.current==refreshed,"Wakeup refreshed data");
            runOnMainSync(restoredHandle::performClick);
            awaitWindow("EdgeSwitch panel");
            require(ManualData.current==refreshed,"Reopening refreshed data");
            phase("Screen-off and wakeup left the data snapshot unchanged.");
            report.putString("stream","\nPASS: portrait, in-place landscape reflow, explicit refresh, screen-off teardown, wakeup and cached reopen.\n");
            finish(Activity.RESULT_OK,report);
        } catch(Throwable ex) {
            report.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(ex));
            finish(Activity.RESULT_CANCELED,report);
        } finally {
            if(automation!=null) automation.setRotation(UiAutomation.ROTATION_UNFREEZE);
        }
    }
    private void phase(String message) {
        Bundle b=new Bundle();
        b.putString("stream","\n"+message+"\n");
        sendStatus(1,b);
    }
    private static void shell(UiAutomation automation,String command)throws Exception {
        try(java.io.InputStream in=new android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))) {
            byte[] bytes=new byte[256];
            while(in.read(bytes)!=-1) { /* wait for the shell action to finish */ }
        }
    }
    private boolean portrait(View v) {return onMain(()->v.getHeight()>v.getWidth());}
    private boolean landscape(View v,int previousHeight) {
        return onMain(()->v.isAttachedToWindow()&&v.getWidth()>v.getHeight()
                &&v.getHeight()<previousHeight&&v.getHeight()>0);
    }
    private View awaitWindow(String title) throws Exception {
        AtomicReference<View> view=new AtomicReference<>();
        await(()->{runOnMainSync(()->view.set(window(title)));return view.get()!=null;},"Missing "+title);
        return view.get();
    }
    private static View window(String title) {
        for(View v:WindowInspector.getGlobalWindowViews()) {
            ViewGroup.LayoutParams layout=v.getLayoutParams();
            if(layout instanceof WindowManager.LayoutParams
                    &&title.contentEquals(((WindowManager.LayoutParams)layout).getTitle())) return v;
        }
        return null;
    }
    private static View findType(View root,Class<?> type) {
        if(type.isInstance(root)) return root;
        if(root instanceof ViewGroup) for(int i=0;i<((ViewGroup)root).getChildCount();i++) {
            View hit=findType(((ViewGroup)root).getChildAt(i),type); if(hit!=null) return hit;
        }
        return null;
    }
    private static View findText(View root,String text) {
        if(root instanceof TextView&&text.contentEquals(((TextView)root).getText())) return root;
        if(root instanceof ViewGroup) for(int i=0;i<((ViewGroup)root).getChildCount();i++) {
            View hit=findText(((ViewGroup)root).getChildAt(i),text); if(hit!=null) return hit;
        }
        return null;
    }
    private boolean onMain(java.util.function.BooleanSupplier fn) {
        boolean[] result={false};
        runOnMainSync(()->result[0]=fn.getAsBoolean());
        return result[0];
    }
    private interface Check {boolean get()throws Exception;}
    private static void await(Check fn,String label)throws Exception {
        long until=SystemClock.elapsedRealtime()+60000;
        do { if(fn.get()) return; SystemClock.sleep(250); } while(SystemClock.elapsedRealtime()<until);
        throw new AssertionError(label);
    }
    private static void require(boolean result,String label) {if(!result) throw new AssertionError(label);}
}
