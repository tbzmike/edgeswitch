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
    private Bundle args;
    @Override public void onCreate(Bundle state) { super.onCreate(state); args=state; start(); }
    @Override public void onStart() {
        Bundle result=new Bundle();
        try {
            Context c=getTargetContext();
            report("Started pin recovery test");
            if("1".equals(args==null?"":args.getString("catalog"))) {
                testCatalog(c);
                result.putString("stream","\nPASS: manual shortcut indexing, frozen-first discovery, dynamic binding and private exact launch after Home restore.\n");
                finish(Activity.RESULT_OK,result);
                return;
            }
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
            await("missing private target takes user to exact repair",()->{
                java.util.concurrent.atomic.AtomicBoolean exact=new java.util.concurrent.atomic.AtomicBoolean();
                runOnMainSync(()->{
                    Activity freshRepair=repair.getLastActivity();
                    exact.set(privateItem.key.equals(foreground.getIntent().getStringExtra("repair_shortcut_key"))||
                        (freshRepair!=null&&privateItem.key.equals(freshRepair.getIntent().getStringExtra("repair_shortcut_key"))));
                });
                return exact.get();
            });
            check(pins(c).equals(order)&&SavedShortcuts.find(c,privateItem.key)!=null,"repair leaves missing private pin saved");
            result.putString("stream","\nPASS: exact captured public pin opens after disable/enable; recents, tags, and order preserved; unavailable private pin opens targeted repair.\n");
            finish(Activity.RESULT_OK,result);
        } catch(Throwable t) {
            result.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
    private void testCatalog(Context c) throws Exception {
        String key=ShortcutSearch.key(FIXTURE,"downloads");
        String privateKey=ShortcutSearch.key(FIXTURE,"private-defrost");
        android.content.pm.LauncherApps api=c.getSystemService(android.content.pm.LauncherApps.class);
        check(!api.hasShortcutHostPermission(),"test begins with usual Home");
        shell("pm disable-user --user 0 "+FIXTURE);
        check(SearchAction.frozen(c,FIXTURE),"publisher frozen before first discovery");
        check(SidebarService.buildCatalog(c,true).items.stream().anyMatch(item->key.equals(item.key)),
                "first manual refresh indexes a frozen publisher’s public shortcut");
        check(SavedShortcuts.find(c,key)!=null&&!pins(c).contains(key),"un-pinned shortcut indexed");
        check(SidebarService.buildCatalog(c,false).items.stream().anyMatch(item->key.equals(item.key)),
                "minimal catalog reads the saved index");
        check(SearchAction.frozen(c,FIXTURE),"indexing does not thaw a publisher");
        report("Frozen-first public shortcut indexed and saved without thaw or pin");
        shell("pm enable --user 0 "+FIXTURE);
        shell("am start -W -n "+FIXTURE+"/.Publisher");
        String before=shell("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME");
        String original=null;
        for(String line:before.split("\n")) if(line.trim().matches("[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+")) original=line.trim();
        check(original!=null&&!original.startsWith(c.getPackageName()),"usual Home resolved: "+before);
        String role="android.app.role.HOME";
        android.content.ComponentName alias=new android.content.ComponentName(c,c.getPackageName()+".ShortcutCaptureHome");
        android.content.pm.PackageManager pm=c.getPackageManager();
        pm.setComponentEnabledSetting(alias,android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                android.content.pm.PackageManager.DONT_KILL_APP);
        try {
            report(shell("cmd role add-role-holder --user 0 "+role+" "+c.getPackageName()));
            await("temporary Home permission",api::hasShortcutHostPermission);
            await("fixture published dynamic shortcut",()->SidebarService.buildCatalog(c,true).items.stream()
                    .anyMatch(item->privateKey.equals(item.key)));
            report("Ice Box indexed while Home: "+SavedShortcuts.list(c).stream()
                .filter(i->"com.catchingnow.icebox".equals(i.pkg))
                .map(i->i.id+" ("+i.label+")").collect(java.util.stream.Collectors.joining(", ")));
            check(SavedShortcuts.bindCatalog(c)>0,"bound indexed shortcuts with user-authorized Home role");
            check(!pins(c).contains(privateKey),"binding doesn't add pinned tab entries");
        } finally {
            report(shell("cmd role add-role-holder --user 0 "+role+" "+original.substring(0,original.indexOf('/'))));
            pm.setComponentEnabledSetting(alias,android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                    android.content.pm.PackageManager.DONT_KILL_APP);
        }
        await("usual Home restored",()->!api.hasShortcutHostPermission());
        SearchAction saved=SavedShortcuts.find(c,privateKey);
        check(saved!=null&&saved.windowIntent(c)==null,"private target cannot be invoked directly");
        Activity foreground=startActivitySync(new Intent(c,ShortcutCaptureActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        runOnMainSync(()->foreground.startActivity(SavedShortcutLaunchActivity.intent(foreground,privateKey)));
        await("exact private shortcut launch after switching back Home",
                ()->shell("logcat -d -s EdgePinFixture:I").contains("ExactPrivateDefrost"));
        check(AppOrder.decode(Ui.prefs(c).getString("recent","")).contains(privateKey),"recent records exact dynamic shortcut");
        report("Private dynamic shortcut launched successfully after losing the Home role");
        shell("pm disable-user --user 0 "+FIXTURE);
        check(SidebarService.buildCatalog(c,true).items.stream().anyMatch(item->privateKey.equals(item.key)),
                "dynamic shortcut metadata survives when Android hides frozen app publications");
        shell("pm enable --user 0 "+FIXTURE);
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
