package za.co.edgeswitch.sidebar;

public final class PolicyTest {
    private static void check(boolean yes) {if(!yes)throw new AssertionError();}
    public static void main(String[] args) {
        check(AutoFreezePolicy.validDelay(30));
        check(!AutoFreezePolicy.validDelay(0));
        check(!AutoFreezePolicy.due(30,50,1_800_049,false));
        check(AutoFreezePolicy.due(30,50,1_800_050,false));
        check(!AutoFreezePolicy.due(30,50,2_000_000,true));
        check(!AutoFreezePolicy.due(30,-1,2_000_000,false));
        check(!AutoFreezePolicy.safe(true,true,false,false));
        check(AutoFreezePolicy.safe(true,false,false,false));
        check(!AutoFreezePolicy.safe(false,false,true,false));
        check(!AutoFreezePolicy.safe(false,false,false,true));
        check(AutoFreezePolicy.manualTarget("test.example.vpn","edge.switch",true));
        check(AutoFreezePolicy.manualTarget("com.android.settings","edge.switch",true));
        check(!AutoFreezePolicy.manualTarget("edge.switch","edge.switch",true));
        check(!AutoFreezePolicy.manualTarget("test.uninstalled","edge.switch",false));
        check(EnableCommand.freezePackage("android",0)[2].endsWith("disable-user --user 0 android"));
        String[] cmd=EnableCommand.freezePackage("test.example.game",1000001);
        check(cmd.length==3&&cmd[2].equals("/system/bin/cmd package disable-user --user 10 test.example.game"));
        for(String pkg:new String[]{"za.co.edgeswitch.sidebar","x.y;id","",null}){
            try{EnableCommand.freezePackage(pkg,0);throw new AssertionError();}catch(IllegalArgumentException expected){}
        }
        System.out.println("Auto Freeze delay, safety gates, current-user command and package validation passed.");
    }
}
