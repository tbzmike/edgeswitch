package za.co.edgeswitch.sidebar;
final class WatchdogExitPolicyTest {
    public static void main(String[] a){
        for(int reason=0;reason<20;reason++)for(int status=0;status<16;status++){
            boolean expected=reason==3||(reason==2&&status==9);
            if(WatchdogExitPolicy.recover(reason,status)!=expected)throw new AssertionError(reason+"/"+status);
        }
        System.out.println("PASS: watchdog fails closed for deliberate, ambiguous and crash exits.");
    }
}
