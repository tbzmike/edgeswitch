package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;

final class ReleaseUpdater {
    private static final int MAX_RESPONSE_BYTES = 1024 * 1024;
    private static final int TIMEOUT_MS = 12_000;

    private ReleaseUpdater() {}

    /** Tap-driven only. The download and Android installation remain explicit in the browser. */
    static void check(Activity screen) {
        final String current;
        try {
            current = screen.getPackageManager().getPackageInfo(screen.getPackageName(), 0).versionName;
            ReleasePolicy.displayVersion(current);
        } catch (Exception failure) {
            Toast.makeText(screen, "Couldn't read your installed EdgeSwitch version.", Toast.LENGTH_LONG).show();
            return;
        }

        AlertDialog status = new AlertDialog.Builder(screen)
                .setTitle("EdgeSwitch updates")
                .setMessage("Checking GitHub for the latest public release…")
                .setNegativeButton("Cancel", null)
                .show();

        new Thread(() -> {
            final Result result;
            try {
                result = fetch(current);
            } catch (Exception failure) {
                screen.runOnUiThread(() -> finish(screen, status,
                        new Result("Couldn't check GitHub. Check your connection or try again later.", null)));
                return;
            }
            screen.runOnUiThread(() -> finish(screen, status, result));
        }, "EdgeSwitchReleaseCheck").start();
    }

    private static void finish(Activity screen, AlertDialog status, Result result) {
        if (screen.isFinishing() || screen.isDestroyed() || !status.isShowing()) return;
        status.dismiss();
        AlertDialog.Builder answer = new AlertDialog.Builder(screen)
                .setTitle("EdgeSwitch updates").setMessage(result.message)
                .setNegativeButton("Close", null);
        if(result.page!=null) {
            answer.setNeutralButton("Release notes",(dialog,which)->browse(screen,result.page));
            answer.setPositiveButton("Download APK",(dialog,which)->browse(screen,result.download));
        }
        answer.show();
    }

    private static void browse(Activity screen,String url) {
        try {
            Intent intent=new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE);
            screen.startActivity(intent);
        } catch(RuntimeException unavailable) {
            Toast.makeText(screen,"No browser could open the GitHub release.",Toast.LENGTH_LONG).show();
        }
    }

    private static Result fetch(String current) throws Exception {
        HttpsURLConnection connection = (HttpsURLConnection) new URL(ReleasePolicy.API).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(TIMEOUT_MS);
        connection.setReadTimeout(TIMEOUT_MS);
        connection.setRequestProperty("Accept", "application/vnd.github+json");
        connection.setRequestProperty("User-Agent", "EdgeSwitch-Android");
        long deadline = SystemClock.elapsedRealtime() + 2L * TIMEOUT_MS;
        try {
            int code = connection.getResponseCode();
            if (code == 404) return new Result("GitHub doesn't list a public stable EdgeSwitch release.", null);
            if (code == 403 || code == 429) {
                return new Result("GitHub limited the update check. Try again later.", null);
            }
            if (code != 200) throw new IOException("GitHub returned HTTP " + code);
            try (InputStream in = connection.getInputStream()) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                for (int n; (n = in.read(chunk)) != -1;) {
                    if (output.size() + n > MAX_RESPONSE_BYTES || SystemClock.elapsedRealtime() > deadline) {
                        throw new IOException("Release metadata exceeded its size or time limit");
                    }
                    output.write(chunk, 0, n);
                }
                return review(current, new JSONObject(new String(output.toByteArray(), StandardCharsets.UTF_8)));
            }
        } finally {
            connection.disconnect();
        }
    }

    static Result review(String current, JSONObject release) throws Exception {
        if (!Boolean.FALSE.equals(release.get("draft")) || !Boolean.FALSE.equals(release.get("prerelease"))) {
            throw new IOException("Expected a stable published release");
        }
        Object rawTag = release.get("tag_name");
        if (!(rawTag instanceof String)) throw new IOException("Expected a release tag");
        String tag = (String) rawTag;
        String latest = ReleasePolicy.displayVersion(tag);
        String versions = "Installed: " + ReleasePolicy.displayVersion(current)
                + "\nLatest public release: " + latest + "\n\n";
        if (ReleasePolicy.compare(tag, current) <= 0) {
            return new Result(versions + "No newer public update is available.", null);
        }
        JSONArray assets = release.getJSONArray("assets");
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset != null && "uploaded".equals(asset.optString("state"))
                    && asset.optLong("size", 0) > 0 && ReleasePolicy.apkName(asset.optString("name"))) {
                return new Result(versions+"Download the APK from GitHub, then open it to install. Android asks before "
                        +"installing and checks the APK against the EdgeSwitch version already installed.",
                        ReleasePolicy.releasePage(tag),ReleasePolicy.downloadPage(tag,asset.getString("name")));
            }
        }
        return new Result(versions + "This release doesn't have an installable EdgeSwitch APK listed.", null);
    }

    static final class Result {
        final String message;
        final String page,download;
        Result(String message,String page) { this(message,page,null); }
        Result(String message,String page,String download) {
            this.message=message;
            this.page=page;
            this.download=download;
        }
    }
}
