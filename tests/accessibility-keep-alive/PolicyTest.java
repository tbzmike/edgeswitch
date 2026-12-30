package za.co.edgeswitch.sidebar;
import java.util.*;
public class PolicyTest {
    static final String PKG="za.co.edgeswitch.fixture", A=PKG+"/"+PKG+".First",B=PKG+"/"+PKG+".Second", C=PKG+"/"+PKG+".Other", D="za.co.edgeswitch.keeper/.Service", E="za.co.edgeswitch.another/.Service";
    static void eq(Object actual,Object expected){if(!Objects.equals(actual,expected))throw new AssertionError(actual+" expected "+expected);}
    public static void main(String[] args){
        Set<String> chosen=new LinkedHashSet<>(Arrays.asList(A,B));
        eq(AccessibilityKeepAlivePolicy.component(PKG+"/.First"),A);
        eq(AccessibilityKeepAlivePolicy.parse(A+":"+PKG+"/.First"),null);
        eq(AccessibilityKeepAlivePolicy.parse(A+"::"+D),null);
        eq(AccessibilityKeepAlivePolicy.parse("invalid"),null);
        eq(AccessibilityKeepAlivePolicy.loss(D+":"+A+":"+B+":"+C,D,PKG,chosen),chosen);
        eq(AccessibilityKeepAlivePolicy.loss(D+":"+A+":"+B,D+":"+A,PKG,chosen),Collections.singleton(B));
        eq(AccessibilityKeepAlivePolicy.loss(D+":"+A+":"+B,D+":"+A+":"+B,PKG,chosen),Collections.emptySet());
        eq(AccessibilityKeepAlivePolicy.loss(D+":"+A+":"+B,A,PKG,chosen),null);
        eq(AccessibilityKeepAlivePolicy.loss(D+":"+A,D+":"+E,PKG,chosen),null);
        eq(AccessibilityKeepAlivePolicy.loss(D+":"+A,D,PKG,Collections.emptySet()),Collections.emptySet());
        eq(AccessibilityKeepAlivePolicy.append(D,PKG,chosen),D+":"+A+":"+B);
        eq(AccessibilityKeepAlivePolicy.append(D+":"+C,PKG,chosen),D+":"+C+":"+A+":"+B);
        eq(AccessibilityKeepAlivePolicy.append(D+":"+A,PKG,chosen),null);
        eq(AccessibilityKeepAlivePolicy.append(D,PKG,Collections.singleton(E)),null);
        eq(AccessibilityKeepAlivePolicy.append(D,PKG,Collections.emptySet()),null);
        System.out.println("PASS strict multi-service target-only subtraction and exact append; rejects unrelated or malformed authorization changes.");
    }
}
