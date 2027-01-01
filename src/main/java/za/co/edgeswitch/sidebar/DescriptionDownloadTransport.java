package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import java.util.List;

final class DescriptionDownloadTransport {
    private DescriptionDownloadTransport() {}
    static List<ApplicationInfo> installed(Context context) {
        return context.getPackageManager().getInstalledApplications(AppLaunch.MATCH_INACTIVE);
    }
    static PickerStoreInfo.Result download(String pkg,String label,DescriptionStores store) {
        return PickerStoreInfo.download(pkg,label,store);
    }
}
