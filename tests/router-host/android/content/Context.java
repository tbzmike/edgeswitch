package android.content;
import android.content.pm.PackageManager;
public class Context {
    public SharedPreferences getSharedPreferences(String name,int mode){ throw new UnsupportedOperationException(); }
    public final PackageManager pm=new PackageManager();
    public PackageManager getPackageManager(){ return pm; }
    public int checkSelfPermission(String permission){return -1;}
}
