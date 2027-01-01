package za.co.edgeswitch.sidebar;
public final class AppLockPreinstalledPolicyTest {
    public static void main(String[] args){
        String[] ordinary={"com.android.calculator2","com.google.android.calculator","com.sec.android.gallery3d","com.miui.gallery","com.oplus.calculator","com.hihonor.calculator", "com.google.android.youtube", "com.google.android.apps.youtube.music", "com.google.android.keep", "com.samsung.android.app.notes", "com.miui.notes", "com.android.calendar", "com.google.android.calendar", "com.samsung.android.calendar", "com.miui.calendar"};
        for(String pkg:ordinary){
            check(AppLockPreinstalledPolicy.eligible(pkg,true,true,false),pkg);
            check(!AppLockPreinstalledPolicy.eligible(pkg,false,true,false),"advanced off "+pkg);
            check(!AppLockPreinstalledPolicy.eligible(pkg,true,true,true),"critical role "+pkg);
            check(!AppLockPreinstalledPolicy.eligible(pkg,true,false,false),"not system "+pkg);
        }
        for(String pkg:new String[]{"android","com.android.settings","com.android.packageinstaller","com.google.android.permissioncontroller",
            "com.android.systemui","com.android.phone","com.android.contacts","com.android.documentsui","com.google.android.gms","unknown.vendor.settings"}){
            check(!AppLockPreinstalledPolicy.eligible(pkg,true,true,false),"protected or unknown "+pkg);
        }
        System.out.println((ordinary.length*4+10)+" conservative built-in App Lock policy checks passed.");
    }
    static void check(boolean yes,String label){if(!yes)throw new AssertionError(label);}
}
