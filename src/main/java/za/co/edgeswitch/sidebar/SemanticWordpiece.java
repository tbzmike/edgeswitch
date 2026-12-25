package za.co.edgeswitch.sidebar;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;

/** BERT uncased tokenization for the pinned MiniLM encoder. Bounded input and deterministic IDs. */
final class SemanticWordpiece {
    private final Map<String,Integer> vocabulary=new HashMap<>();
    private final int cls,sep,unk,pad;
    SemanticWordpiece(File file) throws IOException {
        try(BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(file),StandardCharsets.UTF_8))){
            String line; int index=0;
            while((line=r.readLine())!=null) vocabulary.put(line,index++);
        }
        cls=required("[CLS]");sep=required("[SEP]");unk=required("[UNK]");pad=required("[PAD]");
    }
    private int required(String token) throws IOException{
        Integer id=vocabulary.get(token);if(id==null)throw new IOException("Missing tokenizer token: "+token);return id;
    }
    long[] tokens(String raw,int max){
        if(max<3||max>256)throw new IllegalArgumentException("token limit");
        String normalized=Normalizer.normalize(raw.substring(0,Math.min(raw.length(),16000)).toLowerCase(Locale.ROOT),Normalizer.Form.NFD);
        StringBuilder clean=new StringBuilder();
        for(int i=0;i<normalized.length();){
            int c=normalized.codePointAt(i);i+=Character.charCount(c);
            int type=Character.getType(c);
            if(type==Character.NON_SPACING_MARK||type==Character.ENCLOSING_MARK||type==Character.COMBINING_SPACING_MARK)continue;
            if(Character.isWhitespace(c)||Character.isSpaceChar(c)){clean.append(' ');continue;}
            if(type==Character.CONTROL||type==Character.FORMAT||c==0xfffd)continue;
            boolean separate=(c>=0x21&&c<=0x2f)||(c>=0x3a&&c<=0x40)||(c>=0x5b&&c<=0x60)||
                (c>=0x7b&&c<=0x7e)||type==Character.START_PUNCTUATION||type==Character.END_PUNCTUATION||
                type==Character.CONNECTOR_PUNCTUATION||type==Character.DASH_PUNCTUATION||
                type==Character.OTHER_PUNCTUATION||type==Character.INITIAL_QUOTE_PUNCTUATION||
                type==Character.FINAL_QUOTE_PUNCTUATION||Character.UnicodeScript.of(c)==Character.UnicodeScript.HAN;
            if(separate)clean.append(' ');clean.appendCodePoint(c);if(separate)clean.append(' ');
        }
        ArrayList<Integer> ids=new ArrayList<>();ids.add(cls);
        for(String word:clean.toString().trim().split("\\s+")){
            if(word.isEmpty())continue;
            ArrayList<Integer> pieces=new ArrayList<>();
            if(word.length()>100)pieces.add(unk);
            else for(int start=0;start<word.length();){
                Integer id=null;int end=word.length();
                while(end>start){id=vocabulary.get((start==0?"":"##")+word.substring(start,end));if(id!=null)break;end--;}
                if(id==null){pieces.clear();pieces.add(unk);break;}
                pieces.add(id);start=end;
            }
            for(Integer id:pieces){if(ids.size()>=max-1)break;ids.add(id);}
            if(ids.size()>=max-1)break;
        }
        ids.add(sep);long[] result=new long[ids.size()];for(int i=0;i<result.length;i++)result[i]=ids.get(i);return result;
    }
}
