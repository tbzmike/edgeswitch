package za.co.edgeswitch.sidebar;

import java.io.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only activity records attached to a live UI process count. A running service is not a task. */
final class RecentTaskState {
    static final int FOREGROUND=2, IN_MEMORY=1, NOT_RUNNING=0;
    private static final Pattern RECORD=Pattern.compile("packageName=([A-Za-z0-9_.]+) processName=.*");
    private static final Pattern USER=Pattern.compile("launchedFromUid=.* userId=(\\d+)");
    private static final Pattern PROCESS=Pattern.compile("app=(?:ProcessRecord|WindowProcessController)\\x7B[^\\x7D]*? [1-9][0-9]*:[^\\x7D]+\\x7D.*");
    static Map<String,Integer> parse(Reader input,int user)throws IOException {
        BufferedReader lines=new BufferedReader(input);
        Map<String,Integer> states=new HashMap<>();
        String pkg=null,line;
        boolean header=false, attached=false, foreground=false, liveState=false, detail=false, ownUser=false;
        int count=0,records=0,details=0;
        while((line=lines.readLine())!=null){
            count+=line.length()+1;
            if(count>131072||line.length()>2048)throw new IOException("Activity snapshot is too large");
            String row=line.trim();
            if(row.startsWith("ACTIVITY MANAGER ACTIVITIES"))header=true;
            if(row.startsWith("packageName=")){
                if(pkg!=null&&ownUser&&attached&&liveState)put(states,pkg,foreground);
                if(detail)details++;
                records++;
                Matcher match=RECORD.matcher(row);
                if(!match.matches())throw new IOException("Unrecognized activity record");
                pkg=match.group(1);
                attached=foreground=liveState=detail=ownUser=false;
            }else if(pkg!=null&&row.startsWith("launchedFromUid=")){
                Matcher m=USER.matcher(row);
                if(!m.matches())throw new IOException("Unrecognized user identity");
                ownUser=Integer.toString(user).equals(m.group(1));
            }else if(pkg!=null&&row.startsWith("app=")){
                detail=true;
                attached=PROCESS.matcher(row).matches();
            }else if(pkg!=null&&row.startsWith("state=")){
                foreground=row.startsWith("state=RESUMED ");
                int split=row.indexOf(' ');
                String state=row.substring(6,split<0?row.length():split);
                liveState=Arrays.asList("RESUMED","PAUSING","PAUSED","STOPPING","STOPPED").contains(state)
                        &&!row.contains("finishing=true");
            }else if(pkg!=null&&row.startsWith("mVisibleRequested=true ")&&row.contains("mVisible=true ")){
                foreground=true;
            }
        }
        if(pkg!=null&&ownUser&&attached&&liveState)put(states,pkg,foreground);
        if(detail)details++;
        if(!header||records!=details)throw new IOException("Incomplete activity snapshot");
        return states;
    }
    private static void put(Map<String,Integer> out,String pkg,boolean foreground){
        out.merge(pkg,foreground?FOREGROUND:IN_MEMORY,Math::max);
    }
}
