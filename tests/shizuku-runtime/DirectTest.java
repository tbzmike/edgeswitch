package za.co.edgeswitch.shizukutest;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

public final class DirectTest extends Instrumentation {
    private static final String EDGE="za.co.edgeswitch.sidebar";
    private static final String FIXTURE="za.co.edgeswitch.testfixture";
    private static final String MANAGER="moe.shizuku.privileged.api";
    private static final String FIXTURE_ACTION="Edge Test App opened";
    private UiAutomation ui;
    private SharedPreferences prefs;

    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    @Override public void onStart() {
        Bundle out = new Bundle();
        try {
            ui=getUiAutomation();
            Class<?> bridge=getTargetContext().getClassLoader().loadClass("rikka.shizuku.Shizuku");
            prefs=getTargetContext().getSharedPreferences("sidebar",0);
            prefs.edit().remove("root_app_enable").remove("enable_shizuku").commit();
            long end=SystemClock.elapsedRealtime()+90000;
            while (!(Boolean)bridge.getMethod("pingBinder").invoke(null) && SystemClock.elapsedRealtime()<end)
                SystemClock.sleep(250);
            require((Boolean)bridge.getMethod("pingBinder").invoke(null),"Shizuku binder not delivered to EdgeSwitch");
            require((Integer)bridge.getMethod("getUid").invoke(null)==2000,"Shizuku is not using non-root shell mode");
            status("EdgeSwitch received Shizuku binder with UID 2000.");
            checkDisabled();
            Activity first=openEnable();
            AtomicBoolean clicked=new AtomicBoolean(false);
            runOnMainSync(() -> {
                View button=findText(first.getWindow().getDecorView(),"Allow one-tap enable with Shizuku");
                if (button!=null) clicked.set(button.performClick());
            });
            require(clicked.get(),"Shizuku button not found or did not click");
            if ((Integer)bridge.getMethod("checkSelfPermission").invoke(null)!=PackageManager.PERMISSION_GRANTED)
                clickGrantOrFail();
            assertOpened("first");
            String disabled=shell("pm disable-user --user 0 "+FIXTURE);
            require(disabled.contains("disabled-user"),"Fixture could not be disabled again");
            checkDisabled();
            Activity automatic=openEnable();
            runOnMainSync(()->{
                ViewGroup content=automatic.findViewById(android.R.id.content);
                require(content==null||content.getChildCount()==0,
                        "Saved Shizuku launch attached a chooser screen");
            });
            status("Verified the second launch never attached a chooser.");
            assertOpened("second");
            status("PASS: non-root Shizuku enabled and opened the exact disabled app on first use and on the next tap.");
            out.putString("stream","\nPASS: non-root Shizuku enabled and opened the exact disabled app on first use and on the next tap.\n");
            finish(Activity.RESULT_OK,out);
        } catch (Throwable t) {
            android.util.Log.e("EdgeSwitchDirect","Shizuku end-to-end failure",t);
            out.putString("stream","\nFAIL: "+ t + "\n"+android.util.Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,out);
        }
    }

    private Activity openEnable() {
        return startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".EnableActivity"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("target",FIXTURE+"/.FixtureActivity"));
    }

    private void checkDisabled() throws Exception {
        require(shell("pm list packages -d").contains("package:"+FIXTURE),"Fixture is not disabled before test");
        require(!prefs.getBoolean("root_app_enable",false),"Root fallback must remain off");
    }

    private void assertOpened(String step) throws Exception {
        long end=SystemClock.elapsedRealtime()+90000;
        while (SystemClock.elapsedRealtime()<end) {
            boolean resumed=false;
            for (String line:shell("dumpsys activity activities").split("\n"))
                if ((line.contains("topResumedActivity")||line.contains("mResumedActivity"))
                        &&line.contains(FIXTURE+"/.FixtureActivity"))
                    resumed=true;
            if (resumed && shell("pm list packages -e").contains("package:"+FIXTURE)) {
                require(prefs.getBoolean("enable_shizuku",false),"Shizuku preference was not saved");
                require(!prefs.getBoolean("root_app_enable",false),"Root fallback was enabled");
                status("Verified "+step+" exact fixture launch and enabled state.");
                return;
            }
            SystemClock.sleep(350);
        }
        throw new AssertionError("No exact fixture launch after "+step+" enable; enabled="+
                shell("pm list packages -e").contains("package:"+FIXTURE)+
                ", opt-in="+prefs.getBoolean("enable_shizuku",false));
    }

    private void clickGrantOrFail() throws Exception {
        long end=SystemClock.elapsedRealtime()+35000;
        while (SystemClock.elapsedRealtime()<end) {
            AccessibilityNodeInfo root=ui.getRootInActiveWindow();
            AccessibilityNodeInfo grant=lookup(root,MANAGER,"Allow",true);
            if (grant!=null && grant.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                status("Accepted Shizuku's authorization dialog in fixture emulator.");
                return;
            }
            SystemClock.sleep(150);
        }
        throw new AssertionError("Shizuku authorization did not appear. Current screen: "+summarize(ui.getRootInActiveWindow(),0));
    }

    private AccessibilityNodeInfo lookup(AccessibilityNodeInfo n,String pkg,String text,boolean partial) {
        if (n==null) return null;
        String value=String.valueOf(n.getText());
        if (pkg.contentEquals(String.valueOf(n.getPackageName())) &&
            ((!partial && value.equals(text)) || (partial && n.isClickable() && value.startsWith(text))))
            return n;
        for(int j=0;j<n.getChildCount();j++){
            AccessibilityNodeInfo found=lookup(n.getChild(j),pkg,text,partial);
            if(found!=null) return found;
        }
        return null;
    }

    private String summarize(AccessibilityNodeInfo n,int depth) {
        if(n==null || depth>4) return "";
        String s=n.getPackageName()+":"+String.valueOf(n.getText());
        for(int i=0;i<n.getChildCount();i++){ s+=" "+summarize(n.getChild(i),depth+1); if(s.length()>450) break; }
        return s;
    }
    private View findText(View tree,String text) {
        if(tree instanceof TextView && text.contentEquals(((TextView)tree).getText())) return tree;
        if(tree instanceof ViewGroup) for(int j=0;j<((ViewGroup)tree).getChildCount();j++){
            View v=findText(((ViewGroup)tree).getChildAt(j),text);
            if(v!=null) return v;
        }
        return null;
    }
    private String shell(String command) throws Exception {
        try (ParcelFileDescriptor fd=ui.executeShellCommand(command);
             java.io.InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] b=new byte[4096];
            for(int n;(n=in.read(b))!=-1;) out.write(b,0,n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
    private void status(String s) { Bundle b=new Bundle(); b.putString("stream","\n"+s+"\n");sendStatus(1,b); }
    private static void require(boolean ok,String why) { if(!ok) throw new AssertionError(why); }
}
