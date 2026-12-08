package za.co.edgeswitch.sidebar;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/** AOSP active notification keys: user|package|id|tag|uid[|group]. No titles or bodies. */
final class FreezeNotificationKeys {
    private static final Pattern NUMBER=Pattern.compile("-?[0-9]{1,10}");
    private static final Pattern PACKAGE=Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)*");
    private FreezeNotificationKeys(){}
    static Set<String> packages(Reader source,int user) throws IOException {
        BufferedReader reader=new BufferedReader(source);
        Set<String> result=new HashSet<>();
        StringBuilder row=new StringBuilder();
        int count=0, ch;
        while((ch=reader.read())!=-1){
            if(++count>262144||row.length()>4096)throw new IOException("Notification key limit");
            if(ch=='\n'){add(row.toString(),user,result);row.setLength(0);}
            else row.append((char)ch);
        }
        if(row.length()!=0)add(row.toString(),user,result);
        return result;
    }
    private static void add(String raw,int user,Set<String> result)throws IOException {
        String line=raw.trim();
        if(line.isEmpty())return;
        int first=line.indexOf('|'), second=line.indexOf('|',first+1), third=line.indexOf('|',second+1);
        if(first<1||second<=first+1||third<=second+1||line.lastIndexOf('|')<=third)
            throw new IOException("Unexpected notification key");
        String userId=line.substring(0,first);
        String pkg=line.substring(first+1,second);
        if(!NUMBER.matcher(userId).matches()||!PACKAGE.matcher(pkg).matches()
                ||!NUMBER.matcher(line.substring(second+1,third)).matches())
            throw new IOException("Unexpected notification key");
        if(Integer.toString(user).equals(userId)||"-1".equals(userId))result.add(pkg);
    }
}
