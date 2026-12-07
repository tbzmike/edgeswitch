package za.co.edgeswitch.sidebar;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class FileOpenPolicyTest {
    static void eq(Object got,Object want) {
        if(!java.util.Objects.equals(got,want)) throw new AssertionError(got+" != "+want);
    }
    public static void main(String[] args) throws Exception {
        eq(FileOpenPolicy.enabled(true,0),true);
        eq(FileOpenPolicy.enabled(false,0),false);
        eq(FileOpenPolicy.enabled(false,1),true);
        for(int state:new int[]{2,3,4,-1}) eq(FileOpenPolicy.enabled(true,state),false);
        eq(FileOpenPolicy.extension("My notes.MD"),"md");
        eq(FileOpenPolicy.extension(".txt"),"");
        eq(FileOpenPolicy.mime(null,null,"notes.MD"),"text/markdown");
        eq(FileOpenPolicy.mime("application/octet-stream",null,"notes.txt"),"text/plain");
        eq(FileOpenPolicy.mime("text/plain",null,"notes.MD"),"text/markdown");
        eq(FileOpenPolicy.mime("application/x-markdown",null,"notes.MD"),"text/markdown");
        eq(FileOpenPolicy.mime("application/x-empty",null,"empty.txt"),"text/plain");
        eq(FileOpenPolicy.mime("image/png","text/plain","disguised.txt"),"image/png");
        eq(FileOpenPolicy.mime("application/zip","text/plain","disguised.md"),"application/zip");
        eq(FileOpenPolicy.cleanMime("text/plain; charset=utf-8"),"text/plain");
        eq(FileOpenPolicy.cleanMime("*/*"),null);
        eq(FileOpenPolicy.cleanMime("text/plain\nunsafe"),null);
        eq(FileOpenPolicy.markdown("text/plain","notes.markdown"),true);
        eq(FileOpenPolicy.canPreview("text/html","page.html"),false);
        eq(FileOpenPolicy.canPreview("application/pdf","report.txt"),false);
        eq(FileOpenPolicy.defaultKey("text/plain","report.md"),"text/markdown");
        eq(FileOpenPolicy.defaultKey("text/plain","report.txt"),"text/plain");
        eq(FileOpenPolicy.defaultKey("application/octet-stream","unspecified"),null);
        eq(FileOpenPolicy.defaultKey("application/octet-stream","report.raw"),"application/octet-stream:raw");
        eq(FileOpenPolicy.readPreview(new ByteArrayInputStream("# Heading".getBytes(StandardCharsets.UTF_8))).text,"# Heading");
        eq(FileOpenPolicy.readPreview(new ByteArrayInputStream(new byte[]{(byte)239,(byte)187,(byte)191,65})).text,"A");
        eq(FileOpenPolicy.readPreview(new ByteArrayInputStream(new byte[]{(byte)255,(byte)254,65,0})).text,"A");
        eq(FileOpenPolicy.readPreview(new ByteArrayInputStream(new byte[]{(byte)254,(byte)255,0,65})).text,"A");
        byte[] large=new byte[FileOpenPolicy.PREVIEW_LIMIT+123];
        Arrays.fill(large,(byte)'x');
        ByteArrayInputStream in=new ByteArrayInputStream(large);
        FileOpenPolicy.Preview cut=FileOpenPolicy.readPreview(in);
        eq(cut.text.length(),FileOpenPolicy.PREVIEW_LIMIT);
        eq(cut.truncated,true);
        eq(in.available(),122);
        FileOpenPolicy.Preview exact=FileOpenPolicy.readPreview(new ByteArrayInputStream(Arrays.copyOf(large,FileOpenPolicy.PREVIEW_LIMIT)));
        eq(exact.truncated,false);
        try {
            FileOpenPolicy.readPreview(new ByteArrayInputStream(new byte[]{65,0,0,65}));
            throw new AssertionError("Binary incorrectly allowed");
        } catch(IOException expected) {}
        Thread.currentThread().interrupt();
        try {
            FileOpenPolicy.readPreview(new ByteArrayInputStream(new byte[]{65}));
            throw new AssertionError("Cancelled preview continued");
        } catch(java.io.InterruptedIOException expected) {
            Thread.interrupted();
        }
        System.out.println("File opener policy: conservative MIME & defaults, BOMs, text limits and cancel passed.");
    }
}
