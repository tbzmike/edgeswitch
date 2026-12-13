package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.Build;
import java.io.File;

final class WindowControls {
    private static String cacheKey;
    private static int verified=-1;
    private static boolean pixelVerified;
    private WindowControls(){}
    private static String key(){
        return ShizukuEnable.allowed()?Build.FINGERPRINT+":"+Build.VERSION.SDK_INT:null;
    }
    static synchronized int splitProbe(){
        String now=key();
        return now!=null&&now.equals(cacheKey)?verified:-1;
    }
    static synchronized void rememberSplit(int value){
        String now=key();
        if(now!=null&&value>=0){cacheKey=now;verified=value;}
    }
    static boolean supportsAutomaticSplit(Context c){
        return pixelReady(c)||splitProbe()==1;
    }
    static boolean pixelReady(Context c){return pixelVerified&&NativeSplitRequest.compatible(c);}
    static void rememberPixel(boolean ready){pixelVerified=ready;}
    static boolean canCheckSplit(){
        return Build.VERSION.SDK_INT>=35&&Build.VERSION.SDK_INT<=36&&ShizukuEnable.allowed();
    }
    static boolean nativeSplitAdvertised(Context c){
        if(Build.VERSION.SDK_INT<24)return false;
        try{
            int id=c.getResources().getIdentifier("config_supportsSplitScreenMultiWindow","bool","android");
            return id!=0&&c.getResources().getBoolean(id);
        }catch(RuntimeException unavailable){return false;}
    }
    static boolean floating(Context c){
        return FloatActivity.supported(c)&&(fr.neamar.kiss.freeform.EdgeWindowRoot.restoreConsent(c)||rootExecutable());
    }
    static boolean rootExecutable(){
        String path=System.getenv("PATH");
        if(path==null)return false;
        for(String dir:path.split(":"))if(!dir.isEmpty()&&new File(dir,"su").canExecute())return true;
        return false;
    }
    static boolean archiveImport(Context c){
        return NotificationArchiveImport.supported()&&(NotificationArchiveStore.last(c)>0||rootExecutable());
    }
}
