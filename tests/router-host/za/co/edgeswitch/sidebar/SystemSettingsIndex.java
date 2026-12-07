package za.co.edgeswitch.sidebar;
import android.content.Context;
import android.content.Intent;
import android.os.CancellationSignal;
import java.util.Collections;
import java.util.List;
final class SystemSettingsIndex {
    static List<SystemPages.Page> discover(Context c,CancellationSignal x){return Collections.emptyList();}
    static List<SystemPages.Page> cached(Context c){return Collections.emptyList();}
    static void commit(Context c,List<SystemPages.Page> pages){}
    static Intent resolve(Context c,SystemPages.Page p){return null;}
}
