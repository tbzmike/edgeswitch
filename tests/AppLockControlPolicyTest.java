package za.co.edgeswitch.sidebar;
public final class AppLockControlPolicyTest{
    static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    public static void main(String[] args){
        long now=1_000;
        long five=AppLockControlPolicy.deadline(now,5);
        check(five==301_000,"five minutes");
        check(AppLockControlPolicy.deadline(now,15)==901_000,"fifteen minutes");
        check(AppLockControlPolicy.deadline(now,30)==1_801_000,"thirty minutes");
        check(AppLockControlPolicy.deadline(now,60)==0,"never indefinite");
        check(AppLockControlPolicy.deadline(Long.MAX_VALUE-1,30)==0,"overflow blocked");
        check(AppLockControlPolicy.active(five,now,true,true,true),"active when authorized detector and display");
        check(!AppLockControlPolicy.active(five,five,true,true,true),"expires exactly");
        check(!AppLockControlPolicy.active(five,now,false,true,true),"detector unavailable");
        check(!AppLockControlPolicy.active(five,now,true,false,true),"screen off");
        check(!AppLockControlPolicy.active(five,now,true,true,false),"credential unavailable or locked");
        check(!AppLockControlPolicy.active(now+AppLockControlPolicy.MAX_MS+1,now,true,true,true),"invalid long duration");
        check(AppLockControlPolicy.allowedOutcome("success"),"success");
        check(!AppLockControlPolicy.allowedOutcome("chat content"),"not free-form metadata");
        check(AppLockControlPolicy.validPackage("za.co.edgeswitch.sidebar"),"package ID");
        check(!AppLockControlPolicy.validPackage("com.whatsapp/ChatActivity"),"activity disallowed");
        check(!AppLockControlPolicy.validPackage("private conversation"),"not arbitrary text");
        java.util.Set<String> group=new java.util.HashSet<>(java.util.Arrays.asList("com.example.first","com.example.second"));
        check(AppLockControlPolicy.groupAllows(group,"com.example.first"),"selected group app");
        check(AppLockControlPolicy.groupAllows(group,"com.example.second"),"second selected group app");
        check(!AppLockControlPolicy.groupAllows(group,"com.example.third"),"unselected stays locked");
        check(!AppLockControlPolicy.groupAllows(group,"com.example.first/SomeActivity"),"feature separate");
        check(!AppLockControlPolicy.groupAllows(null,"com.example.first"),"no group grant");
        check(AppLockControlPolicy.HISTORY_LIMIT==100,"bounded history");
        System.out.println("PASS: temporary suspension duration, expiry, device state, and metadata restrictions.");
    }
}