package za.co.edgeswitch.sidebar;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only Android-recorded launch provenance. Never returns intent data or titles. */
final class ChooserOriginRecord {
    private static final Pattern HISTORY=Pattern.compile(
            "\\*?\\s*Hist\\s+#\\d+: ActivityRecord\\{\\S+ u(\\d+) (\\S+) t(\\d+)(?:[ }].*)?");
    private static final Pattern CALLER=Pattern.compile(
            "launchedFromUid=(\\d+) launchedFromPackage=([A-Za-z0-9_.]+)(?:\\s.*)?");
    private static final Pattern RESULT=Pattern.compile(
            "resultTo=ActivityRecord\\{\\S+ u(\\d+) \\S+ t(\\d+)[ }].*");
    private static final Pattern AGE=Pattern.compile(
            ".* lastLaunchTime=-(?:(\\d+)d)?(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?(?:(\\d+)ms)?(?:\\s.*)?");
    final int uid,sourceTask;
    final String pkg;
    private ChooserOriginRecord(int uid,String pkg,int sourceTask){this.uid=uid;this.pkg=pkg;this.sourceTask=sourceTask;}

    private static boolean sameChooser(String expected,String actual){
        if(expected.equals(actual))return true;
        // TaskInfo may name the resolved activity while ActivityRecord prints
        // the original manifest alias. Accept only the two declared aliases of
        // this exact incoming link handler, not any other EdgeSwitch activity.
        String prefix="za.co.edgeswitch.sidebar/";
        if(!expected.startsWith(prefix)||!actual.startsWith(prefix))return false;
        String a=expected.substring(prefix.length()),b=actual.substring(prefix.length());
        return incoming(a)&&incoming(b);
    }
    private static boolean incoming(String c){
        return ".IncomingRouteActivity".equals(c)||".WebLinkReceiver".equals(c)||".MailLinkReceiver".equals(c);
    }
    static ChooserOriginRecord read(BufferedReader in,int user,int chooserTask,String component,long maxAge)throws IOException{
        boolean matching=false,seen=false,ageValid=false;
        int uid=-1,source=-1;String pkg=null;
        for(int count=0;count<16000;count++){
            String raw=in.readLine();
            if(raw==null)break;
            if(raw.length()>65536)return null;
            String line=raw.trim();
            Matcher header=HISTORY.matcher(line);
            if(header.matches()){
                if(matching)break;
                matching=Integer.parseInt(header.group(1))==user&&
                        chooserTask==Integer.parseInt(header.group(3))&&sameChooser(component,header.group(2));
                if(matching){if(seen)return null;seen=true;}
                continue;
            }
            if(!matching)continue;
            Matcher c=CALLER.matcher(line);
            if(c.matches()){
                if(pkg!=null)return null;
                uid=Integer.parseInt(c.group(1));pkg=c.group(2);
            }
            Matcher r=RESULT.matcher(line);
            if(r.matches()){
                if(Integer.parseInt(r.group(1))!=user)return null;
                source=Integer.parseInt(r.group(2));
            }
            Matcher age=AGE.matcher(line);
            if(age.matches()){
                long[] scales={86400000L,3600000L,60000L,1000L,1L};
                long elapsed=0;boolean hasAge=false;
                for(int i=1;i<=5;i++)if(age.group(i)!=null){elapsed+=Long.parseLong(age.group(i))*scales[i-1];hasAge=true;}
                ageValid=hasAge&&elapsed<=maxAge;
            }
        }
        return seen&&ageValid&&uid>=10000&&uid/100000==user&&RecentDismissPolicy.validPackage(pkg)
                ?new ChooserOriginRecord(uid,pkg,source):null;
    }
}
