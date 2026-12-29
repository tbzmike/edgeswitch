package za.co.edgeswitch.sidebar;

import java.util.Locale;

/** Pure fail-closed helpers; no Android/device identifiers are fetched here. */
final class AppLockTrustPolicy {
    static final long MAX_FIX_AGE_MS=15_000;
    static final float MAX_FIX_ACCURACY_M=30;
    static final int MIN_RADIUS_M=75, MAX_RADIUS_M=5000;

    private AppLockTrustPolicy(){}

    static String address(String raw){
        if(raw==null||!raw.matches("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}"))return null;
        String a=raw.toUpperCase(Locale.ROOT);
        if("02:00:00:00:00:00".equals(a)||"00:00:00:00:00:00".equals(a)||"FF:FF:FF:FF:FF:FF".equals(a))return null;
        return a;
    }

    static String wifiIdentity(String ssid,String bssid,int security,boolean authenticatedSecurity,boolean connected,boolean validated){
        String addr=address(bssid);
        if(!connected||!validated||!authenticatedSecurity||addr==null||ssid==null||ssid.length()<1||ssid.length()>130)return null;
        if(ssid.length()>=2&&ssid.startsWith("\"")&&ssid.endsWith("\""))ssid=ssid.substring(1,ssid.length()-1);
        if(ssid.isEmpty()||"<unknown ssid>".equalsIgnoreCase(ssid))return null;
        for(int i=0;i<ssid.length();i++)if(Character.isISOControl(ssid.charAt(i)))return null;
        return security+"\n"+addr+"\n"+ssid;
    }

    static String wifiLabel(String id){
        if(id==null)return "";
        String[] parts=id.split("\n",3);
        return parts.length==3?parts[2]+" ("+parts[1]+")":"Unknown network";
    }

    static boolean eligibleDevice(boolean deviceSecure,boolean deviceLocked,boolean interactive){
        return deviceSecure&&!deviceLocked&&interactive;
    }

    static boolean validCoordinates(double latitude,double longitude){
        return Double.isFinite(latitude)&&Double.isFinite(longitude)&&Math.abs(latitude)<=90&&Math.abs(longitude)<=180;
    }
    static boolean validFix(long now,long time,float accuracy,boolean mock){
        return !mock&&time>0&&now>=time&&now-time<MAX_FIX_AGE_MS&&Float.isFinite(accuracy)&&accuracy>0&&accuracy<=MAX_FIX_ACCURACY_M;
    }
    static boolean inside(double distance,float accuracy,int radius){
        return Double.isFinite(distance)&&distance>=0&&Float.isFinite(accuracy)&&accuracy>0&&accuracy<=MAX_FIX_ACCURACY_M
                &&radius>=MIN_RADIUS_M&&radius<=MAX_RADIUS_M&&distance+accuracy<=radius;
    }
}
