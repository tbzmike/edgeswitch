import java.io.File;
import javax.imageio.ImageIO;
public final class IconPixel {
    public static void main(String[] args)throws Exception{
        int pixel=ImageIO.read(new File(args[0])).getRGB(Integer.parseInt(args[1]),Integer.parseInt(args[2]));
        int r=pixel>>16&255,g=pixel>>8&255,b=pixel&255;
        boolean grey=Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<=4;
        boolean green=g>=150&&g-r>65&&g-b>65;
        if(!("grey".equals(args[3])?grey:green))throw new AssertionError("Icon color: "+Integer.toHexString(pixel)+" expected "+args[3]);
    }
}
