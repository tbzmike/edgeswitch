package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;

import java.util.ArrayList;
import java.util.List;

/** Emulator-only sink for a native split request. The ROM-specific bridge is not available here. */
final class NativeSplitRequest {
    static final String LAUNCHER="com.google.android.apps.nexuslauncher";
    static final int NOT_READY=0, UNSUPPORTED=2, APP_CHANGED=3;
    interface Reply { void received(int result); }
    private static final List<String> calls=new ArrayList<>();
    public static synchronized String recorded() {return String.join("\n",calls);}
    private static java.lang.ref.WeakReference<SidebarService> sidebar=new java.lang.ref.WeakReference<>(null);
    public static SidebarService currentSidebar() {return sidebar.get();}
    static boolean compatible(Context context) {
        if(context instanceof SidebarService) sidebar=new java.lang.ref.WeakReference<>((SidebarService)context);
        return true;
    }
    static void probe(Context c,Handler h,Reply reply){h.post(()->reply.received(APP_CHANGED));}
    static void send(Context c,Handler h,ComponentName first,ComponentName second,Reply reply) {
        boolean ready=SavedAppPairs.activeLauncher(c,first)&&SavedAppPairs.activeLauncher(c,second);
        synchronized(NativeSplitRequest.class) {
            calls.add(first.flattenToShortString()+" + "+second.flattenToShortString()+" ready="+ready);
        }
        h.post(()->reply.received(ready?Activity.RESULT_OK:APP_CHANGED));
    }
}
