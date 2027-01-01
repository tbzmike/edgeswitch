package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import java.util.ArrayList;
import java.util.List;

/** Fixed delayed responses for running the real foreground service and notification controls. */
final class DescriptionDownloadTransport {
    static List<ApplicationInfo> installed(Context unused) {
        List<ApplicationInfo> apps=new ArrayList<>();
        for(int i=0;i<18;i++)apps.add(fixture("user",i,ApplicationInfo.FLAG_HAS_CODE));
        for(int i=0;i<4;i++)apps.add(fixture("system",i,ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_HAS_CODE));
        apps.add(fixture("system",4,ApplicationInfo.FLAG_SYSTEM));
        apps.add(fixture("system",5,ApplicationInfo.FLAG_UPDATED_SYSTEM_APP|ApplicationInfo.FLAG_HAS_CODE));
        return apps;
    }
    private static ApplicationInfo fixture(String kind,int i,int flags){
        ApplicationInfo app=new ApplicationInfo();
        app.packageName="za.co.edgeswitch.fixture."+kind+String.format(java.util.Locale.ROOT,"%02d",i);
        app.nonLocalizedLabel=app.packageName;
        app.flags=flags;
        return app;
    }
    static PickerStoreInfo.Result download(String pkg,String label,DescriptionStores store){
        try{Thread.sleep(850);}
        catch(InterruptedException stopped){
            Thread.currentThread().interrupt();
            return new PickerStoreInfo.Result(null,PickerStoreInfo.Failure.CONNECTION);
        }
        return new PickerStoreInfo.Result(new StoreListingText("Fixture description for "+pkg,"",false),
                PickerStoreInfo.Failure.NONE);
    }
}
