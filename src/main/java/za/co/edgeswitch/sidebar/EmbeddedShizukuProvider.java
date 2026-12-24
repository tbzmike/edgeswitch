package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import moe.shizuku.api.BinderContainer;
import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuProvider;

/**
 * Accept the built-in server only through the same Android shell-protected provider as the
 * external Shizuku API. A second running server cannot replace an existing live binding.
 * This avoids breaking an in-flight freeze or UserService call.
 */
public final class EmbeddedShizukuProvider extends ShizukuProvider {
    private static IBinder embedded;
    public static synchronized boolean isEmbedded() {
        return embedded != null && embedded == Shizuku.getBinder() && embedded.pingBinder();
    }
    @Override public Bundle call(String method, String arg, Bundle extras) {
        if (!"edgeswitch:sendEmbeddedBinder".equals(method)) return super.call(method,arg,extras);
        final int uid=Binder.getCallingUid();
        if (uid!=0 && uid!=2000 && uid!=1000) throw new SecurityException("Privileged engine delivery required");
        final Context context=getContext();
        if (context==null || extras==null || !context.createDeviceProtectedStorageContext()
                .getSharedPreferences("edgeswitch_engine_choice",Context.MODE_PRIVATE)
                .getBoolean("enabled",false)) return null;
        extras.setClassLoader(BinderContainer.class.getClassLoader());
        final BinderContainer container=extras.getParcelable("moe.shizuku.privileged.api.intent.extra.BINDER");
        final IBinder offered=container==null?null:container.binder;
        if (offered==null || !offered.pingBinder()) return null;
        synchronized(EmbeddedShizukuProvider.class){
            if (Shizuku.pingBinder() && Shizuku.getBinder()!=offered) return null;
            if (Shizuku.getBinder()!=offered) Shizuku.onBinderReceived(offered,context.getPackageName());
            if (Shizuku.getBinder()!=offered || !offered.pingBinder()) return null;
            embedded=offered;
        }
        return new Bundle();
    }
}
