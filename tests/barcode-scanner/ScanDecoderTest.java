package za.co.edgeswitch.sidebar;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.Result;
import com.google.zxing.common.BitMatrix;
import java.util.Locale;

public final class ScanDecoderTest {
    public static void main(String[] args) throws Exception {
        String web="https://store.edgeswitch.example/product/qr?item=exact&source=image#details";
        check(BarcodeFormat.QR_CODE,web,276,276);
        check(BarcodeFormat.DATA_MATRIX,"EdgeSwitch example",276,276);
        check(BarcodeFormat.AZTEC,"EdgeSwitch example",276,276);
        check(BarcodeFormat.PDF_417,"EdgeSwitch example",360,270);
        check(BarcodeFormat.CODE_128,"EDGE123456",368,202);
        check(BarcodeFormat.EAN_13,"4006381333931",360,200);
        check(BarcodeFormat.EAN_8,"96385074",360,200);
        String found=ScanDecoder.route(web).toString();
        require(web.equals(found),"exact URI changed");
        require("mailto:sample@example.com?subject=hello%20there".equals(
                ScanDecoder.route("mailto:sample@example.com?subject=hello%20there").toString()),"email changed");
        for(String bad:new String[]{"javascript:alert(1)","file:///etc/passwd",
                "intent://fake/#Intent;scheme=https;end","otpauth://totp/not-a-link",
                "WIFI:T:WPA;S:example;P:private;;","https://safe.example@different.example/path",
                "mailto:","mailto:?body=x","prefix "+web,web+"\nfooter"})
            require(ScanDecoder.route(bad)==null,"unsafe data classified as link: "+bad);
        require(ScanDecoder.frame(new byte[1],10,10,true)==null,"malformed frame accepted");
        require(ScanDecoder.image(new int[1],10,10)==null,"malformed image accepted");
        System.out.println("PASS: scanner decodes seven formats offline, rotated barcode image and camera data, and only routes safe web/email links.");
    }
    private static void check(BarcodeFormat format,String content,int width,int height) throws Exception{
        BitMatrix matrix=new MultiFormatWriter().encode(content,format,width,height);
        width=matrix.getWidth();height=matrix.getHeight();
        int[] pixels=new int[width*height],rot=new int[pixels.length];
        byte[] frame=new byte[pixels.length],rotFrame=new byte[pixels.length];
        for(int y=0;y<height;y++)for(int x=0;x<width;x++){
            int color=matrix.get(x,y)?0xff000000:0xffffffff;
            pixels[y*width+x]=color;
            frame[y*width+x]=(byte)(color&0xff);
            rot[(width-1-x)*height+y]=color;
            rotFrame[(width-1-x)*height+y]=(byte)(color&0xff);
        }
        assertResult(ScanDecoder.image(pixels,width,height),format,content,"image");
        assertResult(ScanDecoder.frame(frame,width,height,true),format,content,"camera");
        assertResult(ScanDecoder.image(rot,height,width),format,content,"rotated image");
        assertResult(ScanDecoder.frame(rotFrame,height,width,true),format,content,"rotated camera");
    }
    private static void assertResult(Result result,BarcodeFormat type,String content,String input){
        require(result!=null&&type==result.getBarcodeFormat()&&content.equals(result.getText()),
                String.format(Locale.ROOT,"%s %s decoded as %s",input,type,result));
    }
    private static void require(boolean yes,String message){
        if(!yes)throw new AssertionError(message);
    }
}
