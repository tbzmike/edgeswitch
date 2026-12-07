package za.co.edgeswitch.sidebar;

import java.util.Arrays;
import java.util.Collections;

public final class ContactIndexMatchTest {
    private static void expect(boolean valid) {if(!valid) throw new AssertionError();}
    public static void main(String[] args) {
        final String label=SearchRank.key("Zöe de Klerk");
        final String[] words=label.split(" ");
        final java.util.List<String> numbers=Arrays.asList("27824551234","01234567890");
        for(String query:Arrays.asList("zoe de klerk","zoe","zoe kle","de kl","de klerk","oe er","not zoo","klerk zo","zklerk zoe","zoe kelrk","")) {
            int expected=SearchRank.score(query,label,"");
            int actual=new ContactIndexMatch.Query(query).rank(label,words,numbers);
            if(expected!=actual) throw new AssertionError(query+": expected "+expected+", got "+actual);
        }
        expect(ContactIndexMatch.digits("+27 (82) 455-1234").equals("27824551234"));
        expect(ContactIndexMatch.digits("٠١٢-۳۴۵").equals("012345"));
        expect(new ContactIndexMatch.Query("082 455").rank(label,words,numbers)==SearchRank.NO_MATCH);
        expect(new ContactIndexMatch.Query("82 455").rank(label,words,numbers)==2);
        expect(new ContactIndexMatch.Query("012 345").rank(label,words,numbers)==2);
        expect(new ContactIndexMatch.Query("123").rank(label,words,Collections.emptyList())==SearchRank.NO_MATCH);
        expect(ContactIndexMatch.scoped(1,"phone","phone",SearchRank.NO_MATCH)==1);
        expect(ContactIndexMatch.scoped(1,"phone","sms",SearchRank.NO_MATCH)==SearchRank.NO_MATCH);
        expect(ContactIndexMatch.scoped(SearchRank.NO_MATCH,"phone","sms",2)==2);
        expect(ContactIndexMatch.scoped(1,"","contacts",2)==1);
        System.out.println("PASS Contact index name rank, phone number matching, scoped actions and tag matches");
    }
}
