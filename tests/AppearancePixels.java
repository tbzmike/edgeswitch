package za.co.edgeswitch.sidebar;

import java.io.File;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

/** Checks real rendered pixels in an Android screenshot, not just theme preferences. */
public final class AppearancePixels {
    public static void main(String[] args) throws Exception {
        BufferedImage img=ImageIO.read(new File(args[0]));
        boolean dark=Boolean.parseBoolean(args[1]);
        AppearanceSpec.Tones tones=new AppearanceSpec.Tones(0xffcf5728,dark,true);
        if(count(img,tones.panel)<1000 || count(img,tones.accent)<300 || count(img,tones.outline)<100)
            throw new AssertionError("Expected custom "+(dark?"dark":"light")+" outlined panel; counts panel="
                    +count(img,tones.panel)+" accent="+count(img,tones.accent)+" outline="+count(img,tones.outline));
        System.out.println("PASS: actual "+(dark?"dark":"light")+" panel renders custom color and Outline borders.");
    }
    private static int count(BufferedImage image,int color){
        int n=0;
        for(int y=0;y<image.getHeight();y++) for(int x=0;x<image.getWidth();x++)
            if(image.getRGB(x,y)==color)n++;
        return n;
    }
}
