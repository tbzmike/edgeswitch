package za.co.edgeswitch.sidebar;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import java.net.URI;
import java.util.Locale;

/** Offline recovery for a verified site whose Android association disappears
 * when its signed app is disabled. The general resolver uses Android's own
 * verified/selected domains first. This small seed cannot launch an activity;
 * the precise URL must resolve in the enabled package afterwards.
 *
 * Gmail's association and certificate fingerprints were checked from Google's
 * https://mail.google.com/.well-known/assetlinks.json (2026-12-22).
 */
final class SignedSiteAssociations {
    private SignedSiteAssociations(){}
    static boolean seeded(URI uri,String pkg,String sha){
        if(uri==null||sha==null||!"https".equals(uri.getScheme())
                ||!"mail.google.com".equalsIgnoreCase(uri.getHost())
                ||(uri.getPort()!=-1&&uri.getPort()!=443)
                ||uri.getPath()==null||!uri.getPath().startsWith("/mail/")
                ||!"com.google.android.gm".equals(pkg))return false;
        String fingerprint=sha.replace(":","").toLowerCase(Locale.ROOT);
        return fingerprint.equals("f0fd6c5b410f25cb25c3b53346c8972fae30f8ee7411df910480ad6b2d60db83")
                ||fingerprint.equals("1975b2f17177bc89a5dff31f9e64a6cae281a53dc1d1d59b1d147fe1c82afa00");
    }
    static boolean matches(PackageManager pm,URI link,String pkg){
        if(!"com.google.android.gm".equals(pkg)||!"mail.google.com".equalsIgnoreCase(link.getHost()))return false;
        try{
            PackageInfo info=pm.getPackageInfo(pkg,PackageManager.GET_SIGNING_CERTIFICATES
                    |PackageManager.MATCH_DISABLED_COMPONENTS|PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS);
            if(info.signingInfo==null)return false;
            Signature[] signers=info.signingInfo.getApkContentsSigners();
            if(signers==null||signers.length!=1)return false;
            byte[] hash=java.security.MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray());
            StringBuilder hex=new StringBuilder();
            for(byte b:hash)hex.append(String.format(Locale.ROOT,"%02x",b&255));
            return seeded(link,pkg,hex.toString());
        }catch(Exception unavailable){return false;}
    }
}
