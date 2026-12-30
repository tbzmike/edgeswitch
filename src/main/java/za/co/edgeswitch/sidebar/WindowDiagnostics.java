package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.Build;
import android.provider.Settings;

/** User-visible, explicitly copied compatibility metadata; no URL or screen data. */
final class WindowDiagnostics {
    private WindowDiagnostics(){}
    private static volatile String last;
    static void remember(String text){last=text;}
    static String latest(Context c){
        String saved=last;return saved!=null?saved:describe(c,-1,false,null,false,WindowControls.splitProbe(),
                WindowControls.managedPopup(c),WindowControls.popup(c),false,"Open a chooser to capture the exact source task");
    }
    static String describe(Context c,int task,boolean external,String[] origin,boolean confirm,int capability,
                           boolean managed,boolean nativePopup,boolean split,String blocked){
        String provider="None / not authorized";
        if(ShizukuEnable.windowTaskAccess())try{
            provider=(EmbeddedShizukuProvider.isEmbedded()?"Built-in":"External")+" Shizuku "+(rikka.shizuku.Shizuku.getUid()==0?"root":"ADB");
        }catch(RuntimeException ignored){}
        return "EdgeSwitch "+version(c)+" window diagnostics\n"
                +"Device: "+Build.MANUFACTURER+" "+Build.MODEL+" · Android "+Build.VERSION.RELEASE+" (API "+Build.VERSION.SDK_INT+")\n"
                +"Firmware: "+Build.FINGERPRINT+"\n"
                +"Provider: "+provider+"\n"
                +"Managed root consent: "+managed+" · overlay permission: "+Settings.canDrawOverlays(c)+"\n"
                +"Freeform advertised: "+FloatActivity.supported(c)+" · native popup candidate: "+nativePopup+"\n"
                +"Split advertised: "+WindowControls.nativeSplitAdvertised(c)+" · confirmed by owner: "+WindowControls.userConfirmedSplit(c)+"\n"
                +"Pixel bridge compatible: "+NativeSplitRequest.compatible(c)+" · ready: "+WindowControls.pixelReady(c)+"\n"
                +"Exact split capability: "+(capability==1?"available":capability==0?"not advertised":"unavailable")+"\n"
                +"Chooser task: "+task+" · external: "+external+"\n"
                +"Original task: "+(origin==null?"not identified":origin[0]+" / "+origin[1]+(confirm?" (requires confirmation)":" (Android verified)"))+"\n"
                +"Split: "+(split?"ready":blocked)+"\n"
                +"No URLs, filenames, message text or credentials are included.";
    }
    static void copy(Context c,String text){
        android.content.ClipboardManager clipboard=c.getSystemService(android.content.ClipboardManager.class);
        if(clipboard!=null)clipboard.setPrimaryClip(android.content.ClipData.newPlainText("EdgeSwitch window diagnostics",text));
    }
    private static String version(Context c){try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}
        catch(Exception unavailable){return "unknown";}}
}
