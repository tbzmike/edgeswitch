package za.co.edgeswitch.sidebar;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public final class RecentTaskStateTest {
    private static final String HEADER="ACTIVITY MANAGER ACTIVITIES (dumpsys activity activities)\n";
    private static final String P="za.co.edgeswitch.testfixture";
    public static void main(String[] args)throws Exception{
        if(args.length==2){
            try(java.io.Reader input=Files.newBufferedReader(Path.of(args[0]))){
                int got=RecentTaskState.parse(input,0).getOrDefault(P,0);
                if(got!=Integer.parseInt(args[1]))throw new AssertionError("Unexpected fixture state: "+got+", expected "+args[1]);
            }
            System.out.println("PASS: Android task snapshot state "+args[1]);
            return;
        }
        String dump=HEADER
                +record(P,0,"STOPPED","ProcessRecord{def 222:"+P+"/u0a102}",false,false)
                +record("com.example.running",0,"RESUMED","ProcessRecord{abc 123:com.example.running/u0a101}",true,false)
                +record("com.example.finishing",0,"STOPPED","ProcessRecord{abc 125:com.example.finishing/u0a103}",false,true)
                +record("com.example.killed",0,"STOPPED","null",false,false)
                +record("com.example.work",10,"RESUMED","ProcessRecord{abc 124:com.example.work/u10a101}",true,false);
        Map<String,Integer> actual=RecentTaskState.parse(new StringReader(dump),0);
        if(!actual.equals(Map.of(P,1,"com.example.running",2)))throw new AssertionError(actual);
        try{
            RecentTaskState.parse(new StringReader(HEADER+"packageName="+P+" processName="+P+"\n"),0);
            throw new AssertionError("Incomplete dump accepted");
        }catch(java.io.IOException expected){}
        System.out.println("PASS: true live tasks, cached UI, dead tasks, finishing and profile scoping.");
    }
    private static String record(String pkg,int user,String state,String process,boolean visible,boolean finishing){
        return "packageName="+pkg+" processName="+pkg+"\n"
                +"  launchedFromUid=2000 launchedFromPackage=com.android.shell launchedFromFeature=null userId="+user+"\n"
                +"  app="+process+"\n  state="+state+" delayedResume=false finishing="+finishing+"\n"
                +"  mVisibleRequested="+visible+" mVisible="+visible+" reportedVisible="+visible+"\n";
    }
}
