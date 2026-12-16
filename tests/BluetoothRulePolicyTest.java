package za.co.edgeswitch.sidebar;

final class BluetoothRulePolicyTest {
    private static void equal(Object expected,Object got){
        if(!java.util.Objects.equals(expected,got))
            throw new AssertionError("Expected "+expected+" got "+got);
    }
    public static void main(String[] args){
        equal("AA:B2:C3:D4:E5:F6",BluetoothRulePolicy.address("aa:b2:c3:d4:e5:f6"));
        equal(null,BluetoothRulePolicy.address("02:00:00:00:00:00"));
        equal(null,BluetoothRulePolicy.address("FF:FF:FF:FF:FF:FF"));
        equal(null,BluetoothRulePolicy.address("AA:B2:C3:D4:E5:FZ"));
        equal(null,BluetoothRulePolicy.address("My car"));
        equal(true,BluetoothRulePolicy.hasAction(BluetoothRulePolicy.ENABLE_OTHER,false,true));
        equal(true,BluetoothRulePolicy.hasAction(BluetoothRulePolicy.ENABLE_OTHER,true,true));
        equal(false,BluetoothRulePolicy.hasAction(BluetoothRulePolicy.ENABLE_OTHER,true,false));
        equal(false,BluetoothRulePolicy.hasAction(BluetoothRulePolicy.RESTORE,false,false));
        equal(false,BluetoothRulePolicy.hasAction(BluetoothRulePolicy.NONE,false,false));
        equal(true,BluetoothRulePolicy.hasAction(BluetoothRulePolicy.NONE,true,false));
        equal(0,BluetoothRulePolicy.update(0,1,false));
        equal(1,BluetoothRulePolicy.update(0,1,true));
        equal(1,BluetoothRulePolicy.update(1,1,true));
        equal(3,BluetoothRulePolicy.update(1,2,true));
        equal(3,BluetoothRulePolicy.update(3,0,false));
        equal(2,BluetoothRulePolicy.update(3,1,false));
        equal(0,BluetoothRulePolicy.update(2,2,false));
        equal(0,BluetoothRulePolicy.update(4,0,false));
        System.out.println("PASS: exact Bluetooth IDs and deduplicated dual-transport connect/disconnect events.");
    }
}
