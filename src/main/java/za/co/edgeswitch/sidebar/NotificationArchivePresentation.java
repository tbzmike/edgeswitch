package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class NotificationArchivePresentation {
    static final int QUERY_LIMIT=128;
    private static final int[] FALLBACK={0xff087c69,0xff4277b5,0xff8c53a2,0xffa85161,
            0xffb15d32,0xff79782f,0xff7273cc,0xff287985};
    private NotificationArchivePresentation(){}

    static String[] terms(String raw){
        if(raw==null)return new String[0];
        String s=raw.substring(0,Math.min(QUERY_LIMIT,raw.length())).trim();
        if(s.isEmpty())return new String[0];
        List<String> out=new ArrayList<>();
        for(String term:s.toLowerCase(Locale.ROOT).split("\\s+")){
            if(!term.isEmpty()&&!out.contains(term))out.add(term);
            if(out.size()==8)break;
        }
        return out.toArray(new String[0]);
    }

    static String searchSql(int size){
        return searchSql(size,java.util.Collections.emptySet());
    }

    static String searchSql(int size,java.util.Set<String> hidden){
        StringBuilder list=new StringBuilder();
        for(String pkg:hidden)if(pkg!=null&&pkg.matches("[A-Za-z0-9_.]+")){
            if(list.length()>0)list.append(',');
            list.append("'").append(pkg).append("'");
        }
        String title="title",body="body";
        if(list.length()>0){
            String redact="CASE WHEN pkg IN ("+list+") THEN '' ELSE ";
            title=redact+"title END";
            body=redact+"body END";
        }
        StringBuilder sql=new StringBuilder("SELECT posted,pkg,").append(title).append(",").append(body).append(" FROM history");
        for(int i=0;i<size;i++){
            // Parameters bind literally, including apostrophes, wildcard characters and emoji.
            sql.append(i==0?" WHERE ":" AND ");
            sql.append("instr(lower(ifnull(").append(title)
                    .append(",'' )||char(10)||ifnull(").append(body).append(",'' )||char(10)||pkg),?)>0");
        }
        return sql.append(" ORDER BY posted DESC, id DESC LIMIT ? OFFSET ?").toString();
    }

    static String copyText(String title,String body){
        String t=title==null?"":title, b=body==null?"":body;
        if(t.trim().isEmpty())return b.trim().isEmpty()?"":b;
        if(b.trim().isEmpty()||t.equals(b))return t;
        return t+"\n"+b;
    }

    static int appAccent(int[] pixels,String name){
        int[] rank=new int[512],sumR=new int[512],sumG=new int[512],sumB=new int[512],count=new int[512];
        int best=-1;
        if(pixels!=null) for(int argb:pixels){
            int a=argb>>>24,r=(argb>>>16)&255,g=(argb>>>8)&255,b=argb&255;
            int max=Math.max(r,Math.max(g,b)), min=Math.min(r,Math.min(g,b)), chroma=max-min;
            if(a<180||max<54||chroma<34)continue;
            int key=((r>>>5)<<6)|((g>>>5)<<3)|(b>>>5);
            rank[key]+=chroma;sumR[key]+=r;sumG[key]+=g;sumB[key]+=b;count[key]++;
            if(best<0||rank[key]>rank[best])best=key;
        }
        if(best<0)return FALLBACK[Math.floorMod(name==null?0:name.hashCode(),FALLBACK.length)];
        return 0xff000000|((sumR[best]/count[best])<<16)|((sumG[best]/count[best])<<8)|(sumB[best]/count[best]);
    }
}
