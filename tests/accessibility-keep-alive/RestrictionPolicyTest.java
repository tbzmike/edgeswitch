package za.co.edgeswitch.sidebar;
import java.util.Objects;
public class RestrictionPolicyTest {
    static void eq(Object actual,Object expected){if(!Objects.equals(actual,expected))throw new AssertionError(actual+" expected "+expected);}
    public static void main(String[] args){
        eq(AccessibilityRestrictionPolicy.decide(36,3,false,null),AccessibilityRestrictionPolicy.ALLOWED);
        eq(AccessibilityRestrictionPolicy.decide(36,3,true,false),AccessibilityRestrictionPolicy.ALLOWED);
        eq(AccessibilityRestrictionPolicy.decide(36,3,true,true),AccessibilityRestrictionPolicy.DENIED);
        eq(AccessibilityRestrictionPolicy.decide(36,3,true,null),AccessibilityRestrictionPolicy.UNKNOWN);
        eq(AccessibilityRestrictionPolicy.decide(36,3,null,null),AccessibilityRestrictionPolicy.UNKNOWN);
        for(int sdk:new int[]{35,36})for(int mode:new int[]{0,3}){
            eq(AccessibilityRestrictionPolicy.decide(sdk,mode,null,false),AccessibilityRestrictionPolicy.ALLOWED);
            eq(AccessibilityRestrictionPolicy.decide(sdk,mode,null,true),AccessibilityRestrictionPolicy.DENIED);
            eq(AccessibilityRestrictionPolicy.decide(sdk,mode,null,null),AccessibilityRestrictionPolicy.UNKNOWN);
        }
        eq(AccessibilityRestrictionPolicy.decide(36,1,null,false),AccessibilityRestrictionPolicy.DENIED);
        eq(AccessibilityRestrictionPolicy.decide(36,1,false,false),AccessibilityRestrictionPolicy.DENIED);
        eq(AccessibilityRestrictionPolicy.decide(36,0,true,true),AccessibilityRestrictionPolicy.DENIED);
        eq(AccessibilityRestrictionPolicy.decide(35,3,false,null),AccessibilityRestrictionPolicy.ALLOWED);
        eq(AccessibilityRestrictionPolicy.decide(34,3,false,null),AccessibilityRestrictionPolicy.DENIED);
        eq(AccessibilityRestrictionPolicy.decide(34,0,null,null),AccessibilityRestrictionPolicy.ALLOWED);
        for(int result=1;result<=9;result++){
            eq(AccessibilityRecoveryOutcome.rootFallback(result,false),false);
            eq(AccessibilityRecoveryOutcome.rootFallback(result,true),result==AccessibilityRecoveryOutcome.POLICY_UNAVAILABLE||result==AccessibilityRecoveryOutcome.PROVIDER_UNAVAILABLE);
            eq(AccessibilityRecoveryOutcome.localRetry(result,1,true,2000,650),result==AccessibilityRecoveryOutcome.PROVIDER_UNAVAILABLE||result==AccessibilityRecoveryOutcome.LOCAL_RECHECK_REQUIRED);
            eq(AccessibilityRecoveryOutcome.localRetry(result,2,true,2000,650),false);
            eq(AccessibilityRecoveryOutcome.localRetry(result,1,false,2000,650),false);
            eq(AccessibilityRecoveryOutcome.localRetry(result,1,true,650,650),false);
        }
        System.out.println("PASS verified native enhanced-confirmation vs legacy restricted-setting policy, explicit denial, default and unavailable cases.");
        System.out.println("PASS only known pre-write incompatibility may use explicitly authorized root; bounded local retry never after restricted/uncertain mutation.");
    }
}
