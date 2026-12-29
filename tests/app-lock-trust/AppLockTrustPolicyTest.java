package za.co.edgeswitch.sidebar;

public final class AppLockTrustPolicyTest {
    static void check(boolean ok,String detail){if(!ok)throw new AssertionError(detail);}
    public static void main(String[] args){
        String bssid="AA:BB:CC:DD:EE:11";
        String saved=AppLockTrustPolicy.wifiIdentity("\"Home\"",bssid,2,true,true,true);
        check(saved!=null&&saved.equals(AppLockTrustPolicy.wifiIdentity("Home",bssid.toLowerCase(),2,true,true,true)),"exact secure Wi-Fi identity");
        check(!saved.equals(AppLockTrustPolicy.wifiIdentity("Home","AA:BB:CC:DD:EE:12",2,true,true,true)),"SSID only is never trust");
        check(!saved.equals(AppLockTrustPolicy.wifiIdentity("Home",bssid,4,true,true,true)),"security type mismatch");
        check(AppLockTrustPolicy.wifiIdentity("Home",bssid,0,false,true,true)==null,"open Wi-Fi cannot trust");
        check(AppLockTrustPolicy.wifiIdentity("Home",bssid,2,true,false,true)==null,"disconnected");
        check(AppLockTrustPolicy.wifiIdentity("Home",bssid,2,true,true,false)==null,"not validated");
        check(AppLockTrustPolicy.wifiIdentity("Home","02:00:00:00:00:00",2,true,true,true)==null,"redacted BSSID");
        check(AppLockTrustPolicy.wifiIdentity("<unknown ssid>",bssid,2,true,true,true)==null,"redacted name");
        check(AppLockTrustPolicy.wifiIdentity("Bad\nSSID",bssid,2,true,true,true)==null,"invalid name");
        check(AppLockTrustPolicy.address("aa:bb:cc:dd:ee:ff").equals("AA:BB:CC:DD:EE:FF"),"address normalized");
        check(AppLockTrustPolicy.address("FF:FF:FF:FF:FF:FF")==null,"broadcast not trusted identity");
        check(!AppLockTrustPolicy.eligibleDevice(false,false,true),"insecure device");
        check(!AppLockTrustPolicy.eligibleDevice(true,true,true),"locked device");
        check(!AppLockTrustPolicy.eligibleDevice(true,false,false),"noninteractive");
        check(AppLockTrustPolicy.eligibleDevice(true,false,true),"secure interactive unlocked device");
        check(AppLockTrustPolicy.validFix(50_000,49_000,5,false),"fresh position");
        check(!AppLockTrustPolicy.validFix(50_000,35_000,5,false),"exact age deadline expires");
        check(!AppLockTrustPolicy.validFix(50_000,51_000,5,false),"future location");
        check(!AppLockTrustPolicy.validFix(50_000,49_000,5,true),"mock location");
        check(!AppLockTrustPolicy.validFix(50_000,49_000,31,false),"uncertain location");
        check(!AppLockTrustPolicy.validFix(50_000,49_000,Float.NaN,false),"invalid accuracy");
        check(AppLockTrustPolicy.inside(40,20,75),"distance plus uncertainty fits region");
        check(!AppLockTrustPolicy.inside(60,20,75),"uncertainty beyond region locks");
        check(!AppLockTrustPolicy.inside(20,5,10),"too small radius");
        check(!AppLockTrustPolicy.validCoordinates(Double.NaN,2),"malformed place");
        System.out.println("PASS: trusted-context identity, device security, freshness and uncertainty policy.");
    }
}
