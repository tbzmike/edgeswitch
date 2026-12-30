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
        eq(AccessibilityRestrictionPolicy.decide(36,1,false,false),AccessibilityRestrictionPolicy.DENIED);
        eq(AccessibilityRestrictionPolicy.decide(36,0,true,true),AccessibilityRestrictionPolicy.DENIED);
        eq(AccessibilityRestrictionPolicy.decide(35,3,false,null),AccessibilityRestrictionPolicy.ALLOWED);
        eq(AccessibilityRestrictionPolicy.decide(34,3,false,null),AccessibilityRestrictionPolicy.DENIED);
        eq(AccessibilityRestrictionPolicy.decide(34,0,null,null),AccessibilityRestrictionPolicy.ALLOWED);
        System.out.println("PASS verified native enhanced-confirmation vs legacy restricted-setting policy, explicit denial, default and unavailable cases.");
    }
}
