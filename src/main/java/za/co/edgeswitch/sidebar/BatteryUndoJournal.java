package za.co.edgeswitch.sidebar;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** One local, verified bulk operation. This does not manage the Android allowlist itself. */
final class BatteryUndoJournal {
    static final class Install {
        final int uid;
        final long installed,updated,version;
        Install(int uid,long installed,long updated,long version){
            if(uid<10000||installed<=0||updated<=0||version<0)throw new IllegalArgumentException("Invalid install identity");
            this.uid=uid;this.installed=installed;this.updated=updated;this.version=version;
        }
        @Override public boolean equals(Object other){
            if(!(other instanceof Install))return false;
            Install b=(Install)other;
            return uid==b.uid&&installed==b.installed&&updated==b.updated&&version==b.version;
        }
        @Override public int hashCode(){return java.util.Objects.hash(uid,installed,updated,version);}
    }
    final boolean applied;
    final Map<String,Install> packages;
    BatteryUndoJournal(boolean applied,Map<String,Install> packages){
        this.applied=applied;
        this.packages=Collections.unmodifiableMap(new LinkedHashMap<>(packages));
    }
    boolean restore(String name,Install installed,Boolean exempt){
        Install saved=packages.get(name);
        return saved!=null&&saved.equals(installed)&&Boolean.valueOf(applied).equals(exempt);
    }
    String encode(){
        StringBuilder out=new StringBuilder(applied?"1":"0");
        for(Map.Entry<String,Install> row:packages.entrySet()){
            Install i=row.getValue();
            out.append('\n').append(row.getKey()).append(',').append(i.uid).append(',')
                    .append(i.installed).append(',').append(i.updated).append(',').append(i.version);
        }
        return out.toString();
    }
    static BatteryUndoJournal decode(String data){
        if(data==null||data.isEmpty())return null;
        String[] lines=data.split("\n",-1);
        if(lines.length<2||!("1".equals(lines[0])||"0".equals(lines[0])))return null;
        Map<String,Install> entries=new LinkedHashMap<>();
        try{
            for(int pos=1;pos<lines.length;pos++){
                String[] row=lines[pos].split(",",-1);
                if(row.length!=5||!BatteryOptimizationPolicy.validName(row[0])||entries.containsKey(row[0]))return null;
                entries.put(row[0],new Install(Integer.parseInt(row[1]),Long.parseLong(row[2]),
                        Long.parseLong(row[3]),Long.parseLong(row[4])));
            }
        }catch(IllegalArgumentException invalid){return null;}
        return new BatteryUndoJournal("1".equals(lines[0]),entries);
    }
}
