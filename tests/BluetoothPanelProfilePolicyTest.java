package za.co.edgeswitch.sidebar;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public final class BluetoothPanelProfilePolicyTest {
    private static final String A="10:20:30:40:50:60";
    private static final String B="10:20:30:40:50:61";
    private static final String C="10:20:30:40:50:62";
    public static void main(String[] args){
        BluetoothPanelProfilePolicy connections=new BluetoothPanelProfilePolicy();
        Set<String> profiles=new HashSet<>(Arrays.asList(A,B));
        check(connections.active(profiles)==null,"No synthetic session before a link");
        connections.link("02:00:00:00:00:00",1,true);
        connections.link(C,1,true);
        check(connections.active(profiles)==null,"Ignore unconfigured profile links");
        connections.link(A,1,true);
        check(A.equals(connections.active(profiles)),"First configured device");
        connections.link(B,2,true);
        check(B.equals(connections.active(profiles)),"Most recent configured device wins");
        connections.link(A,2,true);
        check(B.equals(connections.active(profiles)),"Second transport is not a later physical connect");
        connections.link(B,2,false);
        check(A.equals(connections.active(profiles)),"Restore earlier still-connected profile");
        connections.link(A,0,false);
        check(A.equals(connections.active(profiles)),"Unknown transport cannot end an observed dual link");
        connections.link(A,1,false);
        check(A.equals(connections.active(profiles)),"First known disconnect keeps other transport");
        connections.link(A,2,false);
        check(connections.active(profiles)==null,"Final transport restores normal panel");
        check(C.equals(connections.active(Collections.singleton(C))),"Settings addition sees a previously observed rule link");
        connections.retain(profiles);
        check(connections.active(Collections.singleton(C))==null,"Removed watch forgets its observed link");
        connections.link(A,0,true);
        connections.remove(A);
        check(connections.active(profiles)==null,"Unpair removes active observation");
        connections.link(A,0,true);
        connections.link(B,2,true);
        connections.clear();
        check(connections.active(profiles)==null,"Radio off clears every profile");
        System.out.println("PASS: Bluetooth profile precedence, dual transports, fallback, configuration, unpair and radio-off.");
    }
    private static void check(boolean expected,String note){if(!expected)throw new AssertionError(note);}
}
