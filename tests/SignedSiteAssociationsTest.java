package za.co.edgeswitch.sidebar;
import java.net.URI;
final class SignedSiteAssociationsTest {
    private static void must(boolean pass){if(!pass)throw new AssertionError();}
    public static void main(String[] args){
        String google="f0fd6c5b410f25cb25c3b53346c8972fae30f8ee7411df910480ad6b2d60db83",pkg="com.google.android.gm";
        URI mail=URI.create("https://mail.google.com/mail/u/?authuser=example%40example.com#all/abcdef");
        must(SignedSiteAssociations.seeded(mail,pkg,google));
        must(SignedSiteAssociations.seeded(mail,pkg,"1975b2f17177bc89a5dff31f9e64a6cae281a53dc1d1d59b1d147fe1c82afa00"));
        must(!SignedSiteAssociations.seeded(mail,pkg,"00"));
        must(!SignedSiteAssociations.seeded(mail,"com.example.imposter",google));
        must(!SignedSiteAssociations.seeded(URI.create("https://mail.google.com.evil.example/mail/u/"),pkg,google));
        must(!SignedSiteAssociations.seeded(URI.create("https://mail.google.com/chat/"),pkg,google));
        must(!SignedSiteAssociations.seeded(URI.create("http://mail.google.com/mail/u/"),pkg,google));
        must(!SignedSiteAssociations.seeded(URI.create("https://mail.google.com:1234/mail/u/"),pkg,google));
        System.out.println("PASS: verified Gmail association uses Google's certificate and exact inbox origin/path; substitutes are rejected.");
    }
}
