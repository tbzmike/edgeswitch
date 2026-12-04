package za.co.edgeswitch.updatertest;

import android.app.Activity;
import android.app.Instrumentation;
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
    private boolean fixturesOnly;
    private String expectedPublic;
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        fixturesOnly = arguments != null && "yes".equals(arguments.getString("fixturesOnly"));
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
            out.putString("stream", "\nEdgeSwitch updater checks passed.\n");
            finish(Activity.RESULT_OK, out);
        } catch (Throwable error) {
            out.putString("stream", "\nFAIL: " + android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, out);
        }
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
