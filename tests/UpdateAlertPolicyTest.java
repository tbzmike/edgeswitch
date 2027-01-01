package za.co.edgeswitch.sidebar;
public final class UpdateAlertPolicyTest {
    private static void check(boolean yes){if(!yes)throw new AssertionError("Alert policy");}
    public static void main(String[] args){
        check(UpdateAlertPolicy.DAY==86400000L&&UpdateAlertPolicy.FLEX==21600000L);
        check(UpdateAlertPolicy.shouldNotify("1.0.94","v1.0.95","","",true));
        check(!UpdateAlertPolicy.shouldNotify("1.0.94","v1.0.94","","",true));
        check(!UpdateAlertPolicy.shouldNotify("1.0.94","v1.0.93","","",true));
        check(!UpdateAlertPolicy.shouldNotify("1.0.94","v1.0.95","1.0.95","",true));
        check(!UpdateAlertPolicy.shouldNotify("1.0.94","v1.0.95","1.0.96","",true));
        check(UpdateAlertPolicy.shouldNotify("1.0.94","v1.0.96","v1.0.95","",true));
        check(!UpdateAlertPolicy.shouldNotify("1.0.94","v1.0.95","","v1.0.95",true));
        check(!UpdateAlertPolicy.shouldNotify("1.0.94","v1.0.95","","",false));
        check(!UpdateAlertPolicy.shouldNotify("1.0.94","v1.0.95-preview","","",true));
        check(!UpdateAlertPolicy.shouldNotify("1.0.94","https://evil.example","","",true));
        check(UpdateAlertPolicy.shouldNotify("1.0.94","v1.0.95","invalid","invalid",true));
        System.out.println("PASS: daily cadence, stable newer only, checksum gate, monotonic dedup, existing downloads and invalid metadata.");
    }
}
