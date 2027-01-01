package za.co.edgeswitch.updatertest;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.Notification;
import android.app.NotificationManager;
import android.service.notification.StatusBarNotification;
import android.content.Context;
import android.content.SharedPreferences;
import java.io.*;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

public final class UpdaterTest extends Instrumentation {
    private boolean fixturesOnly, transfer;
    private String expectedPublic;
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        fixturesOnly = arguments != null && "yes".equals(arguments.getString("fixturesOnly"));
        transfer = arguments != null && "yes".equals(arguments.getString("transfer"));
        expectedPublic = arguments == null ? null : arguments.getString("expectedPublic");
        start();
    }

    @Override public void onStart() {
        Bundle out = new Bundle();
        try {
            final ClassLoader loader = getTargetContext().getClassLoader();
            final Class<?> updater = Class.forName("za.co.edgeswitch.sidebar.ReleaseUpdater", true, loader);
            Method review = updater.getDeclaredMethod("review", String.class, JSONObject.class);
            review.setAccessible(true);
            JSONObject newer = release("v0.1.18", "EdgeSwitch-0.1.18.apk");
            newer.put("html_url", "https://example.invalid/not-edgeswitch");
            String page = page(review.invoke(null, "0.1.17", newer));
            require("https://github.com/tbzmike/edgeswitch/releases/tag/v0.1.18".equals(page), "Trusted release URL");
            require(page(review.invoke(null, "0.1.17", release("v0.1.5", "EdgeSwitch-0.1.5.apk"))) == null,
                    "No downgrade action");
            require(page(review.invoke(null, "0.1.17", release("v0.1.17", "EdgeSwitch-0.1.17.apk"))) == null,
                    "No reinstall action");
            require(page(review.invoke(null, "0.1.17", release("v0.1.18", "EdgeSwitch-0.1.18-unsigned.apk"))) == null,
                    "Don't offer unsigned APK");
            for (String invalid : new String[] {"draft", "prerelease"}) {
                try {
                    review.invoke(null, "0.1.17", release("v0.1.18", "EdgeSwitch-0.1.18.apk").put(invalid, true));
                    throw new AssertionError("Non-stable release accepted: " + invalid);
                } catch (InvocationTargetException expected) {
                    require(expected.getCause() instanceof java.io.IOException, "Expected stable-only rejection");
                }
            }
            require(page(review.invoke(null,"0.1.17",release("v0.1.18","EdgeSwitch-Compatibility-0.1.18.apk")))==null,"Compatibility companion offered as main APK");
            Object metadata=review.invoke(null,"0.1.17",newer);
            Method downloadable=metadata.getClass().getDeclaredMethod("downloadable");downloadable.setAccessible(true);
            require(!((Boolean)downloadable.invoke(metadata)),"Unverified release offered download");
            newer.getJSONArray("assets").getJSONObject(0).put("digest","sha256:6152f4323a7018a7270c4361cbb1ca9461090d6e79e274d45179d90694431bdd");
            require((Boolean)downloadable.invoke(review.invoke(null,"0.1.17",newer)),"Checksum-backed release not offered");
            report("PASS: release fixtures (trusted URL, newer only, stable only, signed APK name filter)");

            if (!fixturesOnly) {
                String target = getTargetContext().getPackageName();
                Activity settings = startActivitySync(new Intent().setComponent(new ComponentName(
                        target, target + ".MainActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                runOnMainSync(() -> {
                    View button = search(settings.getWindow().getDecorView(), "Check for updates");
                    require(button != null && button.performClick(), "Settings update button missing");
                });
                long end = SystemClock.elapsedRealtime() + 45_000L;
                String seen = "";
                do {
                    AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
                    if (root != null) {
                        StringBuilder result = new StringBuilder();
                        appendText(root, result);
                        seen = result.toString();
                        if (seen.contains("Latest public release:")) {
                            if (expectedPublic != null) {
                                require(seen.contains("Latest public release: " + expectedPublic), "Unexpected live release");
                            }
                            report("PASS: Settings update action reports the public release. " + seen.trim());
                            break;
                        }
                        if (seen.contains("Couldn't check GitHub.") || seen.contains("limited the update check")) break;
                    }
                    SystemClock.sleep(250L);
                } while (SystemClock.elapsedRealtime() < end);
                require(seen.contains("Latest public release:"), "Live update check failed: " + seen);
            }
            if(transfer)verifyTransfer();
            out.putString("stream", "\nEdgeSwitch updater checks passed.\n");
            finish(Activity.RESULT_OK, out);
        } catch (Throwable error) {
            out.putString("stream", "\nFAIL: " + android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, out);
        }
    }

    // The production service talks to the real public GitHub release. A disposable
    // older APK is deliberately used so the identity gate must reject an attempted downgrade.
    private void verifyTransfer()throws Exception{
        final Context c=getTargetContext();
        SharedPreferences p=c.getSharedPreferences("verified_update",Context.MODE_PRIVATE);
        File directory=new File(c.getFilesDir(),"verified-update");directory.mkdirs();
        File part=new File(directory,"download.part.apk"),ready=new File(directory,"verified.apk");
        File publicApk=new File("/sdcard/Download/edgeswitch-updater-fixture.apk");
        require(publicApk.length()==88508045L,"Real public APK fixture missing");
        Activity screen=startActivitySync(new Intent().setClassName(c.getPackageName(),c.getPackageName()+".UpdateActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        // Create the explicit paused state as if a previous process had downloaded a prefix.
        seed(p,part,publicApk,false);
        Method refresh=screen.getClass().getDeclaredMethod("refresh");refresh.setAccessible(true);
        runOnMainSync(()->{try{refresh.invoke(screen);}catch(Exception e){throw new AssertionError(e);}});
        runOnMainSync(()->{View v=search(screen.getWindow().getDecorView(),"Resume");require(v!=null&&v.performClick(),"In-app Resume missing");});
        Notification.Action pause=awaitAction(c,"Pause",15000);
        pause.actionIntent.send();
        awaitPhase(p,"Paused",20000);
        require(part.length()>=1048576L&&part.length()<=88508045L,"Pause lost existing partial bytes");
        Notification.Action resume=awaitAction(c,"Resume",20000);
        resume.actionIntent.send();
        awaitPhase(p,"Downloading",20000);
        awaitAction(c,"Pause",15000).actionIntent.send();
        awaitPhase(p,"Paused",20000);
        // Verify Resume again after the foreground worker/service has detached.
        SystemClock.sleep(1500);
        awaitAction(c,"Resume",20000).actionIntent.send();
        awaitPhase(p,"Downloading",20000);
        awaitAction(c,"Pause",15000).actionIntent.send();
        awaitPhase(p,"Paused",20000);
        SystemClock.sleep(1500);
        // Ensure Stop works directly from the notification after the paused worker exits.
        Notification.Action stop=awaitAction(c,"Stop",10000);
        stop.actionIntent.send();
        long until=SystemClock.elapsedRealtime()+20000;
        while(p.contains("tag")&&SystemClock.elapsedRealtime()<until)SystemClock.sleep(100);
        require(!p.contains("tag")&&!part.exists()&&!ready.exists(),"Stop did not erase pending file");
        report("PASS: true notification Pause, Resume and Stop controls; partial retained while paused and deleted on Stop.");
        // Complete but damaged download must be rejected before PackageInstaller.
        seed(p,part,publicApk,true);
        // A stale Stop from the previous token cannot affect this new transfer.
        stop.actionIntent.send();
        runOnMainSync(()->{try{refresh.invoke(screen);}catch(Exception e){throw new AssertionError(e);}});
        runOnMainSync(()->{View v=search(screen.getWindow().getDecorView(),"Resume");require(v!=null&&v.performClick(),"Resume after Stop missing");});
        awaitPhase(p,"Download failed",150000);
        require(p.getString("message","").contains("SHA-256 mismatch"),"Damaged APK was not rejected: "+p.getString("message",""));
        require(!part.exists()&&!ready.exists(),"Damaged APK kept for installation");
        report("PASS: damaged downloaded APK failed SHA-256 and was deleted.");
        // Repeat with a byte-exact prefix. SHA must succeed, and version downgrade must be refused.
        SystemClock.sleep(600);
        seed(p,part,publicApk,false);
        runOnMainSync(()->{try{refresh.invoke(screen);}catch(Exception e){throw new AssertionError(e);}});
        runOnMainSync(()->{View v=search(screen.getWindow().getDecorView(),"Resume");require(v!=null&&v.performClick(),"Verified resume missing");});
        awaitPhase(p,"Download failed",150000);
        require(p.getString("message","").contains("newer version"),"Complete real APK did not pass checksum then version gate: "+p.getString("message",""));
        require(!ready.exists(),"Downgrade APK was incorrectly offered");
        report("PASS: byte-exact resumed public APK passed SHA-256 but refused downgrade; no install offered.");
    }
    private void seed(SharedPreferences p,File part,File source,boolean damage)throws Exception{
        try(InputStream in=new FileInputStream(source);OutputStream out=new FileOutputStream(part)){
            byte[] prefix=new byte[1048576];new DataInputStream(in).readFully(prefix);
            if(damage)prefix[512]^=1;out.write(prefix);
            if(damage){byte[] buf=new byte[65536];for(int n;(n=in.read(buf))!=-1;)out.write(buf,0,n);}
        }
        p.edit().clear().putString("tag","v1.0.79").putString("name","EdgeSwitch-1.0.79.apk")
                .putString("sha","6152f4323a7018a7270c4361cbb1ca9461090d6e79e274d45179d90694431bdd")
                .putLong("size",88508045L).putString("phase","Paused")
                .putString("token",java.util.UUID.randomUUID().toString()).commit();
    }
    private Notification.Action awaitAction(Context c,String label,long timeout)throws Exception{
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        long until=SystemClock.elapsedRealtime()+timeout;
        do{
            for(StatusBarNotification sbn:nm.getActiveNotifications()){
                if(sbn.getId()!=87||sbn.getNotification().actions==null)continue;
                for(Notification.Action a:sbn.getNotification().actions)if(label.contentEquals(a.title))return a;
            }
            SystemClock.sleep(20);
        }while(SystemClock.elapsedRealtime()<until);
        StringBuilder detail=new StringBuilder();
        for(StatusBarNotification sbn:nm.getActiveNotifications()){
            if(sbn.getId()!=87)continue;
            detail.append(" title=").append(sbn.getNotification().extras.getString(Notification.EXTRA_TITLE));
            if(sbn.getNotification().actions!=null)for(Notification.Action a:sbn.getNotification().actions)detail.append(" action=").append(a.title);
        }
        throw new AssertionError("Notification action missing: "+label+" / "+detail+" / "+c.getSharedPreferences("verified_update",0).getAll());
    }
    private static void awaitPhase(SharedPreferences p,String phase,long timeout){
        long until=SystemClock.elapsedRealtime()+timeout;
        do{if(phase.equals(p.getString("phase","")))return;SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<until);
        throw new AssertionError("Expected "+phase+", got "+p.getString("phase","")+" / "+p.getString("message",""));
    }

    private static JSONObject release(String tag, String name) throws Exception {
        return new JSONObject().put("draft", false).put("prerelease", false).put("tag_name", tag)
                .put("assets", new JSONArray().put(new JSONObject().put("name", name)
                        .put("size", 1000).put("state", "uploaded")));
    }

    private static String page(Object result) throws Exception {
        Field field = result.getClass().getDeclaredField("page");
        field.setAccessible(true);
        return (String) field.get(result);
    }

    private static View search(View view, String label) {
        if (view instanceof TextView && label.contentEquals(((TextView) view).getText())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = search(group.getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void appendText(AccessibilityNodeInfo node, StringBuilder output) {
        if (node.getText() != null) output.append(node.getText()).append('\n');
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) appendText(child, output);
        }
    }

    private static void require(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    private void report(String text) {
        Bundle result = new Bundle();
        result.putString("stream", "\n" + text + "\n");
        sendStatus(1, result);
    }
}
