package za.co.edgeswitch.sidebar;

import java.util.ArrayList;
import java.util.List;

/** A small, plain-text Markdown projection. It never resolves links, HTML or embedded media. */
final class MarkdownPreview {
    private static final int MAX_STYLES=2048;
    static final int CODE=-1, LIST=-2, PLAIN=0;

    static final class Range {
        final int start,end,style;
        Range(int start,int end,int style){this.start=start;this.end=end;this.style=style;}
    }

    static final class Document {
        final String text;
        final List<Range> ranges;
        Document(String text,List<Range> ranges){this.text=text;this.ranges=ranges;}
    }

    private MarkdownPreview(){}

    static Document render(String source) {
        String[] lines=source.split("\r\n|\n|\r",-1);
        StringBuilder text=new StringBuilder(source.length());
        List<Range> ranges=new ArrayList<>();
        char fence=0;
        int fenceSize=0;
        for(int i=0;i<lines.length;i++) {
            String line=lines[i];
            int first=indent(line);
            if(first<=3 && first<line.length()) {
                char candidate=line.charAt(first);
                int count=run(line,first,candidate);
                if((candidate=='`'||candidate=='~')&&count>=3) {
                    if(fence==0) {
                        fence=candidate;fenceSize=count;
                        continue;
                    } else if(candidate==fence&&count>=fenceSize&&line.substring(first+count).trim().isEmpty()){
                        fence=0;fenceSize=0;
                        continue;
                    }
                }
            }

            int style=fence==0?PLAIN:CODE;
            if(fence==0 && first<line.length()) {
                int heading=line.charAt(first)=='#'?run(line,first,'#'):0;
                if(first<=3 && heading>0 && heading<=6 && spaceOrEnd(line,first+heading)) {
                    style=heading;
                    line=withoutClosingHashes(line.substring(first+heading).trim());
                } else if(first<=3 && i+1<lines.length && setext(lines[i+1])!=0 && !line.trim().isEmpty()
                          && listMarker(line,first)==0) {
                    style=setext(lines[++i]);
                    line=line.trim();
                } else {
                    int list=listMarker(line,first);
                    if(list==1) {
                        style=LIST;
                        line=line.substring(0,first)+"• "+line.substring(first+1).trim();
                    } else if(list>1) {
                        style=LIST;
                    }
                }
            }

            int start=text.length();
            text.append(line);
            if(style!=PLAIN&&text.length()>start&&ranges.size()<MAX_STYLES)
                ranges.add(new Range(start,text.length(),style));
            if(i+1<lines.length)text.append('\n');
        }
        return new Document(text.toString(),ranges);
    }

    private static int setext(String line){
        int first=indent(line);
        if(first>3||first>=line.length())return 0;
        char mark=line.charAt(first);
        if(mark!='='&&mark!='-')return 0;
        return line.substring(first+run(line,first,mark)).trim().isEmpty()?(mark=='='?1:2):0;
    }

    private static int listMarker(String line,int first) {
        char c=line.charAt(first);
        if((c=='-'||c=='*'||c=='+')&&spaceOrEnd(line,first+1)&&first+1<line.length())return 1;
        int at=first;
        while(at<line.length()&&at-first<9&&line.charAt(at)>='0'&&line.charAt(at)<='9')at++;
        if(at==first||at==line.length())return 0;
        char marker=line.charAt(at);
        return (marker=='.'||marker==')')&&at+1<line.length()&&spaceOrEnd(line,at+1)?at-first+1:0;
    }

    private static String withoutClosingHashes(String text) {
        int at=text.length();
        while(at>0&&text.charAt(at-1)=='#')at--;
        return at==0 || (at<text.length()&&space(text.charAt(at-1)))?text.substring(0,at).trim():text;
    }
    private static boolean spaceOrEnd(String text,int at) {return at==text.length()||space(text.charAt(at));}
    private static boolean space(char c){return c==' '||c=='\t';}
    private static int indent(String text){
        int at=0;
        while(at<text.length()&&space(text.charAt(at)))at++;
        return at;
    }
    private static int run(String text,int first,char ch){
        int at=first;
        while(at<text.length()&&text.charAt(at)==ch)at++;
        return at-first;
    }
}
