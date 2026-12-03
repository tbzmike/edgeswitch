package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

import fr.neamar.kiss.freeform.EdgeWindowRoot;
import fr.neamar.kiss.freeform.FreeformOverlayService;

import java.util.concurrent.atomic.AtomicBoolean;

/** Private entry point for user-selected window actions. */
public final class FloatActivity extends Activity {
    private static final String TARGET = "float_target";
    static final String MODE = "float_mode";
    static final int NORMAL = 0, FLOATING = 1, MINIATURE = 2;
    private static final AtomicBoolean LAUNCHING = new AtomicBoolean();
    private AlertDialog prompt;

    static boolean supported(Context context) {
        if (Build.VERSION.SDK_INT < 35) return false;
        return context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)
                || Settings.Global.getInt(context.getContentResolver(), "enable_freeform_support", 0) == 1;
    }

    static boolean manages(ComponentName target) {
        return FreeformOverlayService.manages(target);
    }

    static boolean hasWindows(Context context) {
        return supported(context) && FreeformOverlayService.hasManaged(context);
    }

    static void resumeWindows(Context context) {
        if (hasWindows(context) && EdgeWindowRoot.restoreConsent(context))
            FreeformOverlayService.resumeIfNeeded(context);
    }

    static void recoverWindows(Context context) {
        if (hasWindows(context) && EdgeWindowRoot.restoreConsent(context))
            FreeformOverlayService.restoreAndStop(context);
    }

    static Intent intent(Context context, ComponentName app, int mode) {
        return new Intent(context, FloatActivity.class).putExtra(TARGET, app.flattenToString())
                .putExtra(MODE, mode).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        String target = getIntent().getStringExtra(TARGET);
        ComponentName name = target == null ? null : ComponentName.unflattenFromString(target);
        int mode = getIntent().getIntExtra(MODE, FLOATING);
        if (saved != null || name == null || getPackageName().equals(name.getPackageName())
                || mode < NORMAL || mode > MINIATURE || !supported(this)) {
            finish();
            return;
        }
        Intent app = AppLaunch.enabledIntent(getPackageManager(), name);
        if (app == null || !name.equals(app.getComponent())) {
            notice("This app’s launcher screen is no longer available.");
            finish();
            return;
        }
        if (EdgeWindowRoot.restoreConsent(this)) run(name, mode);
        else if (mode == NORMAL) {
            // Ordinary launches do not prompt for or acquire root.
            openNormally(name);
            finish();
        } else {
            prompt = new AlertDialog.Builder(this)
                    .setTitle(mode == MINIATURE ? "Open as a live miniature?" : "Open in a floating window?")
                    .setMessage("EdgeSwitch needs root access to move the selected app’s existing Android task between floating, miniature and fullscreen views.")
                    .setPositiveButton("Continue with root", (dialog, which) -> {
                        EdgeWindowRoot.saveConsent(this);
                        run(name, mode);
                    })
                    .setNegativeButton("Cancel", (dialog, which) -> finish())
                    .setOnCancelListener(dialog -> finish()).show();
        }
    }

    private void run(ComponentName name, int mode) {
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        if (keyguard != null && keyguard.isKeyguardLocked()) {
            finish();
            return;
        }
        if (!LAUNCHING.compareAndSet(false, true)) {
            notice("Another floating launch is in progress.");
            finish();
            return;
        }
        if (mode != NORMAL && !FreeformOverlayService.prepare(this)) {
            LAUNCHING.set(false);
            notice(getString(R.string.freeform_control_failed));
            finish();
            return;
        }
        Context app = getApplicationContext();
        new Thread(() -> {
            int result;
            try {
                result = mode == NORMAL ? FreeformOverlayService.fullscreenSelected(app, name)
                        : FreeformOverlayService.openManaged(app, name, mode == MINIATURE);
                if (result == FreeformOverlayService.OPEN_VERIFIED) AppLaunch.remember(app, name);
            } catch (RuntimeException failure) {
                result = mode == NORMAL ? -1 : FreeformOverlayService.OPEN_FAILED;
            } finally {
                LAUNCHING.set(false);
            }
            final int status = result;
            runOnUiThread(() -> complete(name, mode, status));
        }, "EdgeSwitch window launch").start();
    }

    private void complete(ComponentName name, int mode, int status) {
        if (isFinishing() || isDestroyed()) return;
        if (mode == NORMAL) {
            if (status == 0) openNormally(name);
            else if (status < 0) notice(getString(R.string.freeform_operation_unverified));
        } else if (status != FreeformOverlayService.OPEN_VERIFIED) {
            int message = status == FreeformOverlayService.OPEN_AMBIGUOUS ? R.string.freeform_ambiguous
                    : status == FreeformOverlayService.OPEN_UNVERIFIED ? R.string.freeform_operation_unverified
                    : R.string.freeform_failed;
            notice(getString(message));
        }
        finish();
    }

    private void openNormally(ComponentName name) {
        try {
            Intent normal = AppLaunch.enabledIntent(getPackageManager(), name);
            if (normal != null) {
                startActivity(normal);
                AppLaunch.remember(this, name);
            }
        } catch (RuntimeException blocked) {
            notice("Android could not open this app.");
        }
    }

    private void notice(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }

    @Override public void onDestroy() {
        if (prompt != null) prompt.dismiss();
        super.onDestroy();
    }
}
