package za.co.edgeswitch.sidebar;

import java.io.*;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Validates immutable release data and byte ranges before a partial file is used. */
final class UpdateTransferPolicy {
    static final long MAX_APK=512L*1024*1024;
    private static final Pattern RANGE=Pattern.compile("bytes (\\d+)-(\\d+)/(\\d+)");
    private UpdateTransferPolicy(){}
    static String sha(String value){
        if(value==null)return "";
        String s=value.toLowerCase(Locale.ROOT);
        if(s.startsWith("sha256:"))s=s.substring(7);
        return s.matches("[0-9a-f]{64}")?s:"";
    }
    static boolean validSize(long size){return size>0&&size<=MAX_APK;}
    static String asset(String tag){return "EdgeSwitch-"+ReleasePolicy.displayVersion(tag)+".apk";}
    static boolean exactAsset(String tag,String filename){return asset(tag).equals(filename);}
    static boolean trustedHost(String host){
        if(host==null)return false;
        String h=host.toLowerCase(Locale.ROOT);
        return h.equals("github.com")||h.equals("api.github.com")||h.equals("release-assets.githubusercontent.com")
                ||h.equals("objects.githubusercontent.com")||h.equals("github-releases.githubusercontent.com");
    }
    static boolean validRange(String header,long offset,long total,long length){
        if(header==null||offset<0||offset>=total||!validSize(total))return false;
        Matcher m=RANGE.matcher(header);
        if(!m.matches())return false;
        try{
            long start=Long.parseLong(m.group(1)),end=Long.parseLong(m.group(2)),size=Long.parseLong(m.group(3));
            return start==offset&&end>=start&&end==total-1&&size==total&&(length<0||length==end-start+1);
        }catch(NumberFormatException invalid){return false;}
    }
    static String checksumFrom(String body,String asset)throws IOException{
        String result="";
        for(String line:body.split("\\r?\\n")){
            String[] parts=line.trim().split("\\s+",2);
            if(parts.length==2&&(asset.equals(parts[1])||("*"+asset).equals(parts[1]))){
                String current=sha(parts[0]);
                if(current.isEmpty()||!result.isEmpty()&&!result.equals(current))throw new IOException("Invalid release checksum");
                result=current;
            }
        }
        if(result.isEmpty())throw new IOException("Release checksum missing");
        return result;
    }
    static String hex(byte[] bytes){
        StringBuilder s=new StringBuilder(bytes.length*2);
        for(byte b:bytes)s.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));
        return s.toString();
    }
    static String digest(File file)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new BufferedInputStream(new FileInputStream(file))){
            byte[] b=new byte[65536];for(int n;(n=in.read(b))!=-1;)md.update(b,0,n);
        }
        return hex(md.digest());
    }
}
