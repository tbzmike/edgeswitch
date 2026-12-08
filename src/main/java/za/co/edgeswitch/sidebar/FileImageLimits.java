package za.co.edgeswitch.sidebar;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.ByteBuffer;
import java.util.Arrays;

/** Bounds encoded bytes and decoded pixel allocation before Android decodes the image. */
final class FileImageLimits {
    static final int MAX_BYTES=12*1024*1024;
    static final int MAX_OUTPUT_EDGE=1440;
    static final int MAX_OUTPUT_PIXELS=1536*1024;
    private static final int MAX_INPUT_EDGE=32768;
    private static final int MAX_INPUT_PIXELS=100_000_000;

    private FileImageLimits(){}

    static int[] fit(int width,int height){
        if(width<=0||height<=0||width>MAX_INPUT_EDGE||height>MAX_INPUT_EDGE
                ||(long)width*height>MAX_INPUT_PIXELS)
            throw new IllegalArgumentException("Image dimensions exceed preview limit");
        double scale=Math.min(1d,Math.min((double)MAX_OUTPUT_EDGE/Math.max(width,height),
                Math.sqrt((double)MAX_OUTPUT_PIXELS/((long)width*height))));
        return new int[]{Math.max(1,(int)(scale*width)),Math.max(1,(int)(scale*height))};
    }

    static ByteBuffer read(InputStream in,long knownLength,Runnable check) throws IOException {
        if(knownLength>MAX_BYTES)throw new IOException("Image exceeds preview limit");
        int size=0;
        byte[] data=new byte[knownLength>0?(int)knownLength:16*1024];
        for(;;) {
            check.run();
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Preview closed");
            if(size==data.length) {
                int one=in.read();
                if(one<0)break;
                if(size>=MAX_BYTES)throw new IOException("Image exceeds preview limit");
                data=Arrays.copyOf(data,Math.min(MAX_BYTES,Math.max(16*1024,size+size/2)));
                data[size++]=(byte)one;
            } else {
                int n=in.read(data,size,Math.min(64*1024,data.length-size));
                if(n<0)break;
                if(n==0) {
                    int one=in.read();
                    if(one<0)break;
                    data[size++]=(byte)one;
                } else size+=n;
            }
        }
        if(size==0)throw new IOException("Empty image");
        return ByteBuffer.wrap(data,0,size);
    }
}
