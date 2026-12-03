package fr.neamar.kiss.freeform;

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
    public static synchronized void authorize() { authorized = true; }
    public static synchronized void revoke() { authorized = false; }
    static synchronized boolean authorized() { return authorized; }
    static synchronized Process open(String command) throws IOException {
        if (!authorized) throw new IOException("Window root has not been authorized");
        return new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
    }
    static boolean launchFreeform(File cache,String pkg,String activity,int user){
        String command=fr.neamar.kiss.utils.FreeformLaunchCommand.build(pkg,activity,user);
        return command!=null&&fr.neamar.kiss.utils.FreeformLaunchCommand.accepted(read(cache,command));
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
