package za.co.edgeswitch.sidebar;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class BluetoothRules {
    private BluetoothRules(){}
    private static final String RULE="device:", STATUS="status:";
    static final int MAX_DEVICES=12;
    static final class Rule {
        final String id, stored;
        final int disconnect;
        final List<String> connect,other;
        Rule(String id,String stored,int disconnect,List<String> connect,List<String> other){
            this.id=id;this.stored=stored;this.disconnect=disconnect;this.connect=connect;this.other=other;
        }
    }
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("bluetooth_enable_rules",0);}
    static boolean permitted(Context c){
        return Build.VERSION.SDK_INT<31||c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                ==PackageManager.PERMISSION_GRANTED;
    }
    static List<BluetoothDevice> paired(Context c){
        if(!permitted(c))return Collections.emptyList();
        try{
            BluetoothManager manager=c.getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
            return adapter==null?Collections.emptyList():new ArrayList<>(adapter.getBondedDevices());
        }catch(RuntimeException unavailable){return Collections.emptyList();}
    }
    static List<String> addresses(Context c){
        ArrayList<String> out=new ArrayList<>();
        for(String key:prefs(c).getAll().keySet())if(key.startsWith(RULE)){
            String address=BluetoothRulePolicy.address(key.substring(RULE.length()));
            if(address!=null)out.add(address);
        }
        Collections.sort(out);return out;
    }
    static Rule load(Context c,String address){
        String id=BluetoothRulePolicy.address(address);
        if(id==null)return null;
        String value=prefs(c).getString(RULE+id,null);
        if(value==null)return null;
        String[] f=value.split("\\|",-1);
        if(f.length!=3||!f[0].matches("[012]"))return null;
        List<String> on=packages(c,java.util.Arrays.asList(f[1].split(",")));
        List<String> off=packages(c,java.util.Arrays.asList(f[2].split(",")));
        int mode=Integer.parseInt(f[0]);
        if(!BluetoothRulePolicy.hasAction(mode,!on.isEmpty(),!off.isEmpty()))return null;
        return new Rule(id,value,mode,on,off);
    }
    static boolean save(Context c,String address,int mode,List<String> connect,List<String> other){
        String id=BluetoothRulePolicy.address(address);
        if(id==null||mode<0||mode>2)return false;
        List<String> a=packages(c,connect), b=packages(c,other);
        if(!BluetoothRulePolicy.hasAction(mode,!a.isEmpty(),!b.isEmpty()))return false;
        if(!prefs(c).contains(RULE+id)&&addresses(c).size()>=MAX_DEVICES)return false;
        prefs(c).edit().putString(RULE+id,mode+"|"+String.join(",",a)+"|"
                +(mode==BluetoothRulePolicy.ENABLE_OTHER?String.join(",",b):"")).apply();
        return true;
    }
    static boolean unchanged(Context c,Rule rule){
        return rule.stored.equals(prefs(c).getString(RULE+rule.id,null));
    }
    static void remove(Context c,String id){prefs(c).edit().remove(RULE+id).remove(STATUS+id).apply();}
    static String status(Context c,String id){return prefs(c).getString(STATUS+id,"");}
    static void status(Context c,String id,String message){
        if(load(c,id)!=null)prefs(c).edit().putString(STATUS+id,message).apply();
    }
    static boolean isRuleKey(String key){return key==null||key.startsWith(RULE);}
    static String ruleId(String key){return key==null?null:BluetoothRulePolicy.address(key.substring(RULE.length()));}
    private static List<String> packages(Context c,List<String> entries){
        Set<String> out=new LinkedHashSet<>();
        for(String pkg:entries){
            if(EnableRules.valid(c,pkg))out.add(pkg);
        }
        return new ArrayList<>(out);
    }
}
