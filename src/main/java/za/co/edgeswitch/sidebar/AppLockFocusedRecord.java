package za.co.edgeswitch.sidebar;

import java.io.IOException;
import java.io.Reader;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A strict parser for the one top-resumed ActivityRecord line. No UI content or other metadata. */
final class AppLockFocusedRecord {
    private static final int MAX_CHARS = 2048;
    private static final Pattern PACKAGE = Pattern.compile("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)*");
    private static final Pattern CLASS = Pattern.compile("(?:[A-Za-z_$][A-Za-z0-9_$]*\\.)*[A-Za-z_$][A-Za-z0-9_$]*");
    private static final Pattern RECORD = Pattern.compile(
            "^[ \\t]*(?:mTopResumedActivity|topResumedActivity)[ \\t]*=[ \\t]*ActivityRecord\\{" +
            "[0-9A-Fa-f]+[ \\t]+u([0-9]+)[ \\t]+([^/\\s]+)/([^\\s}]+)[ \\t]+t[0-9]+\\}[ \\t]*$");
    final String packageName;
    final String className;
    private AppLockFocusedRecord(String pkg,String cls){packageName=pkg;className=cls;}

    static boolean validPackage(String value){
        return value!=null&&value.length()<=255&&PACKAGE.matcher(value).matches();
    }
    static AppLockFocusedRecord parse(Reader input,int expectedUser,String expectedPackage)throws IOException{
        if(expectedUser<0||!validPackage(expectedPackage))return null;
        StringBuilder out=new StringBuilder();
        char[] chars=new char[256];
        for(int n;(n=input.read(chars))!=-1;){
            if(Thread.currentThread().isInterrupted()||n>MAX_CHARS-out.length())return null;
            out.append(chars,0,n);
        }
        AppLockFocusedRecord found=null;
        for(String line:out.toString().split("\\r?\\n",-1)){
            if(line.trim().isEmpty())continue;
            // Unknown formats, extra output or multiple top records are ambiguous. Fail closed.
            Matcher m=RECORD.matcher(line);
            if(found!=null||!m.matches())return null;
            int user;
            try{user=Integer.parseInt(m.group(1));}catch(NumberFormatException invalid){return null;}
            String pkg=m.group(2), cls=m.group(3);
            if(expectedUser!=user||!expectedPackage.equals(pkg))return null;
            if(cls.startsWith("."))cls=pkg+cls;
            if(cls.length()>512||!CLASS.matcher(cls).matches())return null;
            found=new AppLockFocusedRecord(pkg,cls);
        }
        return found;
    }
}
