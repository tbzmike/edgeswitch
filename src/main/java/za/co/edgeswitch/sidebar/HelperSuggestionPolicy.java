package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Local time-bounded evidence, never a rule or an instruction to launch. */
final class HelperSuggestionPolicy {
    static final long MAX_GAP=90_000L, MAX_AGE=21L*24*60*60*1000;
    private static final int LIMIT=64, MIN=3, MAX_COUNT=100;

    static final class Pair {
        final String owner,helper;
        final long first,last;
        final int count;
        Pair(String owner,String helper,long first,long last,int count){
            this.owner=owner;this.helper=helper;this.first=first;this.last=last;this.count=count;
        }
    }

    private HelperSuggestionPolicy(){}

    static boolean packageName(String pkg){
        return pkg!=null&&pkg.length()<=255&&pkg.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)*");
    }

    static List<Pair> read(String encoded,long now){
        if(encoded.length()>LIMIT*580)return new ArrayList<>();
        List<Pair> out=new ArrayList<>();
        for(String line:encoded.split("\n",LIMIT+1)){
            if(out.size()>=LIMIT)break;
            String[] f=line.split("\\|",-1);
            if(f.length!=5||!packageName(f[0])||!packageName(f[1])||f[0].equals(f[1]))continue;
            try{
                long first=Long.parseLong(f[2]),last=Long.parseLong(f[3]);
                int count=Integer.parseInt(f[4]);
                if(first>=0&&last>=first&&last<=now&&now-first<MAX_AGE&&count>0&&count<=MAX_COUNT
                        &&find(out,f[0],f[1])<0)
                    out.add(new Pair(f[0],f[1],first,last,count));
            }catch(NumberFormatException unavailable){/* Ignore malformed local record. */}
        }
        return out;
    }

    static String write(List<Pair> pairs){
        StringBuilder out=new StringBuilder();
        for(Pair pair:pairs){
            if(out.length()>0)out.append('\n');
            out.append(pair.owner).append('|').append(pair.helper).append('|').append(pair.first)
               .append('|').append(pair.last).append('|').append(pair.count);
        }
        return out.toString();
    }

    static void observe(List<Pair> history,String previous,long since,String current,long now){
        if(!packageName(previous)||!packageName(current)||previous.equals(current)
                ||since<0||since>now||now-since>MAX_GAP)return;
        int existing=find(history,previous,current);
        Pair old=existing<0?null:history.remove(existing);
        history.add(new Pair(previous,current,old==null?now:old.first,now,old==null?1:Math.min(MAX_COUNT,old.count+1)));
        if(history.size()>LIMIT)history.remove(Collections.min(history,Comparator.comparingLong(p->p.last)));
    }
    static void dismiss(List<Pair> history,String owner,String helper){
        int i=find(history,owner,helper);
        if(i>=0)history.remove(i);
    }

    static List<Pair> suggestions(List<Pair> history){
        List<Pair> out=new ArrayList<>();
        for(Pair pair:history)if(pair.count>=MIN)out.add(pair);
        out.sort(Comparator.comparingInt((Pair p)->p.count).reversed()
                .thenComparing(Comparator.comparingLong((Pair p)->p.last).reversed())
                .thenComparing(p->p.owner).thenComparing(p->p.helper));
        return out;
    }

    private static int find(List<Pair> history,String owner,String helper){
        for(int i=0;i<history.size();i++){
            Pair p=history.get(i);
            if(p.owner.equals(owner)&&p.helper.equals(helper))return i;
        }
        return -1;
    }
}
