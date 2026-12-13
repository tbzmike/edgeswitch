package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.Build;
import java.io.File;

final class WindowControls {
    static final String LAST_SCAN="window_device_last_scan";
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
    static synchronized void resetReadOnlyProbes(){
        verified=-1;
        cacheKey=null;
        pixelVerified=false;
    }
    static synchronized void rememberSplit(int value){
        String now=key();
        if(now!=null&&value>=0){cacheKey=now;verified=value;}
    }
    static boolean supportsAutomaticSplit(Context c){
        String route=key();
        return route!=null&&route.equals(Ui.prefs(c).getString("tested_split_firmware",""));
    }
    static void saveSplitTest(Context c,boolean passed){
        String route=key();
        if(passed&&route!=null)Ui.prefs(c).edit().putString("tested_split_firmware",route).apply();
        else Ui.prefs(c).edit().remove("tested_split_firmware").apply();
    }
    static String splitSummary(Context c){
        return supportsAutomaticSplit(c)?"Verified on this device":splitProbe()==1
                ?"Android controls found; split screen not verified":"Split screen not verified";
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
    private static final String POPUP_FIRMWARE="verified_native_popup_firmware";
    private static final String POPUP_BLOCK="native_popup_declined_firmware";
    static boolean popup(Context c){
        if(!canCheckSplit())return false;
        android.content.SharedPreferences p=Ui.prefs(c);
        return Build.FINGERPRINT.equals(p.getString(POPUP_FIRMWARE,""));
    }
    static boolean popup(Context c,android.content.ComponentName app){
        return popup(c)&&popupAppNotBlocked(c,app);
    }
    static boolean popupAppNotBlocked(Context c,android.content.ComponentName app){
        return app!=null&&!Build.FINGERPRINT.equals(
                Ui.prefs(c).getString(POPUP_BLOCK+":"+app.flattenToString(),""));
    }
    static void recordPopup(Context c,android.content.ComponentName app,int result){
        String block=POPUP_BLOCK+":"+app.flattenToString();
        if(result==PlatformSplitPair.OPEN)
            Ui.prefs(c).edit().putString(POPUP_FIRMWARE,Build.FINGERPRINT).remove(block).apply();
        else if(result==PlatformSplitPair.FAILED)
            Ui.prefs(c).edit().putString(block,Build.FINGERPRINT).apply();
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
