package za.co.edgeswitch.sidebar;
public final class SidebarRecoveryPolicyTest {
    private static void require(boolean b){if(!b)throw new AssertionError("Sidebar recovery policy");}
    public static void main(String[] args) {
        require(SidebarRecoveryPolicy.isHonor("HONOR","HONOR"));
        require(SidebarRecoveryPolicy.isHonor("HUAWEI","Honor"));
        require(SidebarRecoveryPolicy.isHonor(" Honor ",null));
        require(!SidebarRecoveryPolicy.isHonor("Xiaomi","Redmi"));
        require(!SidebarRecoveryPolicy.isHonor("Google","google"));
        require(!SidebarRecoveryPolicy.isHonor("HUAWEI","HUAWEI"));
        require(!SidebarRecoveryPolicy.isHonor(null,null));
        for(boolean honor:new boolean[]{false,true})for(boolean running:new boolean[]{false,true})
            for(boolean wanted:new boolean[]{false,true}) {
                require(SidebarRecoveryPolicy.sticky(honor,running,wanted)==(honor&&running&&wanted));
                require(SidebarRecoveryPolicy.recover(honor,wanted,running)==(honor&&wanted&&running));
            }
        System.out.println("HONOR-only recovery, explicit stop, permission denial and non-HONOR isolation passed.");
    }
}
