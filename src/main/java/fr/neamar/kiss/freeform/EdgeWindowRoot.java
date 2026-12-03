package fr.neamar.kiss.freeform;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Standalone host adapter. Authorization is process-local and must be set only
 * by the host's explicit window-root consent flow. Not used by ordinary launches.
 * Android's root manager remains the actual privilege boundary. */
public final class EdgeWindowRoot {
    private static boolean authorized;
    private EdgeWindowRoot() {}
    private static final String PREFS = "edge-live-window-access";
    private static final String CONSENT = "root_consent";

    public static synchronized void saveConsent(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(CONSENT, true).apply();
        authorized = true;
    }

    public static synchronized boolean restoreConsent(Context context) {
        authorized = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(CONSENT, false);
        return authorized;
    }
    static synchronized boolean authorized() { return authorized; }
    static synchronized Process open(String command) throws IOException {
        if (!authorized) throw new IOException("Window root has not been authorized");
        return new ProcessBuilder("su", "-c", "exec " + command).redirectErrorStream(true).start();
    }
    static boolean launchFreeform(File cache,String pkg,String activity,int user){
        String command=fr.neamar.kiss.utils.FreeformLaunchCommand.build(pkg,activity,user);
        if (command == null || !authorized()) return false;
        NativeTaskClient.Transport test = FreeformTestTransport.get();
        String output = test == null ? read(cache, command) : test.read(command);
        return fr.neamar.kiss.utils.FreeformLaunchCommand.accepted(output);
    }
    static String read(File cache, String command) {
        File log = null;
        Process process = null;
        try {
            synchronized (EdgeWindowRoot.class) {
                if (!authorized) return "";
                log = File.createTempFile("edge-window-", ".txt", cache);
                process = new ProcessBuilder("su", "-c", command).redirectErrorStream(true)
                        .redirectOutput(log).start();
            }
            if (!process.waitFor(25, TimeUnit.SECONDS) || process.exitValue() != 0) return "";
            try (FileInputStream input = new FileInputStream(log);
                    ByteArrayOutputStream result = new ByteArrayOutputStream()) {
                byte[] block = new byte[4096];
                int n;
                while ((n = input.read(block)) != -1) {
                    // Frame inventories can exceed the original EdgeSwitch 64 KiB limit.
                    // Reject unreasonably large replies rather than parsing truncated JSON.
                    if (result.size() + n > 1024 * 1024) return "";
                    result.write(block, 0, n);
                }
                return authorized() ? new String(result.toByteArray(), StandardCharsets.UTF_8) : "";
            }
        } catch (IOException | RuntimeException failure) {
            return "";
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return "";
        } finally {
            if (process != null) process.destroyForcibly();
            if (log != null) log.delete();
        }
    }
}
