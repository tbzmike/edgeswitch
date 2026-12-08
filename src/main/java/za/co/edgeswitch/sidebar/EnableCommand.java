package za.co.edgeswitch.sidebar;

final class EnableCommand {
    private EnableCommand() {}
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
        if ("za.co.edgeswitch.sidebar".equals(pkg)) throw new IllegalArgumentException("Cannot freeze EdgeSwitch");
        args[2]="disable-user";
        return args;
    }

    static String[] forShell(String pkg,int uid) {
        if (uid < 0 || pkg == null || !("android".equals(pkg) || pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")))
            throw new IllegalArgumentException("Invalid package or user");
        return new String[]{"/system/bin/cmd","package","enable","--user",Integer.toString(uid/100000),pkg};
    }
}
