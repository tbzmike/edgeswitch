package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.List;

/** The fixed allowlist operation never changes standby buckets or system-wide idle settings. */
final class BatteryOptimizationPolicy {
    static final int CHUNK=24;
    enum Access { ANDROID, SHIZUKU, ROOT }
    interface Read { Boolean exempt(String pkg); }
    interface Apply { void update(Access access,List<String> packages); }

    private BatteryOptimizationPolicy(){}
    static boolean target(String pkg,int uid,int ownerUid,boolean installed,boolean system,boolean updatedSystem){
        return installed&&!system&&!updatedSystem&&uid>=10000&&uid/100000==ownerUid/100000&&validName(pkg);
    }
    static boolean validName(String name){
        return name!=null&&name.length()<=255&&name.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)*");
    }
    static List<String> pending(List<String> input,boolean exempt,Read read){
        List<String> names=new ArrayList<>();
        for(String pkg:input){
            Boolean state=read.exempt(pkg);
            if(state!=null&&state!=exempt)names.add(pkg);
        }
        return names;
    }
    static void applyInOrder(List<String> input,boolean exempt,Read read,Apply stage){
        for(Access access:Access.values()){
            if(Thread.currentThread().isInterrupted())return;
            List<String> remaining=pending(input,exempt,read);
            if(remaining.isEmpty())return;
            stage.update(access,remaining);
        }
    }
    static String[] command(List<String> names,boolean exempt,boolean root){
        if(names.isEmpty()||names.size()>CHUNK)throw new IllegalArgumentException("Invalid batch size");
        List<String> argv=new ArrayList<>();
        argv.add("/system/bin/cmd");argv.add("deviceidle");argv.add("whitelist");
        for(String pkg:names){
            if(!validName(pkg))throw new IllegalArgumentException("Invalid package");
            argv.add((exempt?"+":"-")+pkg);
        }
        return root?new String[]{"su","-c","exec "+String.join(" ",argv)}:argv.toArray(new String[0]);
    }
}
