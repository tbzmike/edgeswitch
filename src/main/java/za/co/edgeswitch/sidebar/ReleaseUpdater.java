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

    /** Tap-driven, private download and Android installation with explicit confirmation. */
    static void check(Activity screen) {
        screen.startActivity(new Intent(screen,UpdateActivity.class));
    }

    static String installed(android.content.Context screen) throws Exception {
        String current=screen.getPackageManager().getPackageInfo(screen.getPackageName(),0).versionName;
        ReleasePolicy.displayVersion(current);return current;
    }

    static Result fetch(String current) throws Exception {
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
                    if (Thread.currentThread().isInterrupted())throw new IOException("Release check cancelled");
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
        JSONArray assets=release.getJSONArray("assets");
        JSONObject chosen=null; boolean sums=false;
        for(int i=0;i<assets.length();i++){
            JSONObject asset=assets.optJSONObject(i);
            if(asset==null||!"uploaded".equals(asset.optString("state")))continue;
            String name=asset.optString("name");
            if("SHA256SUMS.txt".equals(name)&&asset.optLong("size",0)>0&&asset.optLong("size",0)<=65536)sums=true;
            if(UpdateTransferPolicy.exactAsset(tag,name)&&UpdateTransferPolicy.validSize(asset.optLong("size",0)))chosen=asset;
        }
        if(chosen!=null){
            String name=chosen.getString("name");
            String digest=UpdateTransferPolicy.sha(chosen.optString("digest"));
            return new Result(versions+"Download securely inside EdgeSwitch. Android will confirm the verified installation.",
                    ReleasePolicy.releasePage(tag),ReleasePolicy.downloadPage(tag,name),tag,name,chosen.getLong("size"),digest,sums);
        }
        return new Result(versions + "This release doesn't have an installable EdgeSwitch APK listed.", null);
    }

    static final class Result {
        final String message,page,download,tag,name,digest;
        final long size;
        final boolean checksumFile;
        Result(String message,String page){this(message,page,null,null,null,0,"",false);}
        Result(String message,String page,String download,String tag,String name,long size,String digest,boolean checksumFile){
            this.message=message;this.page=page;this.download=download;this.tag=tag;this.name=name;
            this.size=size;this.digest=digest;this.checksumFile=checksumFile;
        }
        boolean downloadable(){return page!=null&&(!digest.isEmpty()||checksumFile);}
    }
}
