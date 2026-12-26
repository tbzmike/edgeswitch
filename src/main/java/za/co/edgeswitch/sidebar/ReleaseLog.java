package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Offline, versioned release history. Only version headings are included in the reader. */
final class ReleaseLog {
    private static final Pattern HEADER=Pattern.compile("^##\\s+(?:(pixel-swipe-bridge-)?v)?(\\d+)\\.(\\d+)\\.(\\d+)(-[A-Za-z0-9-]+)?(?:\\s+(.*))?$");
    static final class Entry {
        final int major,minor,patch;
        final String heading,version,body;
        Entry(int major,int minor,int patch,String version,String heading,String body){
            this.major=major;this.minor=minor;this.patch=patch;this.heading=heading;
            this.version=version;this.body=body.trim();
        }
    }
    private ReleaseLog(){}
    static List<Entry> parse(String source,boolean published){
        ArrayList<Entry> entries=new ArrayList<>();
        Matcher active=null;
        StringBuilder body=new StringBuilder();
        String heading=null;
        for(String line:source.split("\\r?\\n",-1)){
            Matcher next=HEADER.matcher(line.trim());
            if(next.matches()){
                if(active!=null)add(entries,active,heading,body);
                active=next;heading=line.trim().substring(2).trim();body.setLength(0);
            }else if(!published&&(line.startsWith("# ")||line.startsWith("## "))){
                if(active!=null)add(entries,active,heading,body);
                active=null;heading=null;body.setLength(0);
            }else if(active!=null){
                if(body.length()>0)body.append('\n');
                body.append(line);
            }
        }
        if(active!=null)add(entries,active,heading,body);
        return sorted(entries);
    }
    static List<Entry> merge(List<Entry> published,List<Entry> source){
        java.util.LinkedHashMap<String,Entry> combined=new java.util.LinkedHashMap<>();
        for(Entry entry:published)combined.put(entry.version,entry);
        for(Entry entry:source){
            Entry publicEntry=combined.get(entry.version);
            if(publicEntry==null)combined.put(entry.version,entry);
            else if(!publicEntry.body.contains(entry.body)){
                combined.put(entry.version,new Entry(entry.major,entry.minor,entry.patch,entry.version,publicEntry.heading,
                        publicEntry.body+"\n\nSource release notes\n"+entry.body));
            }
        }
        return sorted(new ArrayList<>(combined.values()));
    }
    private static List<Entry> sorted(ArrayList<Entry> entries){
        entries.sort((left,right)->{
            int order=Integer.compare(right.major,left.major);
            if(order==0)order=Integer.compare(right.minor,left.minor);
            if(order==0)order=Integer.compare(right.patch,left.patch);
            return order;
        });
        return Collections.unmodifiableList(entries);
    }
    private static void add(List<Entry> entries,Matcher matcher,String heading,StringBuilder body){
        try{
            int major=Integer.parseInt(matcher.group(2)),minor=Integer.parseInt(matcher.group(3)),patch=Integer.parseInt(matcher.group(4));
            String prefix=matcher.group(1)==null?"":"pixel-swipe-bridge-v";
            String suffix=matcher.group(5)==null?"":matcher.group(5);
            entries.add(new Entry(major,minor,patch,prefix+major+"."+minor+"."+patch+suffix,heading,body.toString()));
        }
        catch(NumberFormatException ignored){/* Invalid version heading, not a release. */}
    }
    static boolean shouldShow(long firstInstalled,long lastUpdated,long currentVersion,long seenVersion){
        return firstInstalled>0&&lastUpdated>firstInstalled&&currentVersion>0&&seenVersion<currentVersion;
    }
}
