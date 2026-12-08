package za.co.edgeswitch.sidebar;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;

public final class FilePreviewTest {
    private static void check(boolean condition) {
        if(!condition)throw new AssertionError();
    }

    public static void main(String[] args)throws Exception {
        String source="# A title #\r\n\r\n- First\r\n  * Nested\r\n2. Second\r\n\r\n"
                +"After\r\n-----\r\n\r\n~~~ text\n# Literal\n- Literal\n~~~\n"
                +"<img src=remote>\n[Link](https://example.invalid/)\n![Image](remote)";
        MarkdownPreview.Document doc=MarkdownPreview.render(source);
        check(doc.text.equals("A title\n\n• First\n  • Nested\n2. Second\n\n"
                            +"After\n\n# Literal\n- Literal\n<img src=remote>\n"
                            +"[Link](https://example.invalid/)\n![Image](remote)"));
        check(doc.ranges.size()==7);
        check(doc.ranges.get(0).style==1);
        check(doc.ranges.get(1).style==MarkdownPreview.LIST);
        check(doc.ranges.get(4).style==2);
        check(doc.ranges.get(5).style==MarkdownPreview.CODE);
        check(MarkdownPreview.render("hello ###\n\n##Heading").text.equals("hello ###\n\n##Heading"));
        check(MarkdownPreview.render("# Header\n\n## Section\n\n- Item\n").text.equals("Header\n\nSection\n\n• Item\n"));

        check(FileOpenPolicy.canPreview("image/png","picture.png"));
        check(FileOpenPolicy.canPreview("image/jpeg","picture.jpg"));
        check(!FileOpenPolicy.canPreview("image/svg+xml","image.svg"));
        check(!FileOpenPolicy.canPreview("image/x-icon","image.ico"));
        int[] fitted=FileImageLimits.fit(8000,6000);
        check(fitted[0]<=1440&&fitted[1]<=1440&&(long)fitted[0]*fitted[1]<=FileImageLimits.MAX_OUTPUT_PIXELS);
        check(FileImageLimits.fit(24,42)[0]==24&&FileImageLimits.fit(24,42)[1]==42);
        try{FileImageLimits.fit(Integer.MAX_VALUE,Integer.MAX_VALUE);throw new AssertionError();}
        catch(IllegalArgumentException expected){/* Too many input pixels. */}
        ByteBuffer payload=FileImageLimits.read(new ByteArrayInputStream(new byte[]{2,1,3}),-1,()->{});
        check(payload.remaining()==3&&payload.get()==2&&payload.get()==1&&payload.get()==3);
        try{FileImageLimits.read(new ByteArrayInputStream(new byte[1]),FileImageLimits.MAX_BYTES+1,()->{});throw new AssertionError();}
        catch(IOException expected){/* Known oversize rejected before reading. */}
        try{FileImageLimits.read(new ByteArrayInputStream(new byte[FileImageLimits.MAX_BYTES+1]),-1,()->{});throw new AssertionError();}
        catch(IOException expected){/* Unknown length is also bounded. */}
        try{FileImageLimits.read(new ByteArrayInputStream(new byte[1]),-1,()->{throw new IllegalStateException();});throw new AssertionError();}
        catch(IllegalStateException expected){/* Cancellation checked before reading. */}
        System.out.println("PASS: local Markdown headings/lists/code; inert markup; raster limits, MIME scope and cancellation");
    }
}
