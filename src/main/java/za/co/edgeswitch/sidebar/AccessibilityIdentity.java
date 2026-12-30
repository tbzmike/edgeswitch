package za.co.edgeswitch.sidebar;
import android.content.pm.*;
import java.security.MessageDigest;
import java.util.*;
final class AccessibilityIdentity {
    private AccessibilityIdentity(){}
    static String signer(PackageInfo info){
        try{
            Signature[] signatures=info.signingInfo==null?null:info.signingInfo.getApkContentsSigners();
            if(signatures==null||signatures.length==0||signatures.length>8)return null;
            ArrayList<String> keys=new ArrayList<>();
            for(Signature s:signatures)keys.add(hex(MessageDigest.getInstance("SHA-256").digest(s.toByteArray())));
            Collections.sort(keys);
            return hex(MessageDigest.getInstance("SHA-256").digest(String.join(":",keys).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        }catch(Exception invalid){return null;}
    }
    private static String hex(byte[] bytes){StringBuilder out=new StringBuilder(bytes.length*2); for(byte b:bytes)out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return out.toString();}
}
