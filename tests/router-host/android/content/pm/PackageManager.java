package android.content.pm;
import android.content.Intent;
import java.util.Collections;
import java.util.List;
public class PackageManager {
    public static final int MATCH_DEFAULT_ONLY=0x00010000, MATCH_SYSTEM_ONLY=0x00100000;
    public static final int MATCH_DISABLED_COMPONENTS=512, MATCH_DISABLED_UNTIL_USED_COMPONENTS=32768;
    public static final int PERMISSION_GRANTED=0;
    public static final String FEATURE_WIFI="android.hardware.wifi", FEATURE_BLUETOOTH="android.hardware.bluetooth",
        FEATURE_NFC="android.hardware.nfc", FEATURE_TELEPHONY="android.hardware.telephony";
    public static final String FEATURE_FINGERPRINT="android.hardware.fingerprint", FEATURE_FACE="android.hardware.biometrics.face";
    public ResolveInfo preferred;
    public String rejectedAction;
    public List<ResolveInfo> choices=Collections.emptyList();
    public boolean feature=true,installed=true;
    public int lastFlags;
    public boolean hasSystemFeature(String value){return feature;}
    public ResolveInfo resolveActivity(Intent i,int flags){lastFlags=flags;return i.getAction().equals(rejectedAction)?null:preferred;}
    public List<ResolveInfo> queryIntentActivities(Intent i,int flags){lastFlags=flags;return i.getAction().equals(rejectedAction)?Collections.emptyList():choices;}
    public ApplicationInfo getApplicationInfo(String p,int flags) throws NameNotFoundException{
        if(!installed) throw new NameNotFoundException();
        return new ApplicationInfo();
    }
    public ActivityInfo getActivityInfo(android.content.ComponentName c,int flags) throws NameNotFoundException { throw new NameNotFoundException(); }
    public Intent getLaunchIntentForPackage(String p){return null;}
    public int getApplicationEnabledSetting(String p){return 0;}
    public int getComponentEnabledSetting(android.content.ComponentName c){return 0;}
    public static final int COMPONENT_ENABLED_STATE_DEFAULT=0, COMPONENT_ENABLED_STATE_ENABLED=1, COMPONENT_ENABLED_STATE_DISABLED=2, COMPONENT_ENABLED_STATE_DISABLED_USER=3, COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED=4;
    public static class NameNotFoundException extends Exception{}
}
