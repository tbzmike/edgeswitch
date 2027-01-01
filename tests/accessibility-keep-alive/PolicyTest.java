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
        String before=D+":"+A+":"+B+":"+C, first=D+":"+B+":"+C, second=D+":"+C;
        eq(AccessibilityKeepAlivePolicy.accumulatedLoss(before,before,first,PKG,chosen),Collections.singleton(A));
        eq(AccessibilityKeepAlivePolicy.accumulatedLoss(before,first,second,PKG,chosen),chosen);
        eq(AccessibilityKeepAlivePolicy.accumulatedLoss(before,first,D,PKG,chosen),chosen);
        eq(AccessibilityKeepAlivePolicy.accumulatedLoss(before,first,second+":"+A,PKG,chosen),null);
        eq(AccessibilityKeepAlivePolicy.accumulatedLoss(before,first,C,PKG,chosen),null);
        eq(AccessibilityKeepAlivePolicy.accumulatedLoss(before,first,second+":"+E,PKG,chosen),null);
        eq(AccessibilityKeepAlivePolicy.append(D,PKG,chosen),D+":"+A+":"+B);
        eq(AccessibilityKeepAlivePolicy.append(D+":"+C,PKG,chosen),D+":"+C+":"+A+":"+B);
        eq(AccessibilityKeepAlivePolicy.append(D+":"+A,PKG,chosen),null);
        eq(AccessibilityKeepAlivePolicy.append(D,PKG,Collections.singleton(E)),null);
        eq(AccessibilityKeepAlivePolicy.append(D,PKG,Collections.emptySet()),null);
        eq(AccessibilityKeepAlivePolicy.unchangedRetained(D+":"+A,D+":"+A,PKG,Collections.singleton(A)),true);
        eq(AccessibilityKeepAlivePolicy.unchangedRetained(D+":"+A,D,PKG,Collections.singleton(A)),false);
        eq(AccessibilityKeepAlivePolicy.unchangedRetained(D+":"+A,A+":"+D,PKG,Collections.singleton(A)),false);
        eq(AccessibilityKeepAlivePolicy.unchangedRetained(D+":"+A,D+":"+A+":"+E,PKG,Collections.singleton(A)),false);
        eq(AccessibilityKeepAlivePolicy.unchangedRetained(D+":"+A,D+":"+A,PKG,Collections.singleton(AccessibilityKeepAlivePolicy.component(D))),false);
        eq(AccessibilityKeepAlivePolicy.unchangedRetained(D+":"+A,D+":"+A,PKG,Collections.emptySet()),false);
        eq(AccessibilityKeepAlivePolicy.unchangedRetained(A,A,PKG,Collections.singleton(A)),true);
        String normalizedD=AccessibilityKeepAlivePolicy.component(D);
        eq(AccessibilityKeepAlivePolicy.restartRemoval(D+":"+A+":"+B,A,Collections.singleton(normalizedD)),D+":"+B);
        eq(AccessibilityKeepAlivePolicy.restartRemoval(D+":"+A+":"+B,A,new HashSet<>(Arrays.asList(normalizedD,A))),null);
        eq(AccessibilityKeepAlivePolicy.restartRemoval(A,A,Collections.emptySet()),null);
        eq(AccessibilityKeepAlivePolicy.restartRemoval(D+":"+A,A,Collections.singleton(E)),null);
        eq(AccessibilityKeepAlivePolicy.restartRemoval(D+":"+A,A,null),null);
        eq(AccessibilityKeepAlivePolicy.restartRemoval(D+":"+A,B,Collections.singleton(normalizedD)),null);
        eq(AccessibilityKeepAlivePolicy.removeExact(D+":"+A+":"+B,PKG,Collections.singleton(A)),D+":"+B);
        eq(AccessibilityKeepAlivePolicy.removeExact(A,PKG,Collections.singleton(A)),"");
        eq(AccessibilityKeepAlivePolicy.removeExact(D+":"+A,PKG,Collections.singleton(D)),null);
        eq(AccessibilityKeepAlivePolicy.removeExact(D+":"+A,PKG,Collections.singleton(B)),null);
        eq(AccessibilityKeepAlivePolicy.removeExact(D+":"+A+":"+B,PKG,chosen),D);
        eq(AccessibilityKeepAlivePolicy.removeExact(A+":"+PKG+"/.First",PKG,Collections.singleton(A)),null);
        System.out.println("PASS strict multi-service staged target-only monotonic subtraction and exact append; rejects re-additions, unrelated or malformed changes.");
    }
}
