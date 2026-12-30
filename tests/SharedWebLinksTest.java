package za.co.edgeswitch.sidebar;
import java.net.URI;
import java.util.List;
final class SharedWebLinksTest {
    static void expect(String text,String... urls){
        List<URI> actual=SharedWebLinks.extract(text);
        if(actual.size()!=urls.length)throw new AssertionError(text+" -> "+actual);
        for(int i=0;i<urls.length;i++)if(!actual.get(i).toASCIIString().equals(urls[i]))
            throw new AssertionError(actual.get(i)+" != "+urls[i]);
    }
    public static void main(String[] args){
        expect("See this: (https://www.jw.org/finder?docid=123&srcid=chat).",
                "https://www.jw.org/finder?docid=123&srcid=chat");
        expect("two https://www.facebook.com/post/?v=2 and www.example.org/path.",
                "https://www.facebook.com/post/?v=2","https://www.example.org/path");
        expect("jw.org/finder?x=1","https://jw.org/finder?x=1");
        expect("Try https://example.org/Part_(test).","https://example.org/Part_(test)");
        expect("https://example.org/a https://example.org/a","https://example.org/a");
        expect("mailto:user@www.example.org");
        expect("javascript:alert(1)");
        expect("https://www.facebook.com@evil.example/");
        expect("Example without a link");
        String direct="HTTPS://example.org/a%2fb?token=Ab%2B#section!";
        expect(direct,"https://example.org/a%2fb?token=Ab%2B#section!");
        if(!direct.equals(SharedWebLinks.original(direct,SharedWebLinks.extract(direct).get(0))))throw new AssertionError("lost exact direct link");
        String prose="Look at (HTTPS://example.org/Path?q=A%2Fb#frag).";
        String original=SharedWebLinks.original(prose,SharedWebLinks.extract(prose).get(0));
        if(!"HTTPS://example.org/Path?q=A%2Fb#frag".equals(original))throw new AssertionError("lost exact shared link "+original);
        if(SharedWebLinks.original("file:///private.pdf",URI.create("https://example.org/"))!=null)throw new AssertionError("copied unrelated content");
        System.out.println("PASS: HTTP(S) URL extraction, prose punctuation, original query/fragment/case, link choice, and safe schemes.");
    }
}
