package za.co.edgeswitch.sidebar;

import java.util.Locale;

/** Small bounded in-memory terminal buffer: never writes commands or output to logs. */
final class LocalShellOutput {
    static final int LIMIT=160000;
    static final int MAX_COMMAND=12000;
    private final StringBuilder text=new StringBuilder();
    private long discarded;
    synchronized void append(CharSequence value){
        text.append(value);
        int excess=text.length()-LIMIT;
        if(excess>0){
            if(excess<text.length()&&Character.isLowSurrogate(text.charAt(excess)))excess++;
            discarded+=excess;
            text.delete(0,excess);
        }
    }
    synchronized void clear(){text.setLength(0);discarded=0;}
    synchronized String snapshot(){
        return (discarded>0?"[Earlier output discarded: "+discarded+" characters]\n":"")+text;
    }
    static String filter(String value,String query){
        if(query==null||query.isEmpty())return value;
        String q=query.toLowerCase(Locale.ROOT);
        StringBuilder out=new StringBuilder();
        for(String line:value.split("\\n",-1)){
            if(line.toLowerCase(Locale.ROOT).contains(q))out.append(line).append('\n');
        }
        return out.toString();
    }
    static String command(String input){
        String s=input==null?"":input.trim();
        if(s.startsWith("adb shell "))s=s.substring(10).trim();
        if(s.equals("adb shell"))return "";
        return s;
    }
    static boolean valid(String input){
        String s=command(input);
        return !s.isEmpty()&&s.length()<=MAX_COMMAND&&s.indexOf('\0')<0;
    }
    static String[] argv(String command){
        if(!valid(command))throw new IllegalArgumentException("Enter a shell command");
        // No host evaluation or automatic substitution. Only the explicit local Android shell.
        return new String[]{"/system/bin/sh","-c","exec 2>&1\n"+command(command)};
    }
}
