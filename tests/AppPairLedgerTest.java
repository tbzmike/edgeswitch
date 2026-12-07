package za.co.edgeswitch.sidebar;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public final class AppPairLedgerTest {
    static void eq(Object actual,Object expected) {
        if(!Objects.equals(actual,expected)) throw new AssertionError(actual+" != "+expected);
    }

    public static void main(String[] args) {
        String a="za.test.first/za.test.first.FirstActivity";
        String alias="za.test.first/za.test.first.Menu$Home";
        String b="za.test.second/za.test.second.SecondActivity";
        AppPairLedger.Pair ab=AppPairLedger.create(a,b);
        AppPairLedger.Pair ba=AppPairLedger.create(b,a);
        AppPairLedger.Pair aliasPair=AppPairLedger.create(alias,b);
        eq(AppPairLedger.create(a,alias),null);
        eq(AppPairLedger.create(a,"content://android/history"),null);
        eq(AppPairLedger.create(a,b+"\n"),null);
        eq(AppPairLedger.create(a,b+"\t"),null);
        eq(AppPairLedger.create(null,b),null);
        eq(AppPairLedger.pkg(a),"za.test.first");
        String state=AppPairLedger.save("",ab);
        eq(AppPairLedger.decode(state),Arrays.asList(ab));
        state=AppPairLedger.save(state,ba);
        eq(AppPairLedger.decode(state),Arrays.asList(ba,ab));
        state=AppPairLedger.save(state,ab);
        eq(AppPairLedger.decode(state),Arrays.asList(ab,ba));
        state=AppPairLedger.save(state,aliasPair);
        eq(AppPairLedger.decode(state),Arrays.asList(aliasPair,ab,ba));
        String corrupt="invalid\n"+state+state+a+"\t"+alias+"\n";
        eq(AppPairLedger.decode(corrupt),Arrays.asList(aliasPair,ab,ba));
        eq(AppPairLedger.decode(AppPairLedger.remove(corrupt,ab)),Arrays.asList(aliasPair,ba));
        for(int i=0;i<100;i++) state=AppPairLedger.save(state,
                AppPairLedger.create(a,"za.test.pkg"+i+"/za.test.pkg"+i+".Main"));
        List<AppPairLedger.Pair> capped=AppPairLedger.decode(state);
        eq(capped.size(),AppPairLedger.LIMIT);
        eq(capped.get(0).second,"za.test.pkg99/za.test.pkg99.Main");
        eq(capped.get(capped.size()-1).second,"za.test.pkg68/za.test.pkg68.Main");
        eq(AppPairLedger.decode("x".repeat(34000)).size(),0);
        System.out.println("App pairs: ordered exact components, duplicate/corrupt entries, removal and saved count limit passed.");
    }
}
