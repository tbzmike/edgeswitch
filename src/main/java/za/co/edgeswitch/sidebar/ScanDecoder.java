package za.co.edgeswitch.sidebar;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import java.net.URI;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

/** Offline, bounded decoding. A result is plain data; it never dispatches an action. */
final class ScanDecoder {
    private static final Map<DecodeHintType,Object> NORMAL=new EnumMap<>(DecodeHintType.class);
    private static final Map<DecodeHintType,Object> THOROUGH=new EnumMap<>(DecodeHintType.class);
    static {
        NORMAL.put(DecodeHintType.POSSIBLE_FORMATS,Arrays.asList(
                BarcodeFormat.QR_CODE,BarcodeFormat.DATA_MATRIX,BarcodeFormat.AZTEC,
                BarcodeFormat.PDF_417,BarcodeFormat.MAXICODE,BarcodeFormat.RSS_14,
                BarcodeFormat.RSS_EXPANDED,BarcodeFormat.EAN_13,BarcodeFormat.EAN_8,
                BarcodeFormat.UPC_A,BarcodeFormat.UPC_E,BarcodeFormat.CODE_39,
                BarcodeFormat.CODE_93,BarcodeFormat.CODE_128,BarcodeFormat.ITF,BarcodeFormat.CODABAR));
        THOROUGH.putAll(NORMAL);
        THOROUGH.put(DecodeHintType.TRY_HARDER,Boolean.TRUE);
        THOROUGH.put(DecodeHintType.ALSO_INVERTED,Boolean.TRUE);
    }

    static Result frame(byte[] yuv,int width,int height,boolean retry){
        if(yuv==null||width<1||height<1||(long)width*height>yuv.length)return null;
        LuminanceSource source=new PlanarYUVLuminanceSource(yuv,width,height,0,0,width,height,false);
        Result result=decode(source,NORMAL);
        if(result!=null||!retry)return result;
        result=decode(source,THOROUGH);
        if(result!=null)return result;
        // A portrait 1-D barcode can run vertically in the camera sensor's landscape buffer.
        byte[] rotated=new byte[width*height];
        for(int y=0;y<height;y++)for(int x=0;x<width;x++)rotated[(width-1-x)*height+y]=yuv[y*width+x];
        return decode(new PlanarYUVLuminanceSource(rotated,height,width,0,0,height,width,false),THOROUGH);
    }

    static Result image(int[] pixels,int width,int height){
        if(pixels==null||width<1||height<1||(long)width*height!=pixels.length)return null;
        Result result=decode(new RGBLuminanceSource(width,height,pixels),THOROUGH);
        if(result!=null)return result;
        int[] rotated=new int[pixels.length];
        for(int y=0;y<height;y++)for(int x=0;x<width;x++)rotated[(width-1-x)*height+y]=pixels[y*width+x];
        return decode(new RGBLuminanceSource(height,width,rotated),THOROUGH);
    }

    private static Result decode(LuminanceSource source,Map<DecodeHintType,Object> hints){
        MultiFormatReader reader=new MultiFormatReader();
        try{return reader.decode(new BinaryBitmap(new HybridBinarizer(source)),hints);}
        catch(ReaderException malformed){return null;}
        finally{reader.reset();}
    }

    static URI route(String payload){
        if(payload==null)return null;
        URI web=SharedWebLinks.parse(payload,false);
        if(web!=null)return web;
        if(!payload.regionMatches(true,0,"mailto:",0,7)||payload.length()<=7)return null;
        URI mail=RouteInput.mail(payload);
        return mail==null||mail.getRawSchemeSpecificPart().startsWith("?")?null:mail;
    }

    static boolean retail(BarcodeFormat f,String value){
        return (f==BarcodeFormat.UPC_A||f==BarcodeFormat.UPC_E||f==BarcodeFormat.EAN_8||f==BarcodeFormat.EAN_13)
                &&value!=null&&value.matches("[0-9]{8,13}");
    }

    private ScanDecoder(){}
}
