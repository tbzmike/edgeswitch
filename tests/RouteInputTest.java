package za.co.edgeswitch.sidebar;
import java.net.URI;
public final class RouteInputTest {
    private static void check(boolean condition){if(!condition)throw new AssertionError();}
    public static void main(String[] args){
        String original="mailto:test@example.com?subject=Order%20test&body=line1%0D%0Aline2";
        check(RouteInput.mail(original).toASCIIString().equals(original));
        check(RouteInput.mail("mailto:")!=null&&RouteInput.mail("MAILTO:?subject=Test")!=null);
        for(String invalid:new String[]{null,"https://takealot.com/","mailto://example.com/",
                "mailto:a@example.com#fragment","mailto:x%2","mailto:a b","mailto:a\n","intent:mailto:x"})
            check(RouteInput.mail(invalid)==null);
        URI a=SharedWebLinks.parse("HTTPS://www.Takealot.com/p?id=4&x=y",false);
        check(RouteInput.webKey(a).equals("website:https://www.takealot.com"));
        for(String different:new String[]{"http://www.takealot.com","https://takealot.com","https://www.takealot.com:444","https://www.takealot.com.evil.example"})
            check(!RouteInput.webKey(URI.create(different)).equals(RouteInput.webKey(a)));
        check(SharedWebLinks.parse("https://takealot.com@evil.example/",false)==null);
        check(SharedWebLinks.parse("intent://takealot.com/",false)==null);
        System.out.println("PASS: 18 incoming URL / compose and origin-isolation checks");
    }
}
