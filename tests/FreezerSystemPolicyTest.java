package za.co.edgeswitch.sidebar;

import java.util.Set;

final class FreezerSystemPolicyTest {
    public static void main(String[] args) {
        Set<String> live=Set.of("com.example.home","com.example.keyboard","com.example.admin","vendor.phone.default","vendor.phone.system","vendor.messages.default","vendor.emergency.dialer");
        check(false,"com.google.android.gm",10104,false,live);
        check(false,"com.google.android.gm",1010104,false,live);
        check(false,"com.android.deskclock",10213,false,live);
        check(false,"vendor.preinstalled.notes",10213,false,live);
        check(true,"android",10123,false,live);
        check(true,"com.android.systemui",10123,false,live);
        check(true,"com.android.settings",10123,false,live);
        check(true,"com.google.android.permissioncontroller",10123,false,live);
        check(true,"com.example.home",10245,false,live);
        check(true,"com.example.keyboard",10246,false,live);
        check(true,"com.example.admin",10247,false,live);
        for(String role:Set.of("vendor.phone.default","vendor.phone.system","vendor.messages.default","vendor.emergency.dialer"))
            check(true,role,10249,false,live);
        check(true,"com.vendor.os.module",10400,true,live);
        check(true,"com.vendor.platformprocess",101000,false,live);
        check(true,"com.vendor.unknown", -1,false,live);
        System.out.println("PASS: Gmail and other preinstalled apps are selectable, not OS components or active recovery apps.");
    }
    private static void check(boolean expected,String name,int uid,boolean apex,Set<String> live) {
        if(expected!=FreezerSystemPolicy.protectedPackage(name,uid,apex,live))
            throw new AssertionError(name);
    }
}
