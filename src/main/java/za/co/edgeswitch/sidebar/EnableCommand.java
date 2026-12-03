package za.co.edgeswitch.sidebar;

final class EnableCommand {
    private EnableCommand() {}
    // AOSP stores a UID as userId * PER_USER_RANGE + appId, including work profiles.
    static String[] forPackage(String pkg,int uid) {
        if (uid < 0 || pkg == null || !pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"))
            throw new IllegalArgumentException("Invalid package or user");
        return new String[]{"su","-c","/system/bin/cmd package enable --user " + (uid/100000) + " " + pkg};
    }
}
