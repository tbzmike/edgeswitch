package za.co.edgeswitch.sidebar;

import java.util.Arrays;

public final class EnableCommandTest {
    public static void main(String[] unused) {
        verify("com.example.clock",10398,"/system/bin/cmd package enable --user 0 com.example.clock");
        verify("com.example_Work.clock2",1010398,"/system/bin/cmd package enable --user 10 com.example_Work.clock2");
        deny("com.example.app; reboot",12345);
        deny("com.example.app\nreboot",12345);
        deny("--user",12345);
        deny("com.example.app",-1);
        deny(null,12345);
        System.out.println("EnableCommand: both routes passed 7 cases");
    }
    static void verify(String pkg,int uid,String shell) {
        if (!Arrays.equals(EnableCommand.forPackage(pkg,uid),new String[]{"su","-c",shell})) throw new AssertionError(pkg);
        if (!Arrays.equals(EnableCommand.forShell(pkg,uid),shell.split(" "))) throw new AssertionError(pkg);
        if (EnableCommand.forShell(pkg,uid).length != 6) throw new AssertionError("Only package enable is supported");
    }
    static void deny(String pkg,int uid) {
        try { EnableCommand.forPackage(pkg,uid); throw new AssertionError(pkg); }
        catch (IllegalArgumentException expected) { }
        try { EnableCommand.forShell(pkg,uid); throw new AssertionError(pkg); }
        catch (IllegalArgumentException expected) { }
    }
}
