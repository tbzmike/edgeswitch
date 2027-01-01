package za.co.edgeswitch.sidebar;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityManager;
import java.util.ArrayList;
import java.util.List;

/** Queries public Android service registration from the probe APK itself.
 * Never starts or stops the candidate app and never grants permissions. */
public final class ScreenAiRegistrationProbe extends Instrumentation {
    private static final ComponentName EXPECTED = new ComponentName(
        "za.co.edgeswitch.sidebar", "za.co.edgeswitch.sidebar.ScreenAiAccessService");
    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); start(); }
    @Override public void onStart() {
        Bundle result = new Bundle();
        String last = "";
        try {
            Context c = getTargetContext();
            if (!"za.co.edgeswitch.screenaitest".equals(c.getPackageName()))
                throw new AssertionError("Registration probe must target only its own APK");
            AccessibilityManager manager = c.getSystemService(AccessibilityManager.class);
            if (manager == null) throw new AssertionError("AccessibilityManager unavailable");
            PackageManager pm = c.getPackageManager();
            Intent action = new Intent(AccessibilityService.SERVICE_INTERFACE)
                .setPackage(EXPECTED.getPackageName());
            long deadline = SystemClock.elapsedRealtime() + 90000L;
            do {
                List<String> installed = new ArrayList<>();
                boolean registered = false;
                for (AccessibilityServiceInfo info : manager.getInstalledAccessibilityServiceList()) {
                    ResolveInfo resolve = info.getResolveInfo();
                    ServiceInfo service = resolve == null ? null : resolve.serviceInfo;
                    if (service == null) continue;
                    ComponentName id = new ComponentName(service.packageName, service.name);
                    installed.add(id.flattenToShortString());
                    if (EXPECTED.equals(id)) registered = true;
                }
                List<String> resolved = new ArrayList<>();
                boolean pmRegistered = false;
                for (ResolveInfo info : pm.queryIntentServices(action, 0)) {
                    ServiceInfo service = info.serviceInfo;
                    if (service == null) continue;
                    ComponentName id = new ComponentName(service.packageName, service.name);
                    resolved.add(id.flattenToShortString());
                    if (EXPECTED.equals(id)) pmRegistered = true;
                }
                last = "PackageManager resolved=" + resolved + "; AccessibilityManager installed=" + installed;
                if (registered && pmRegistered) {
                    result.putString("stream", "\n" + last +
                        "\nPASS: Screen AI exact AccessibilityManager registration\n");
                    finish(Activity.RESULT_OK, result);
                    return;
                }
                if (SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(500L);
            } while (SystemClock.elapsedRealtime() < deadline);
            throw new AssertionError("Screen AI exact enabled component not registered within 90 seconds: " + last);
        } catch (Throwable error) {
            result.putString("stream", "\n" + last + "\n" +
                android.util.Log.getStackTraceString(error) + "\n");
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
