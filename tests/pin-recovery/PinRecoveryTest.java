package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;

public final class PinRecoveryTest extends Instrumentation {
    private static final String FIXTURE="za.co.edgeswitch.recoveryfixture";
    @Override public void onCreate(Bundle state) { super.onCreate(state); start(); }
    @Override public void onStart() {
        Bundle result=new Bundle();
        try {
            Context c=getTargetContext();
            report("Started pin recovery test");
            SavedShortcuts.Item downloads=new SavedShortcuts.Item(FIXTURE,"downloads","Fixture Downloads",true);
            SavedShortcuts.Item privateItem=new SavedShortcuts.Item(FIXTURE,"missing-secret-folder","Private folder",true);
            check(SavedShortcuts.put(c,downloads)&&SavedShortcuts.put(c,privateItem),"saved rows");
            new Tags(c).add(downloads.key,Collections.singletonList("offline-label"));
            List<String> order=pins(c);
            check(SavedShortcuts.put(c,downloads)&&pins(c).equals(order),"recapturing same id preserves pin position");
            report("Saved captures and checked pin order");
            shell("pm disable-user --user 0 "+FIXTURE);
            check(SearchAction.frozen(c,FIXTURE),"fixture disabled");
            check(SavedShortcuts.find(c,downloads.key)!=null,"pin retained while disabled");
            check(pins(c).equals(order)&&new Tags(c).get(downloads.key).contains("offline-label"),"freeze preserved pin order and tags");
            check(!SavedShortcuts.bindOne(c,downloads.key),"cannot silently switch Home to repair");
            shell("pm enable --user 0 "+FIXTURE);
            long until=SystemClock.elapsedRealtime()+25_000;
            while(SearchAction.frozen(c,FIXTURE)&&SystemClock.elapsedRealtime()<until) SystemClock.sleep(100);
            check(!SearchAction.frozen(c,FIXTURE),"fixture re-enabled");
            report("Publisher frozen and unfrozen; stable key and tag preserved");
            Activity foreground=startActivitySync(new Intent(c,ShortcutCaptureActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            SearchAction fresh=SavedShortcuts.find(c,downloads.key);
            check(fresh!=null&&fresh.windowIntent(c)!=null,"captured identity resolves exact published target after enable");
            report("Current published URI resolved");
            shell("logcat -c");
            runOnMainSync(()->foreground.startActivity(SavedShortcutLaunchActivity.intent(foreground,downloads.key)));
            await("Exact Downloads activity received its URI",()->shell("logcat -d -s EdgePinFixture:I").contains("ExactDownloads"));
            check(AppOrder.decode(Ui.prefs(c).getString("recent","")).contains(downloads.key),"exact launch logged in Recents");
            report("Exact public shortcut launched with its original URI and was recorded in Recents");
            shell("am start -W -n "+c.getPackageName()+"/.MainActivity");
            ActivityMonitor repair=addMonitor(ShortcutCaptureActivity.class.getName(),null,false);
            runOnMainSync(()->c.startActivity(SavedShortcutLaunchActivity.intent(c,privateItem.key)));
            Activity failed=repair.waitForActivityWithTimeout(45_000);
            check(failed!=null&&privateItem.key.equals(failed.getIntent().getStringExtra("repair_shortcut_key")),"missing private target takes user to exact repair");
            check(pins(c).equals(order)&&SavedShortcuts.find(c,privateItem.key)!=null,"repair leaves missing private pin saved");
            result.putString("stream","\nPASS: exact captured public pin opens after disable/enable; recents, tags, and order preserved; unavailable private pin opens targeted repair.\n");
            finish(Activity.RESULT_OK,result);
        } catch(Throwable t) {
            result.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
    private void report(String result) {
        Bundle b=new Bundle();
        b.putString("stream","\n"+result+"\n");
        sendStatus(1,b);
    }
    private static List<String> pins(Context c) { return AppOrder.decode(Ui.prefs(c).getString("pins","")); }
    private void check(boolean pass,String label) { if(!pass)throw new AssertionError(label); }
    interface Probe { boolean ok() throws Exception; }
    private void await(String label, Probe probe) throws Exception {
        long deadline=SystemClock.elapsedRealtime()+50_000;
        while(SystemClock.elapsedRealtime()<deadline) {
            if(probe.ok())return;
            SystemClock.sleep(500);
        }
        throw new AssertionError(label);
    }
    private String shell(String command) throws Exception {
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(command))) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] bytes=new byte[4096];
            for(int n;(n=in.read(bytes))!=-1;)out.write(bytes,0,n);
            return new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);
        }
    }
}
