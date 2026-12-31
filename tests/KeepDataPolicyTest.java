package za.co.edgeswitch.sidebar;
public final class KeepDataPolicyTest{
 public static void main(String[] args){
    require(KeepDataPolicy.exact(7,7,7,true,0,0),"confirmed explicit default/active SIM");
    require(!KeepDataPolicy.exact(7,8,7,true,1,1),"default changed");
    require(!KeepDataPolicy.exact(7,7,8,true,2,2),"opportunistic active SIM differs");
    require(!KeepDataPolicy.exact(7,7,7,false,1,1),"not active");
    require(KeepDataPolicy.exact(7,7,-1,true,1,1),"confirmed only active SIM/modem");
    require(!KeepDataPolicy.exact(7,7,-1,true,1,2),"ambiguous multi modem");
    require(!KeepDataPolicy.exact(7,7,-1,true,2,1),"ambiguous active SIM");
    require(!KeepDataPolicy.exact(-1,-1,-1,false,0,0),"missing SIM");
    require(KeepDataPolicy.canRestore(true,false,false,false,true,true),"explicit eligible request");
    require(!KeepDataPolicy.canRestore(false,false,false,false,true,true),"opt-out");
    require(!KeepDataPolicy.canRestore(true,true,false,false,true,true),"airplane");
    require(!KeepDataPolicy.canRestore(true,false,true,false,true,true),"admin");
    require(!KeepDataPolicy.canRestore(true,false,false,true,true,true),"roaming");
    require(!KeepDataPolicy.canRestore(true,false,false,false,false,true),"unknown operator");
    require(!KeepDataPolicy.canRestore(true,false,false,false,true,false),"SIM ambiguity");
    System.out.println("PASS: exact default/active SIM, sole-modem fallback, no airplane/admin/roaming/unknown identity writes.");
 }
 static void require(boolean b,String why){if(!b)throw new AssertionError(why);}
}
