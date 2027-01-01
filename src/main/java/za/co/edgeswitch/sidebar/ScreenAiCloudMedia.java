package za.co.edgeswitch.sidebar;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/** Future provider media wire validator; does not capture, read files or request recording.
 * No production entry point exists until a separately approved local safety/redaction
 * and preview pipeline is implemented and provider capability verified. */
final class ScreenAiCloudMedia {
    static final int IMAGE_MAX=768*1024,AUDIO_MAX=1920044;
    private ScreenAiCloudMedia(){}
    static boolean image(String mime,byte[] raw){
        if(raw==null||raw.length>IMAGE_MAX)return false;
        try{
            int w,h;
            ByteBuffer b=ByteBuffer.wrap(raw);
            if("image/png".equals(mime)){
                if(raw.length<33||!Arrays.equals(Arrays.copyOf(raw,8),new byte[]{(byte)137,80,78,71,13,10,26,10})
                        ||b.getInt(8)!=13||!ascii(raw,12,"IHDR"))return false;
                w=b.getInt(16);h=b.getInt(20);
            }else if("image/jpeg".equals(mime)){
                int n=raw.length;
                if(n<12||u(raw[0])!=255||u(raw[1])!=216||u(raw[n-2])!=255||u(raw[n-1])!=217)return false;
                w=h=0;int i=2;
                while(i+4<n){
                    if(u(raw[i++])!=255)return false;
                    while(i<n&&u(raw[i])==255)i++;
                    if(i>=n)return false;
                    int marker=u(raw[i++]);
                    if(marker==0xd9||marker==0xda||i+2>n)break;
                    int length=b.getShort(i)&0xffff;
                    if(length<2||i+length>n)return false;
                    if(marker==0xc0||marker==0xc1||marker==0xc2){
                        if(length<8)return false;
                        h=b.getShort(i+3)&0xffff;w=b.getShort(i+5)&0xffff;break;
                    }
                    i+=length;
                }
            }else return false;
            return w>=1&&h>=1&&w<=1536&&h<=1536&&(long)w*h<=2000000;
        }catch(RuntimeException malformed){return false;}
    }
    static boolean audio(String mime,byte[] raw){
        if(!"audio/wav".equals(mime)||raw==null||raw.length<46||raw.length>AUDIO_MAX)return false;
        try{
            ByteBuffer b=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
            return ascii(raw,0,"RIFF")&&ascii(raw,8,"WAVE")&&ascii(raw,12,"fmt ")&&ascii(raw,36,"data")
                    &&b.getInt(4)==raw.length-8&&b.getInt(16)==16&&b.getShort(20)==1&&b.getShort(22)==1
                    &&b.getInt(24)==16000&&b.getInt(28)==32000&&b.getShort(32)==2&&b.getShort(34)==16
                    &&b.getInt(40)==raw.length-44&&(raw.length-44)%2==0;
        }catch(RuntimeException malformed){return false;}
    }
    static boolean allowed(String mode){
        // Provider verification alone does not authorize media upload: this
        // build intentionally has no approved selected-media preview pipeline.
        return false;
    }
    private static int u(byte x){return x&255;}
    private static boolean ascii(byte[] a,int off,String s){
        if(off<0||off+s.length()>a.length)return false;
        for(int i=0;i<s.length();i++)if(u(a[off+i])!=s.charAt(i))return false;
        return true;
    }
}
