package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.util.AtomicFile;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import java.io.File;
import java.io.FileOutputStream;

/** Optional cosmetic lock-screen settings, selected explicitly by the owner.
 * One reduced local image, no original file, persistent URI, metadata or network access. */
final class AppLockAppearance {
    private static final String THEME="lock_screen_theme";
    static final String[] THEMES={"Follow EdgeSwitch","Midnight","Ocean","Jade","Orchid","Light cream"};
    private static final int MAX_SIDE=1080,MAX_BYTES=4*1024*1024;
    private AppLockAppearance(){}
    static int theme(Context c){
        int i=AppLockConfig.prefs(c).getInt(THEME,0);return i>=0&&i<THEMES.length?i:0;
    }
    static void setTheme(Context c,int i){
        if(i>=0&&i<THEMES.length)AppLockConfig.prefs(c).edit().putInt(THEME,i).apply();
    }
    static Ui.Palette palette(Context c){
        switch(theme(c)){
            case 1:return new Ui.Palette(c,false,new AppearanceSpec(2,5,0,0),true);
            case 2:return new Ui.Palette(c,false,new AppearanceSpec(2,1,0,0),true);
            case 3:return new Ui.Palette(c,false,new AppearanceSpec(2,2,0,0),true);
            case 4:return new Ui.Palette(c,false,new AppearanceSpec(2,4,0,0),true);
            case 5:return new Ui.Palette(c,false,new AppearanceSpec(1,AppearanceSpec.CUSTOM,0,0xffa58b64),false);
            default:return new Ui.Palette(c);
        }
    }
    private static File path(Context c){return new File(c.getNoBackupFilesDir(),"app_lock_background.png");}
    static boolean hasPhoto(Context c){File f=path(c);return f.isFile()&&f.length()>0&&f.length()<=MAX_BYTES;}
    static void clearPhoto(Context c){new AtomicFile(path(c)).delete();}
    static boolean save(Context c,Uri uri){
        if(uri==null||!"content".equals(uri.getScheme()))return false;
        Bitmap bitmap=null;FileOutputStream out=null;AtomicFile file=new AtomicFile(path(c));
        try{
            bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(),uri),(decoder,info,source)->{
                int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                if(w<=0||h<=0||w>32768||h>32768||(long)w*h>120_000_000L)throw new IllegalArgumentException("image too large");
                double scale=Math.min(1.0,MAX_SIDE/(double)Math.max(w,h));
                decoder.setTargetSize(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)));
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
            if(bitmap==null||bitmap.getWidth()>MAX_SIDE||bitmap.getHeight()>MAX_SIDE)return false;
            out=file.startWrite();if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))throw new java.io.IOException("encode");
            if(out.getChannel().size()>MAX_BYTES)throw new java.io.IOException("large background");
            file.finishWrite(out);out=null;return hasPhoto(c);
        }catch(Exception|OutOfMemoryError ignored){if(out!=null)file.failWrite(out);return false;}
        finally{if(bitmap!=null)bitmap.recycle();}
    }
    static View decorate(Context c,LinearLayout body,Ui.Palette palette){
        if(!hasPhoto(c))return body;
        Bitmap bitmap;try{bitmap=BitmapFactory.decodeFile(path(c).getAbsolutePath());}
        catch(RuntimeException|OutOfMemoryError bad){return body;}
        if(bitmap==null||bitmap.getWidth()>MAX_SIDE||bitmap.getHeight()>MAX_SIDE){if(bitmap!=null)bitmap.recycle();return body;}
        FrameLayout frame=new FrameLayout(c);frame.setBackgroundColor(palette.bg);
        ImageView image=new ImageView(c);image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setImageBitmap(bitmap);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        frame.addView(image,new FrameLayout.LayoutParams(-1,-1));
        View dim=new View(c);dim.setBackgroundColor((palette.bg&0x00ffffff)|0xbc000000);
        frame.addView(dim,new FrameLayout.LayoutParams(-1,-1));body.setBackgroundColor(Color.TRANSPARENT);
        frame.addView(body,new FrameLayout.LayoutParams(-1,-1));return frame;
    }
}
