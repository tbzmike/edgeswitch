package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

/** On-demand Shizuku UserService. Only the signed-in app's own UID may use it. */
public final class ShizukuEnableService extends Binder {
    private static final String DESCRIPTOR = "za.co.edgeswitch.sidebar.ShizukuEnableService";
    private static final int ENABLE = IBinder.FIRST_CALL_TRANSACTION;
    private static final int DESTROY = 16777115;
    private final int clientUid;

    public ShizukuEnableService(Context appContext) {
        clientUid = appContext.getApplicationInfo().uid;
        attachInterface(null, DESCRIPTOR);
    }

    @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
            throws RemoteException {
        if (code == INTERFACE_TRANSACTION || (code != ENABLE && code != DESTROY)) {
            return super.onTransact(code, data, reply, flags);
        }
        int caller = Binder.getCallingUid();
        if (code == DESTROY) {
            if (caller != clientUid && caller != android.os.Process.myUid())
                throw new SecurityException("Unexpected Shizuku service owner");
            if (reply != null) reply.writeNoException();
            System.exit(0);
            return true;
        }
        if (caller != clientUid) throw new SecurityException("Unexpected EdgeSwitch client");
        data.enforceInterface(DESCRIPTOR);
        boolean enabled = false;
        java.lang.Process process = null;
        try {
            String name = data.readString();
            if (data.dataAvail() != 0 || "za.co.edgeswitch.sidebar".equals(name))
                throw new IllegalArgumentException("Invalid enable request");
            process = new ProcessBuilder(EnableCommand.forShell(name, caller))
                    .redirectErrorStream(true).start();
            enabled = process.waitFor(18, TimeUnit.SECONDS) && process.exitValue() == 0;
        } catch (IOException | IllegalArgumentException ignored) {
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } finally {
            if (process != null) process.destroyForcibly();
        }
        reply.writeNoException();
        reply.writeInt(enabled ? 1 : 0);
        return true;
    }

    static boolean enable(IBinder service, String pkg) throws RemoteException {
        Parcel in = Parcel.obtain(), out = Parcel.obtain();
        try {
            in.writeInterfaceToken(DESCRIPTOR);
            in.writeString(pkg);
            if (!service.transact(ENABLE, in, out, 0)) return false;
            out.readException();
            return out.readInt() != 0;
        } finally {
            out.recycle();
            in.recycle();
        }
    }
}
