package za.co.edgeswitch.sidebar;

final class EnableCommand {
    private EnableCommand() {}
    // Do not freeze the privilege providers EdgeSwitch itself relies on.
    // Defrosting a previously disabled provider remains allowed.
    static boolean providerProtected(String pkg) {
        return "moe.shizuku.privileged.api".equals(pkg)||"eu.darken.porter".equals(pkg)
                ||"com.rosan.dhizuku".equals(pkg);
    }

    // AOSP stores a UID as userId * PER_USER_RANGE + appId, including work profiles.
    static String[] forPackage(String pkg,int uid) {
        String[] args = forShell(pkg, uid);
        return new String[]{"su","-c",String.join(" ",args)};
    }

    static String[] freezePackage(String pkg,int uid) {
        return new String[]{"su","-c",String.join(" ",freezeForShell(pkg,uid))};
    }

    static String[] freezeForShell(String pkg,int uid) {
        String[] args=forShell(pkg,uid);
        if ("za.co.edgeswitch.sidebar".equals(pkg)||providerProtected(pkg)) throw new IllegalArgumentException("Cannot freeze a privilege provider");
        args[2]="disable-user";
        return args;
    }

    static String[] forShell(String pkg,int uid) {
        if (uid < 0 || pkg == null || !("android".equals(pkg) || pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")))
            throw new IllegalArgumentException("Invalid package or user");
        return new String[]{"/system/bin/cmd","package","enable","--user",Integer.toString(uid/100000),pkg};
    }
}
