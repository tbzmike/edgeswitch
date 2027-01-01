package za.co.edgeswitch.sidebar;

import java.util.Locale;
import java.util.regex.Pattern;

final class BluetoothRulePolicy {
    static final int NONE=0, RESTORE=1, ENABLE_OTHER=2;
    private static final Pattern ADDRESS=Pattern.compile("(?:[0-9A-F]{2}:){5}[0-9A-F]{2}");
    private BluetoothRulePolicy() {}
    static String address(String input){
        if(input==null||input.length()!=17)return null;
        String value=input.toUpperCase(Locale.ROOT);
        return ADDRESS.matcher(value).matches()&&!value.equals("00:00:00:00:00:00")
                &&!value.equals("02:00:00:00:00:00")&&!value.equals("FF:FF:FF:FF:FF:FF")?value:null;
    }
    static boolean hasAction(int mode,boolean hasConnect,boolean hasDisconnect){
        if(mode==ENABLE_OTHER)return hasDisconnect;
        return (mode==NONE||mode==RESTORE)&&hasConnect;
    }
    static int update(int before,int transport,boolean connected){
        int bit=transport==1?1:transport==2?2:4;
        if(connected)return before|bit;
        // Older versions might omit the transport. Never refreeze halfway through
        // a known dual-transport connection on an ambiguous broadcast.
        if(bit==4&&Integer.bitCount(before)==1)return 0;
        int next=before&~bit;
        return (next&3)==0&&bit!=4?0:next;
    }
}
