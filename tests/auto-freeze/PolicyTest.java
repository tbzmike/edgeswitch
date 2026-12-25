package za.co.edgeswitch.sidebar;

import java.util.Collections;
import java.util.Set;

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
        for(String pkg:new String[]{"za.co.edgeswitch.sidebar","moe.shizuku.privileged.api","eu.darken.porter","com.rosan.dhizuku","x.y;id","",null}){
            try{EnableCommand.freezePackage(pkg,0);throw new AssertionError();}catch(IllegalArgumentException expected){}
        }
        check(EnableCommand.providerProtected("moe.shizuku.privileged.api"));
        check(EnableCommand.providerProtected("eu.darken.porter"));
        check(EnableCommand.providerProtected("com.rosan.dhizuku"));
        check(!EnableCommand.providerProtected("test.example.game"));
        check(EnableCommand.forPackage("moe.shizuku.privileged.api",0)[2].endsWith("enable --user 0 moe.shizuku.privileged.api"));
        String user="test.user", system="test.preinstalled", other="test.other";
        Set<String> users=Collections.singleton(user), systems=Collections.singleton(system), empty=Collections.emptySet();
        check(AutoFreezePolicy.scheduled(users,systems).size()==2);
        check(AutoFreezePolicy.scheduled(empty,systems).contains(system));
        check(AutoFreezePolicy.scheduled(users,users).size()==1);
        check(AutoFreezePolicy.selectedForType(user,false,users,systems));
        check(AutoFreezePolicy.selectedForType(system,true,users,systems));
        check(!AutoFreezePolicy.selectedForType(user,true,users,systems));
        check(!AutoFreezePolicy.selectedForType(system,false,users,systems));
        check(!AutoFreezePolicy.selectedForType(other,true,users,systems));
        for(String pkg:AutoFreezePolicy.scheduled(users,systems)){
            Set<String> match=Collections.singleton(pkg);
            check(AutoFreezePolicy.exceptionFor(pkg,match,empty)==AutoFreezePolicy.ExceptionRule.FOREGROUND);
            check(AutoFreezePolicy.exceptionFor(pkg,empty,match)==AutoFreezePolicy.ExceptionRule.NOTIFICATIONS);
            check(AutoFreezePolicy.exceptionFor(pkg,empty,empty)==AutoFreezePolicy.ExceptionRule.NONE);
        }
        Set<String> both=AutoFreezePolicy.scheduled(users,systems);
        check(AutoFreezePolicy.blocksIdle(false,both,users,empty));
        check(AutoFreezePolicy.blocksIdle(false,both,empty,systems));
        check(AutoFreezePolicy.blocksIdle(true,both,empty,empty));
        check(!AutoFreezePolicy.blocksIdle(false,both,Collections.singleton(other),empty));
        check(!AutoFreezePolicy.blocksIdle(false,both,empty,empty));
        Set<String> manyUsers=new java.util.TreeSet<>(), manySystem=new java.util.TreeSet<>();
        for(int n=0;n<1500;n++){manyUsers.add("test.user.app"+n);manySystem.add("test.system.app"+n);}
        Set<String> large=AutoFreezePolicy.scheduled(manyUsers,manySystem);
        check(large.size()==3000);
        AutoFreezePolicy.PassProgress progress=new AutoFreezePolicy.PassProgress();
        int count=0,passes=0;
        while(!progress.remaining(large).isEmpty()){
            passes++;
            for(String pkg:progress.remaining(large)){
                progress.complete(pkg);count++;
                if(count%47==0)break;
            }
        }
        check(count==3000&&passes>3&&progress.size()==3000);
        check(progress.remaining(Collections.singleton("test.new.app")).contains("test.new.app"));
        check(new AutoFreezePolicy.PassProgress().remaining(large).equals(large));
        check(AutoFreezePolicy.manualBudgetMs(1500)>AutoFreezePolicy.manualBudgetMs(128));
        check(AutoFreezePolicy.manualBudgetMs(Integer.MAX_VALUE)>0);
        System.out.println("PASS: 3,000 selected apps processed across resumable finite passes without count truncation.");
        System.out.println("PASS: scheduled selections, system-only schedules, and per-app exceptions for both categories.");
        System.out.println("Auto Freeze delay, safety gates, current-user command and package validation passed.");
    }
}
