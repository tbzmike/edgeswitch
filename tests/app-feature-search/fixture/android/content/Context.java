package android.content;
public final class Context {
    public static final int MODE_PRIVATE=0;
    private final SharedPreferences prefs=new SharedPreferences();
    private final android.content.pm.PackageManager pm=new android.content.pm.PackageManager();
    public final android.view.accessibility.AccessibilityManager accessibility=new android.view.accessibility.AccessibilityManager();
    public <T> T getSystemService(Class<T> c){return c.cast(accessibility);}
    public String getPackageName(){return "edgeswitch.fixture";}
    public android.content.pm.PackageManager getPackageManager(){return pm;}
    public SharedPreferences getSharedPreferences(String name,int mode){return prefs;}
    public int checkSelfPermission(String permission){return -1;}
}
