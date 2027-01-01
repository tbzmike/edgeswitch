package za.co.edgeswitch.sidebar;

import java.io.StringReader;

public final class AppLockFocusedRecordTest {
    private static AppLockFocusedRecord parse(String content,int user,String pkg)throws Exception{
        return AppLockFocusedRecord.parse(new StringReader(content),user,pkg);
    }
    private static void yes(boolean ok){if(!ok)throw new AssertionError("focus test failed");}
    public static void main(String[] args)throws Exception{
        if(args.length==3){
            AppLockFocusedRecord actual=AppLockFocusedRecord.parse(new java.io.InputStreamReader(System.in),0,args[0]);
            if("unmatched".equals(args[2]))yes(actual==null);
            else yes(actual!=null&&args[1].equals(actual.className));
            System.out.println("PASS: live Android focus metadata matched expected result.");
            return;
        }
        String a="    topResumedActivity=ActivityRecord{1abc3f u0 com.example/.PrivateActivity t42}";
        AppLockFocusedRecord r=parse(a+"\r\n",0,"com.example");
        yes(r!=null&&"com.example.PrivateActivity".equals(r.className));
        yes(parse(a,0,"com.other")==null);
        yes(parse(a,10,"com.example")==null);
        yes(parse(a+"\n"+a,0,"com.example")==null);
        yes(parse(a+"\n    topResumedActivity=ActivityRecord{ae2 u10 com.other/.Safe t6}",0,"com.example")==null);
        yes(parse("    mResumedActivity=ActivityRecord{1abc3f u0 com.example/.PrivateActivity t42}",0,"com.example")==null);
        yes(parse(a+"\nerror",0,"com.example")==null);
        yes(parse(a+"\n"+"x".repeat(2048),0,"com.example")==null);
        yes(parse("topResumedActivity=null",0,"com.example")==null);
        yes(parse("mTopResumedActivity=ActivityRecord{ab12 u0 com.example/com.example.Inner$Activity t4}",0,"com.example")!=null);
        yes(parse(a,0,"com.example;id")==null);
        yes(parse("topResumedActivity=ActivityRecord{ab12 u0 com.example/.Fake;id t4}",0,"com.example")==null);
        System.out.println("PASS: exact same-user unique top-resumed record only (12 checks)");
    }
}
