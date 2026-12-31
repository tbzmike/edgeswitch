package za.co.edgeswitch.sidebar;
import java.util.*;
public final class ScopeTest {
    static void eq(Object actual,Object expected){if(!Objects.equals(actual,expected))throw new AssertionError(actual+" expected "+expected);}
    public static void main(String[] args){
        String scope=AccessibilityRuleScope.shortcut("select_text_on_screen"),signer=String.join("",Collections.nCopies(64,"a"));
        eq(AccessibilityRuleScope.decode(AccessibilityRuleScope.encode(scope)),scope);
        eq(AccessibilityRuleScope.match(scope,AccessibilityRuleScope.shortcut("other_tool"),signer,signer),false);
        eq(AccessibilityRuleScope.match(scope,null,signer,signer),false);
        eq(AccessibilityRuleScope.match(scope,scope,signer,String.join("",Collections.nCopies(64,"b"))),false);
        eq(AccessibilityRuleScope.match(scope,scope,signer,signer),true);
        eq(AccessibilityRuleScope.match(null,null,null,null),true);
        eq(AccessibilityRuleScope.shortcut("bad\nroute"),null);
        eq(AccessibilityRuleScope.decode("%%%%"),null);
        System.out.println("PASS exact publisher/launcher scope, owner signing identity and no package fallback.");
    }
}
