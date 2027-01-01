package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

final class BluetoothPanelProfiles {
    private static final String KEY="profile:";
    private static final int MAX_DEVICES=12, MAX_BYTES=131072;
    private BluetoothPanelProfiles(){}

    static final class Profile {
        final String id,title;
        final List<String> packages;
        Profile(String id,String title,List<String> packages){
            this.id=id;this.title=title;
            this.packages=Collections.unmodifiableList(new ArrayList<>(packages));
        }
        @Override public boolean equals(Object item){
            if(!(item instanceof Profile))return false;
            Profile other=(Profile)item;
            return id.equals(other.id)&&title.equals(other.title)&&packages.equals(other.packages);
        }
        @Override public int hashCode(){return Objects.hash(id,title,packages);}
    }

    static SharedPreferences prefs(Context c){return c.getSharedPreferences("bluetooth_panel_profiles",0);}
    static List<String> addresses(Context c){
        List<String> out=new ArrayList<>();
        for(String key:prefs(c).getAll().keySet())if(key.startsWith(KEY)){
            String id=BluetoothRulePolicy.address(key.substring(KEY.length()));
            if(id!=null&&key.equals(KEY+id))out.add(id);
        }
        Collections.sort(out);
        return out;
    }
    static Profile load(Context c,String address){
        String id=BluetoothRulePolicy.address(address);
        if(id==null)return null;
        String raw;
        try{raw=prefs(c).getString(KEY+id,null);}
        catch(ClassCastException invalid){return null;}
        if(raw==null||raw.length()>MAX_BYTES)return null;
        int split=raw.indexOf('\n');
        if(split<0)return null;
        List<String> packages=cleanPackages(c,java.util.Arrays.asList(raw.substring(split+1).split(",")));
        return packages.isEmpty()?null:new Profile(id,title(raw.substring(0,split)),packages);
    }
    static boolean save(Context c,String address,String name,List<String> packages){
        String id=BluetoothRulePolicy.address(address);
        if(id==null)return false;
        List<String> clean=cleanPackages(c,packages);
        if(clean.isEmpty())return false;
        String raw=title(name)+"\n"+String.join(",",clean);
        SharedPreferences prefs=prefs(c);
        if(raw.length()>MAX_BYTES||!prefs.contains(KEY+id)&&addresses(c).size()>=MAX_DEVICES)return false;
        prefs.edit().putString(KEY+id,raw).apply();
        return true;
    }
    static void remove(Context c,String address){
        String id=BluetoothRulePolicy.address(address);
        if(id!=null)prefs(c).edit().remove(KEY+id).apply();
    }

    static String title(String value){
        String cleaned=value==null?"":value.replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]"," ").trim();
        if(cleaned.length()>64)cleaned=cleaned.substring(0,64).trim();
        return cleaned.isEmpty()?"Paired Bluetooth device":cleaned;
    }
    private static List<String> cleanPackages(Context c,List<String> entries){
        LinkedHashSet<String> out=new LinkedHashSet<>();
        for(String pkg:entries)if(EnableRules.valid(c,pkg))out.add(pkg);
        return new ArrayList<>(out);
    }
}
