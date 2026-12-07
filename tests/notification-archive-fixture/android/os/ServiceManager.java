package android.os;
public final class ServiceManager {
    public static IBinder getService(String name) {
        if(!"notification".equals(name))throw new AssertionError("Unexpected service");
        return new IBinder() {};
    }
}
