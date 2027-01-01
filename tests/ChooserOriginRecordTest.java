package za.co.edgeswitch.sidebar;
import java.io.BufferedReader;
import java.io.StringReader;
public class ChooserOriginRecordTest {
    private static String record="  * Hist  #0: ActivityRecord{ab123 u0 za.co.edgeswitch.sidebar/.WebLinkReceiver t42}\n"
            +"    launchedFromUid=10123 launchedFromPackage=com.example.source launchedFromFeature=null userId=0\n"
            +"    intent={act=android.intent.action.VIEW dat=https://private.example/synthetic}\n"
            +"    resultTo=ActivityRecord{ab124 u0 com.example.source/.View t21} resultWho=null\n"
            +"    launchFailed=false lastLaunchTime=-1s325ms\n";
    private static ChooserOriginRecord read(String raw)throws Exception{
        return ChooserOriginRecord.read(new BufferedReader(new StringReader(raw)),0,42,
                "za.co.edgeswitch.sidebar/.WebLinkReceiver",5000);
    }
    public static void main(String[] args)throws Exception{
        ChooserOriginRecord valid=read(record);
        if(valid==null||valid.uid!=10123||!valid.pkg.equals("com.example.source")||valid.sourceTask!=21)throw new AssertionError();
        ChooserOriginRecord alias=ChooserOriginRecord.read(new BufferedReader(new StringReader(record)),0,42,
                "za.co.edgeswitch.sidebar/.IncomingRouteActivity",5000);
        if(alias==null||!alias.pkg.equals("com.example.source"))throw new AssertionError();
        if(read(record.replace("t42}","t43}"))!=null||read(record.replace("u0 com.example.source","u10 com.example.source"))!=null
                ||read(record.replace("10123","2000"))!=null||read(record.replace("-1s325ms","-1m1s"))!=null
                ||read(record.replace("launchedFromUid=10123","untrusted=10123"))!=null
                ||read(record.replace("launchFailed=false lastLaunchTime=-1s325ms","launchFailed=false"))!=null)throw new AssertionError();
        System.out.println("PASS recorded exact chooser task/caller, wrong user/task, shell and stale/missing provenance rejection");
    }
}
